package dev.dsh.fanqie.panel;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Bounded, append-only JSONL journal for progress checkpoints. */
final class ProgressJournal {
    private static final int MAX_LOG_BYTES = 2 * 1024 * 1024;
    private static final int MAX_LINE_BYTES = 16 * 1024;
    private static final byte NEWLINE = (byte) '\n';

    private final File file;
    private boolean sequenceKnown;
    private long lastSequence;
    private boolean replayBaselineKnown;
    private boolean replayRequired;
    private long replayFloor;

    ProgressJournal(File file) {
        if (file == null) throw new NullPointerException("file");
        this.file = file;
    }

    static final class Entry {
        final long sequence;
        final String bookKey;
        final String chapterId;
        final String state;
        final String error;

        Entry(long sequence, String bookKey, String chapterId, String state, String error) {
            this.sequence = sequence;
            this.bookKey = bookKey;
            this.chapterId = chapterId;
            this.state = state;
            this.error = error;
        }
    }

    interface Consumer {
        void accept(Entry entry) throws Exception;
    }

    synchronized long replay(long snapshotSequence, Consumer consumer) throws Exception {
        if (snapshotSequence < 0) throw new IOException("负的快照序号");
        if (consumer == null) throw new NullPointerException("consumer");

        sequenceKnown = false;
        replayFloor = snapshotSequence;
        replayBaselineKnown = true;
        replayRequired = true;
        byte[] data = readBounded();
        if (data.length == 0) {
            lastSequence = 0;
            sequenceKnown = true;
            replayFloor = snapshotSequence;
            replayBaselineKnown = true;
            replayRequired = false;
            return snapshotSequence;
        }

        int completeLength = lastCompleteLineEnd(data);
        int tailLength = data.length - completeLength;
        boolean hasTornTail = tailLength > 0;
        if (tailLength >= MAX_LINE_BYTES) throw new IOException("日志尾部残片超过16KiB");
        List<Entry> entries = parseCompleteLines(data, completeLength);

        long previousFileSequence = 0;
        long latestSequence = snapshotSequence;
        List<Entry> toApply = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.sequence <= previousFileSequence) {
                throw new IOException("日志序号未严格递增");
            }
            previousFileSequence = entry.sequence;
            if (entry.sequence <= snapshotSequence) continue;
            if (latestSequence == Long.MAX_VALUE || entry.sequence != latestSequence + 1) {
                throw new IOException("日志序号存在缺口");
            }
            latestSequence = entry.sequence;
            toApply.add(entry);
        }

        // Consumer failure keeps the original tail for the next explicit replay.
        for (Entry entry : toApply) consumer.accept(entry);
        if (hasTornTail) truncateAndSync(completeLength);

        lastSequence = entries.isEmpty() ? 0 : entries.get(entries.size() - 1).sequence;
        sequenceKnown = true;
        replayFloor = latestSequence;
        replayBaselineKnown = true;
        replayRequired = false;
        return latestSequence;
    }

    synchronized void append(Entry entry) throws Exception {
        if (replayRequired) throw new IOException("日志回放未成功，禁止追加");
        validateEntry(entry);
        byte[] json = encode(entry);
        if (json.length + 1 > MAX_LINE_BYTES) throw new IOException("日志记录超过16KiB");

        ensureSequenceStateForAppend();
        if (replayBaselineKnown) {
            if (replayFloor == Long.MAX_VALUE || entry.sequence != replayFloor + 1) {
                throw new IOException("追加序号不是当前检查点的下一序号");
            }
        } else if (lastSequence > 0) {
            if (lastSequence == Long.MAX_VALUE || entry.sequence != lastSequence + 1) {
                throw new IOException("追加序号不是日志的下一序号");
            }
        }

        long length = file.exists() ? file.length() : 0;
        if (length > MAX_LOG_BYTES || length + json.length + 1 > MAX_LOG_BYTES) {
            throw new IOException("进度日志超过2MiB");
        }
        if (length > 0 && lastByte() != NEWLINE) {
            throw new IOException("日志尾部未完成；请先回放并恢复");
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("无法创建日志目录");
        }

        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write(json);
            out.write(NEWLINE);
            out.flush();
            out.getFD().sync();
        } catch (IOException e) {
            // A failed sync may still have persisted a complete line; inspect it before
            // any later explicit append rather than retrying or risking a duplicate.
            sequenceKnown = false;
            replayRequired = true;
            throw e;
        }

        lastSequence = entry.sequence;
        sequenceKnown = true;
        if (replayBaselineKnown) replayFloor = entry.sequence;
    }

    synchronized void reset() throws IOException {
        if (!file.exists()) return;

        boolean hadBaseline = replayBaselineKnown;
        boolean hadSequence = sequenceKnown;
        long committedFloor = hadBaseline ? replayFloor : (hadSequence ? lastSequence : 0);
        truncateAndSync(0);
        lastSequence = 0;
        sequenceKnown = true;
        replayFloor = committedFloor;
        replayBaselineKnown = hadBaseline || hadSequence;
        replayRequired = false;
    }

    private void ensureSequenceStateForAppend() throws IOException {
        if (sequenceKnown) return;
        byte[] data = readBounded();
        if (data.length == 0) {
            lastSequence = 0;
            sequenceKnown = true;
            return;
        }
        int completeLength = lastCompleteLineEnd(data);
        if (completeLength != data.length) {
            throw new IOException("日志尾部未完成；请先回放并恢复");
        }
        List<Entry> entries = parseCompleteLines(data, completeLength);
        long previous = 0;
        for (Entry entry : entries) {
            if (entry.sequence <= previous) throw new IOException("日志序号未严格递增");
            previous = entry.sequence;
        }
        lastSequence = previous;
        sequenceKnown = true;
    }

    private byte[] readBounded() throws IOException {
        if (!file.exists()) return new byte[0];
        if (!file.isFile()) throw new IOException("日志路径不是普通文件");
        long length = file.length();
        if (length > MAX_LOG_BYTES) throw new IOException("进度日志超过2MiB");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) length);
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (total > MAX_LOG_BYTES - count) throw new IOException("进度日志超过2MiB");
                bytes.write(buffer, 0, count);
                total += count;
            }
        }
        return bytes.toByteArray();
    }

    private static int lastCompleteLineEnd(byte[] data) {
        for (int i = data.length - 1; i >= 0; i--) {
            if (data[i] == NEWLINE) return i + 1;
        }
        return 0;
    }

    private static List<Entry> parseCompleteLines(byte[] data, int completeLength) throws IOException {
        List<Entry> entries = new ArrayList<>();
        int start = 0;
        while (start < completeLength) {
            int end = start;
            while (end < completeLength && data[end] != NEWLINE) end++;
            if (end >= completeLength) throw new IOException("完整日志行缺少换行符");
            int lineBytes = end - start;
            if (lineBytes + 1 > MAX_LINE_BYTES) throw new IOException("日志记录超过16KiB");
            if (lineBytes == 0) throw new IOException("日志包含空行");
            entries.add(parseEntry(data, start, lineBytes));
            start = end + 1;
        }
        return entries;
    }

    private static Entry parseEntry(byte[] data, int offset, int length) throws IOException {
        final String line;
        try {
            line = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data, offset, length)).toString();
        } catch (CharacterCodingException e) {
            throw new IOException("日志行不是有效UTF-8", e);
        }

        try {
            JSONObject json = new JSONObject(line);
            if (json.length() != 5) throw new IOException("日志字段集合无效");
            Object rawSequence = json.get("sequence");
            if (!(rawSequence instanceof Number)) throw new IOException("日志序号类型无效");
            long sequence;
            try {
                sequence = new BigDecimal(rawSequence.toString()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IOException("日志序号不是有效整数", e);
            }
            Object rawBookKey = json.get("bookKey");
            Object rawChapterId = json.get("chapterId");
            Object rawState = json.get("state");
            Object rawError = json.get("error");
            if (!(rawBookKey instanceof String) || !(rawChapterId instanceof String)
                    || !(rawState instanceof String) || !(rawError instanceof String)) {
                throw new IOException("日志字段类型无效");
            }
            Entry entry = new Entry(sequence, (String) rawBookKey, (String) rawChapterId,
                    (String) rawState, (String) rawError);
            validateEntry(entry);
            return entry;
        } catch (IOException e) {
            throw e;
        } catch (JSONException e) {
            throw new IOException("完整日志行JSON损坏", e);
        }
    }

    private static void validateEntry(Entry entry) throws IOException {
        if (entry == null) throw new IOException("日志记录为空");
        if (entry.sequence <= 0) throw new IOException("日志序号必须为正数");
        requireNonEmpty(entry.bookKey, "bookKey");
        requireNonEmpty(entry.chapterId, "chapterId");
        requireNonEmpty(entry.state, "state");
        if (entry.error == null) throw new IOException("日志错误字段为空值");
        if ("failed".equals(entry.state) && entry.error.isEmpty()) {
            throw new IOException("失败日志缺少错误类型");
        }
        if (!"ok".equals(entry.state) && !"failed".equals(entry.state)) {
            throw new IOException("日志状态无效");
        }
    }

    private static void requireNonEmpty(String value, String field) throws IOException {
        if (value == null || value.isEmpty()) throw new IOException("日志字段为空: " + field);
    }

    private static byte[] encode(Entry entry) throws IOException {
        long characters = (long) entry.bookKey.length() + entry.chapterId.length()
                + entry.state.length() + entry.error.length();
        if (characters > MAX_LINE_BYTES) throw new IOException("日志记录超过16KiB");

        JSONObject json = new JSONObject();
        try {
            json.put("sequence", entry.sequence);
            json.put("bookKey", entry.bookKey);
            json.put("chapterId", entry.chapterId);
            json.put("state", entry.state);
            json.put("error", entry.error);
        } catch (JSONException e) {
            throw new IOException("无法序列化日志记录", e);
        }
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(json.toString()));
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            return bytes;
        } catch (CharacterCodingException e) {
            throw new IOException("日志记录包含无效Unicode", e);
        }
    }

    private byte lastByte() throws IOException {
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long length = input.length();
            if (length <= 0) return 0;
            input.seek(length - 1);
            return input.readByte();
        }
    }

    private void truncateAndSync(long length) throws IOException {
        try (RandomAccessFile output = new RandomAccessFile(file, "rw")) {
            output.setLength(length);
            output.getFD().sync();
        }
    }
}
