package dev.dsh.fanqie.panel;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared visual language for the module page, reader panel, dialogs and feedback. */
final class UiKit {
    static final int BACKGROUND=0xff111820;
    static final int SURFACE=0xff19232d;
    static final int SURFACE_CONTAINER=0xff202c38;
    static final int SURFACE_HIGH=0xff293746;
    static final int OUTLINE=0xff344454;
    static final int TEXT=0xfff3f5f7;
    static final int MUTED=0xffb1bfcd;
    static final int SOFT=0xff90a1b4;
    static final int ACCENT=0xffff795a;
    static final int ACCENT_SOFT=0xff3a2522;
    static final int ON_ACCENT=0xff2b1710;
    static final int GOOD=0xff89d9b6;
    static final int WARNING=0xffffce88;
    static final int ERROR=0xffffa19a;

    private UiKit() {}

    static int dp(Context context,int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}

    static GradientDrawable shape(Context context,int color,int radiusDp,int stroke){
        GradientDrawable drawable=new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context,radiusDp));
        if(stroke!=0)drawable.setStroke(dp(context,1),stroke);
        return drawable;
    }

    static TextView text(Context context,CharSequence value,int sizeSp,int color,boolean bold){
        TextView view=new TextView(context);
        view.setText(value);view.setTextColor(color);view.setTextSize(sizeSp);
        view.setIncludeFontPadding(false);view.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return view;
    }

    static TextView sectionTitle(Context context,String title){
        TextView view=text(context,title,12,SOFT,true);
        view.setLetterSpacing(.045f);
        view.setPadding(dp(context,4),dp(context,2),dp(context,4),dp(context,7));
        return view;
    }

    static LinearLayout card(Context context){
        LinearLayout view=new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(context,16),dp(context,15),dp(context,16),dp(context,15));
        view.setBackground(shape(context,SURFACE_CONTAINER,20,0));
        return view;
    }

    static void styleButton(Button button,boolean primary){
        Context context=button.getContext();
        button.setAllCaps(false);button.setTextSize(14);button.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        button.setMinHeight(dp(context,48));button.setMinimumHeight(dp(context,48));
        button.setPadding(dp(context,16),dp(context,8),dp(context,16),dp(context,8));
        int textColor=primary?ON_ACCENT:TEXT;
        button.setTextColor(new ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{SOFT,textColor}));
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},shape(context,SURFACE,14,0));
        states.addState(new int[]{android.R.attr.state_pressed},shape(context,primary?0xffef694b:SURFACE_HIGH,14,0));
        states.addState(new int[]{android.R.attr.state_focused},shape(context,primary?0xffef694b:SURFACE_HIGH,14,primary?0:OUTLINE));
        states.addState(new int[0],shape(context,primary?ACCENT:SURFACE_HIGH,14,primary?0:OUTLINE));
        button.setBackground(states);button.setElevation(primary?dp(context,1):0);
    }

    static TextView action(Context context,String label,boolean primary,Runnable run){
        TextView view=text(context,label,13,primary?ON_ACCENT:TEXT,true);
        view.setGravity(Gravity.CENTER);view.setPadding(dp(context,14),dp(context,10),dp(context,14),dp(context,10));
        view.setMinHeight(dp(context,46));view.setClickable(true);view.setFocusable(true);
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},shape(context,SURFACE,14,0));
        states.addState(new int[]{android.R.attr.state_pressed},shape(context,primary?0xffef694b:SURFACE_HIGH,14,0));
        states.addState(new int[]{android.R.attr.state_focused},shape(context,primary?0xffef694b:SURFACE_HIGH,14,primary?0:OUTLINE));
        states.addState(new int[0],shape(context,primary?ACCENT:SURFACE_HIGH,14,primary?0:OUTLINE));
        view.setBackground(states);view.setOnClickListener(v->{if(view.isEnabled())run.run();});
        return view;
    }

    static void styleEditText(EditText edit){
        Context context=edit.getContext();
        edit.setTextColor(TEXT);edit.setHintTextColor(SOFT);edit.setTextSize(15);
        edit.setPadding(dp(context,14),dp(context,12),dp(context,14),dp(context,12));
        edit.setMinHeight(dp(context,50));edit.setSingleLine(true);
        edit.setBackground(shape(context,SURFACE_HIGH,14,OUTLINE));
    }

    static void styleCheckBox(CheckBox check){
        Context context=check.getContext();check.setTextColor(MUTED);check.setTextSize(14);
        check.setMinHeight(dp(context,48));check.setPadding(dp(context,4),dp(context,6),dp(context,4),dp(context,6));
        if(android.os.Build.VERSION.SDK_INT>=21)check.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,SOFT}));
    }

    static void styleStatus(View view,String message){
        view.setBackground(shape(view.getContext(),statusColor(message)==GOOD?0xff1e352f:
                statusColor(message)==ERROR?0xff3a292b:statusColor(message)==WARNING?0xff362f24:SURFACE_HIGH,12,0));
    }

    static int statusColor(String message){
        String value=message==null?"":message;
        if(value.contains("失败")||value.contains("错误")||value.contains("超时")||value.contains("不可用")||value.contains("未确认")||value.contains("重试"))return ERROR;
        if(value.contains("成功")||value.contains("完成")||value.contains("已确认")||value.contains("已收到"))return GOOD;
        if(value.contains("正在")||value.contains("等待")||value.contains("尚未")||value.contains("待应用")||value.contains("未应用"))return WARNING;
        return MUTED;
    }

    static AlertDialog.Builder dialogBuilder(Context context){
        int theme=ExportProtocol.MODULE.equals(context.getPackageName())?R.style.AppDialogTheme:android.R.style.Theme_Material_Dialog_Alert;
        return new AlertDialog.Builder(context,theme);
    }

    /** Called after show() so Android has created the dialog buttons and window. */
    static void styleDialog(AlertDialog dialog){
        Window window=dialog.getWindow();
        if(window!=null)window.setBackgroundDrawable(shape(dialog.getContext(),SURFACE_CONTAINER,22,OUTLINE));
        TextView message=dialog.findViewById(android.R.id.message);
        if(message!=null){message.setTextColor(MUTED);message.setLineSpacing(dp(dialog.getContext(),2),1f);}
        for(int id:new int[]{-1,-2,-3}){
            Button button=dialog.getButton(id);
            if(button!=null){
                button.setTextColor(id==-1?ACCENT:TEXT);button.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                button.setMinHeight(dp(dialog.getContext(),44));
            }
        }
    }

}
