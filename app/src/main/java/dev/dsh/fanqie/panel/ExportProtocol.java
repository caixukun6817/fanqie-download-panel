package dev.dsh.fanqie.panel;

import android.os.Bundle;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

/** Only small metadata and one already-open file descriptor cross Binder. */
final class ExportProtocol {
    static final String MODULE="io.github.caixukun6817.fanqieassistant";
    // Installation identity differs from the retained Java/Kotlin namespace.
    static final String SERVICE="dev.dsh.fanqie.panel.ExportService", ACTIVITY="dev.dsh.fanqie.panel.MainActivity";
    static final String ACTION=MODULE+".export.BIND";
    static final String ID="id", NAME="name", FD="fd", URI="uri", ERROR_TEXT="error";
    static final int VERSION=1, START=10, READY=1, COMMIT=2, ABORT=3, SUCCESS=4, ERROR=5;
    static final long TIMEOUT_MS=600_000L;
    private ExportProtocol() {}
    static void send(Messenger target,int code,String id,Bundle values,Messenger reply) throws RemoteException {
        Bundle data=values==null?new Bundle():values;
        data.putString(ID,id);
        Message message=Message.obtain();message.what=code;message.arg1=VERSION;
        message.setData(data);message.replyTo=reply;target.send(message);
    }
}
