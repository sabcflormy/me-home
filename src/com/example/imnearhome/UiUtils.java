package com.example.imnearhome;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Общие мелочи для вёрстки, чтобы не повторять их в каждом Activity.
 * Никаких лямбд/method reference — только обычные классы, т.к. наш dex-тул
 * (dalvik-exchange) неправильно обрабатывает invokedynamic (см. историю
 * с JSch).
 */
public class UiUtils {

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    /** Срезает раздутые системные отступы кнопки. */
    public static void compact(Context ctx, Button b) {
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setMinimumHeight(0);
        b.setMinHeight(0);
        int padH = dp(ctx, 10);
        int padV = dp(ctx, 6);
        b.setPadding(padH, padV, padH, padV);
        b.setTextSize(13);
        b.setAllCaps(false);
    }

    public static TextView header(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(16);
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 18);
        lp.bottomMargin = dp(ctx, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static void addSpaced(Context ctx, LinearLayout parent, View child, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, topMarginDp);
        parent.addView(child, lp);
    }

    /** Запускает HomeAutomationService, учитывая, что наш android.jar (API23)
     * не знает метод startForegroundService (появился в API26) — вызываем
     * через рефлексию, как и в остальных подобных местах проекта. */
    public static void startHomeAutomationService(Context ctx) {
        android.content.Intent intent = new android.content.Intent(ctx, HomeAutomationService.class);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                java.lang.reflect.Method m = Context.class.getMethod("startForegroundService", android.content.Intent.class);
                m.invoke(ctx, intent);
                return;
            } catch (Exception ignored) {
            }
        }
        ctx.startService(intent);
    }

    public static boolean isServiceRunning(Context ctx) {
        android.app.ActivityManager am =
                (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        try {
            for (android.app.ActivityManager.RunningServiceInfo info : am.getRunningServices(Integer.MAX_VALUE)) {
                if (HomeAutomationService.class.getName().equals(info.service.getClassName())) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}
