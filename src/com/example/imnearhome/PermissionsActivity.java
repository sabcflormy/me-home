package com.example.imnearhome;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Разрешения, автозапуск и самопроверка — всё в одном месте, по пунктам.
 *
 * Программно проверяемые пункты:
 *  - разрешение на геолокацию (нужно для чтения SSID)
 *  - включена ли служба геолокации на телефоне
 *  - разрешение на уведомления (Android 13+)
 *  - не отключены ли уведомления для приложения вручную
 *  - освобождено ли приложение от стандартной Android-экономии батареи
 *  - запущена ли сама служба слежения
 *
 * Пункты, которые Android НЕ даёт проверить программно (у Xiaomi/HyperOS
 * нет публичного API узнать их состояние — только перейти к экрану):
 *  - автозапуск в фоне (MIUI/HyperOS)
 *  - "Экономия батареи: без ограничений" именно в разделе MIUI/HyperOS
 *  - закрепление приложения в списке недавних (нет вообще никакого API)
 * По данным на 2026 год HyperOS иногда сбрасывает эти настройки после
 * крупных обновлений системы — стоит заглядывать сюда не только один раз.
 */
public class PermissionsActivity extends Activity {

    private LinearLayout container;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scrollView = new ScrollView(this);
        container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(UiUtils.dp(this, 16), UiUtils.dp(this, 16), UiUtils.dp(this, 16), UiUtils.dp(this, 24));
        scrollView.addView(container);
        setContentView(scrollView);

        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        rebuild();
    }

    private void rebuild() {
        container.removeAllViews();

        TextView title = new TextView(this);
        title.setText("Разрешения и автозапуск");
        title.setTextSize(20);
        title.setTypeface(null, Typeface.BOLD);
        container.addView(title);

        container.addView(UiUtils.header(this, "Проверяется автоматически"));

        addCheckRow("Разрешение на геолокацию",
                "Без него SSID сети не читается вообще.",
                hasLocationPermission(this),
                "Запросить",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1001);
                    }
                });

        addCheckRow("Служба геолокации на телефоне",
                "Даже с разрешением, без включённой службы геолокации Android вернёт пустой SSID.",
                isLocationEnabled(this),
                "Открыть настройки",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    }
                });

        addCheckRow("Разрешение на уведомления",
                "С Android 13 без него уведомление службы может не показаться.",
                hasNotificationPermission(this),
                "Запросить",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1002);
                        }
                    }
                });

        addCheckRow("Уведомления не отключены вручную",
                "Проверка на случай, если уведомления для приложения выключили в настройках.",
                areNotificationsEnabled(this),
                "Открыть настройки уведомлений",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openNotificationSettings();
                    }
                });

        addCheckRow("Освобождено от Android-экономии батареи",
                "Стандартный механизм Android (Doze) — отдельно от собственной экономии батареи HyperOS/MIUI ниже.",
                isIgnoringBatteryOptimizations(this),
                "Запросить исключение",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestIgnoreBatteryOptimizations();
                    }
                });

        addCheckRow("Служба слежения за Wi-Fi запущена",
                "Если выключена — автоматика работать не будет вообще.",
                UiUtils.isServiceRunning(this),
                "Запустить",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        UiUtils.startHomeAutomationService(PermissionsActivity.this);
                        rebuild();
                    }
                });

        container.addView(UiUtils.header(this,
                "Проверить самому (у Xiaomi нет способа спросить систему программно)"));

        addManualRow("Автозапуск (HyperOS/MIUI)",
                "Настройки \u2192 Приложения \u2192 Me home \u2192 Разрешения приложения \u2192 Автозапуск в фоне \u2192 Разрешить.",
                "Открыть автозапуск",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        tryOpenMiuiAutostart();
                    }
                });

        addManualRow("Экономия батареи (HyperOS/MIUI, отдельно от Android)",
                "В карточке приложения найдите пункт про батарею и поставьте «Без ограничений».",
                "Открыть страницу приложения",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openAppInfoSettings();
                    }
                });

        addManualRow("Закрепить в списке недавних",
                "В списке недавних приложений потяните карточку «Me home» вниз до появления значка замка́. Проверить это программно нельзя вообще — только руками.",
                null, null);

        TextView note = new TextView(this);
        note.setTextSize(11);
        note.setText("\nПо данным за 2026 год HyperOS иногда сбрасывает автозапуск и исключения из батареи после крупных обновлений системы — стоит проверять этот экран не только один раз, а особенно после каждого обновления прошивки.");
        container.addView(note);
    }

    static boolean hasLocationPermission(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isLocationEnabled(Context ctx) {
        LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        try {
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    static boolean hasNotificationPermission(Context ctx) {
        if (android.os.Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean areNotificationsEnabled(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return true;
            // areNotificationsEnabled() появился в API 24 — нашего API23 jar-а
            // не хватает для прямого вызова, идём через рефлексию.
            java.lang.reflect.Method m = nm.getClass().getMethod("areNotificationsEnabled");
            Object result = m.invoke(nm);
            return !(result instanceof Boolean) || (Boolean) result;
        } catch (Exception e) {
            return true;
        }
    }

    static boolean isIgnoringBatteryOptimizations(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    static int countIssues(Context ctx) {
        int issues = 0;
        if (!hasLocationPermission(ctx)) issues++;
        if (!isLocationEnabled(ctx)) issues++;
        if (!hasNotificationPermission(ctx)) issues++;
        if (!areNotificationsEnabled(ctx)) issues++;
        if (!isIgnoringBatteryOptimizations(ctx)) issues++;
        if (!UiUtils.isServiceRunning(ctx)) issues++;
        return issues;
    }

    private void requestIgnoreBatteryOptimizations() {
        try {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Exception e) {
            openAppInfoSettings();
        }
    }

    private void openNotificationSettings() {
        try {
            Intent intent = new Intent("android.settings.APP_NOTIFICATION_SETTINGS");
            intent.putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
            startActivity(intent);
        } catch (Exception e) {
            openAppInfoSettings();
        }
    }

    private void openAppInfoSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void tryOpenMiuiAutostart() {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"));
            startActivity(intent);
        } catch (Exception e) {
            openAppInfoSettings();
        }
    }

    private void addCheckRow(String title, String description, boolean ok, String buttonLabel, View.OnClickListener onClick) {
        LinearLayout card = makeCard();

        TextView titleView = new TextView(this);
        titleView.setText((ok ? "\u2713 " : "\u2717 ") + title);
        titleView.setTextSize(14);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setTextColor(ok ? 0xFF2E7D32 : 0xFFC62828);
        card.addView(titleView);

        TextView descView = new TextView(this);
        descView.setText(description);
        descView.setTextSize(12);
        card.addView(descView);

        if (!ok && buttonLabel != null) {
            Button btn = new Button(this);
            btn.setText(buttonLabel);
            UiUtils.compact(this, btn);
            btn.setOnClickListener(onClick);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = UiUtils.dp(this, 6);
            card.addView(btn, lp);
        }

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = UiUtils.dp(this, 8);
        container.addView(card, cardLp);
    }

    private void addManualRow(String title, String description, String buttonLabel, View.OnClickListener onClick) {
        LinearLayout card = makeCard();

        TextView titleView = new TextView(this);
        titleView.setText("\u2022 " + title);
        titleView.setTextSize(14);
        titleView.setTypeface(null, Typeface.BOLD);
        card.addView(titleView);

        TextView descView = new TextView(this);
        descView.setText(description);
        descView.setTextSize(12);
        card.addView(descView);

        if (buttonLabel != null) {
            Button btn = new Button(this);
            btn.setText(buttonLabel);
            UiUtils.compact(this, btn);
            btn.setOnClickListener(onClick);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = UiUtils.dp(this, 6);
            card.addView(btn, lp);
        }

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = UiUtils.dp(this, 8);
        container.addView(card, cardLp);
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(UiUtils.dp(this, 10), UiUtils.dp(this, 8), UiUtils.dp(this, 10), UiUtils.dp(this, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFEDEDF2);
        bg.setCornerRadius(UiUtils.dp(this, 8));
        card.setBackground(bg);
        return card;
    }
}
