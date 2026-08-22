package com.example.imnearhome;

import android.app.Activity;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Экран настройки звука и вибрации.
 *
 * Разделы:
 *  — Звук при успехе (вкл, выбор, громкость, только при выкл. экране)
 *  — Звук при потере сети (аналогично)
 *  — Вибрация (параметры паттерна, флаг "только при выкл. экране")
 *
 * Без лямбд — совместимо с dalvik-exchange.
 */
public class FeedbackActivity extends Activity {

    private static final int REQ_SOUND_SUCCESS = 1;
    private static final int REQ_SOUND_LOST    = 2;

    private CredentialsStore store;
    private CredentialsStore.FeedbackConfig cfg;

    // Звук успеха
    private CheckBox  cbSuccessEnabled;
    private TextView  tvSuccessUri;
    private EditText  etSuccessVolume;
    private CheckBox  cbSuccessScreenOff;

    // Звук потери
    private CheckBox  cbLostEnabled;
    private TextView  tvLostUri;
    private EditText  etLostVolume;
    private CheckBox  cbLostScreenOff;

    // Вибрация
    private CheckBox  cbVibrateEnabled;
    private EditText  etPulseDuration;
    private EditText  etDutyCycle;
    private EditText  etPulseCount;
    private EditText  etPauseBetweenSeries;
    private EditText  etSeriesCount;
    private CheckBox  cbVibrateScreenOff;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Звук и вибрация");

        store = new CredentialsStore(this);
        cfg   = store.getFeedbackConfig();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);

        // ── Звук при успехе ─────────────────────────────────────────
        addHeader(root, "Звук при успешном выполнении правила");

        cbSuccessEnabled = new CheckBox(this);
        cbSuccessEnabled.setText("Включить звук успеха");
        cbSuccessEnabled.setChecked(cfg.soundSuccessEnabled);
        UiUtils.addSpaced(this, root, cbSuccessEnabled, 4);

        tvSuccessUri = makeUriLabel(cfg.soundSuccessUri);
        UiUtils.addSpaced(this, root, tvSuccessUri, 2);

        Button btnPickSuccess = new Button(this);
        btnPickSuccess.setText("Выбрать звук...");
        UiUtils.compact(this, btnPickSuccess);
        btnPickSuccess.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickSound(REQ_SOUND_SUCCESS, cfg.soundSuccessUri); }
        });
        UiUtils.addSpaced(this, root, btnPickSuccess, 4);

        addLabel(root, "Громкость (0–100):");
        etSuccessVolume = makeIntField(cfg.soundSuccessVolume);
        UiUtils.addSpaced(this, root, etSuccessVolume, 4);

        cbSuccessScreenOff = new CheckBox(this);
        cbSuccessScreenOff.setText("Только при выключенном экране");
        cbSuccessScreenOff.setChecked(cfg.soundSuccessScreenOffOnly);
        UiUtils.addSpaced(this, root, cbSuccessScreenOff, 12);

        // ── Звук при потере сети ─────────────────────────────────────
        addHeader(root, "Звук при потере Wi-Fi");

        cbLostEnabled = new CheckBox(this);
        cbLostEnabled.setText("Включить звук потери сети");
        cbLostEnabled.setChecked(cfg.soundLostEnabled);
        UiUtils.addSpaced(this, root, cbLostEnabled, 4);

        tvLostUri = makeUriLabel(cfg.soundLostUri);
        UiUtils.addSpaced(this, root, tvLostUri, 2);

        Button btnPickLost = new Button(this);
        btnPickLost.setText("Выбрать звук...");
        UiUtils.compact(this, btnPickLost);
        btnPickLost.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickSound(REQ_SOUND_LOST, cfg.soundLostUri); }
        });
        UiUtils.addSpaced(this, root, btnPickLost, 4);

        addLabel(root, "Громкость (0–100):");
        etLostVolume = makeIntField(cfg.soundLostVolume);
        UiUtils.addSpaced(this, root, etLostVolume, 4);

        cbLostScreenOff = new CheckBox(this);
        cbLostScreenOff.setText("Только при выключенном экране");
        cbLostScreenOff.setChecked(cfg.soundLostScreenOffOnly);
        UiUtils.addSpaced(this, root, cbLostScreenOff, 12);

        // ── Вибрация ─────────────────────────────────────────────────
        addHeader(root, "Вибрация");

        cbVibrateEnabled = new CheckBox(this);
        cbVibrateEnabled.setText("Включить вибрацию при успехе");
        cbVibrateEnabled.setChecked(cfg.vibrateEnabled);
        UiUtils.addSpaced(this, root, cbVibrateEnabled, 8);

        addLabel(root, "Длительность импульса (мс):");
        etPulseDuration = makeIntField(cfg.pulseDurationMs);
        UiUtils.addSpaced(this, root, etPulseDuration, 4);

        addLabel(root, "Скважность — пауза между импульсами (% от длительности):");
        etDutyCycle = makeIntField(cfg.dutyCyclePercent);
        UiUtils.addSpaced(this, root, etDutyCycle, 4);

        addLabel(root, "Импульсов в одной серии:");
        etPulseCount = makeIntField(cfg.pulseCount);
        UiUtils.addSpaced(this, root, etPulseCount, 4);

        addLabel(root, "Пауза между сериями (мс):");
        etPauseBetweenSeries = makeIntField(cfg.pauseBetweenSeriesMs);
        UiUtils.addSpaced(this, root, etPauseBetweenSeries, 4);

        addLabel(root, "Количество серий:");
        etSeriesCount = makeIntField(cfg.seriesCount);
        UiUtils.addSpaced(this, root, etSeriesCount, 4);

        cbVibrateScreenOff = new CheckBox(this);
        cbVibrateScreenOff.setText("Вибрация только при выключенном экране");
        cbVibrateScreenOff.setChecked(cfg.vibrateScreenOffOnly);
        UiUtils.addSpaced(this, root, cbVibrateScreenOff, 16);

        // ── Кнопки ───────────────────────────────────────────────────
        Button btnSave = new Button(this);
        btnSave.setText("Сохранить");
        UiUtils.compact(this, btnSave);
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });
        UiUtils.addSpaced(this, root, btnSave, 8);

        Button btnTest = new Button(this);
        btnTest.setText("Тест вибрации");
        UiUtils.compact(this, btnTest);
        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                FeedbackPlayer.onRuleSuccess(FeedbackActivity.this, "");
                Toast.makeText(FeedbackActivity.this, "Тест запущен", Toast.LENGTH_SHORT).show();
            }
        });
        UiUtils.addSpaced(this, root, btnTest, 4);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        String uriStr = uri != null ? uri.toString() : "";
        if (requestCode == REQ_SOUND_SUCCESS) {
            cfg = new CredentialsStore.FeedbackConfig(
                    cfg.soundSuccessEnabled, uriStr, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly,
                    cfg.soundLostEnabled, cfg.soundLostUri, cfg.soundLostVolume, cfg.soundLostScreenOffOnly,
                    cfg.vibrateEnabled, cfg.pulseDurationMs, cfg.dutyCyclePercent,
                    cfg.pulseCount, cfg.pauseBetweenSeriesMs, cfg.seriesCount, cfg.vibrateScreenOffOnly);
            tvSuccessUri.setText(friendlyUri(uriStr));
        } else if (requestCode == REQ_SOUND_LOST) {
            cfg = new CredentialsStore.FeedbackConfig(
                    cfg.soundSuccessEnabled, cfg.soundSuccessUri, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly,
                    cfg.soundLostEnabled, uriStr, cfg.soundLostVolume, cfg.soundLostScreenOffOnly,
                    cfg.vibrateEnabled, cfg.pulseDurationMs, cfg.dutyCyclePercent,
                    cfg.pulseCount, cfg.pauseBetweenSeriesMs, cfg.seriesCount, cfg.vibrateScreenOffOnly);
            tvLostUri.setText(friendlyUri(uriStr));
        }
    }

    private void save() {
        try {
            int successVol = parseInt(etSuccessVolume, 80);
            int lostVol    = parseInt(etLostVolume, 80);
            int pulseDur   = parseInt(etPulseDuration, 200);
            int duty       = parseInt(etDutyCycle, 50);
            int pulses     = parseInt(etPulseCount, 3);
            int pause      = parseInt(etPauseBetweenSeries, 800);
            int series     = parseInt(etSeriesCount, 1);

            cfg = new CredentialsStore.FeedbackConfig(
                    cbSuccessEnabled.isChecked(), cfg.soundSuccessUri,
                    clamp(successVol, 0, 100), cbSuccessScreenOff.isChecked(),
                    cbLostEnabled.isChecked(), cfg.soundLostUri,
                    clamp(lostVol, 0, 100), cbLostScreenOff.isChecked(),
                    cbVibrateEnabled.isChecked(),
                    Math.max(10, pulseDur), clamp(duty, 1, 500),
                    Math.max(1, pulses), Math.max(0, pause),
                    Math.max(1, series), cbVibrateScreenOff.isChecked());

            store.saveFeedbackConfig(cfg);
            Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void pickSound(int requestCode, String currentUri) {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,
                RingtoneManager.TYPE_NOTIFICATION | RingtoneManager.TYPE_ALARM | RingtoneManager.TYPE_RINGTONE);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        if (currentUri != null && currentUri.length() > 0) {
            try {
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri));
            } catch (Exception ignored) {}
        }
        startActivityForResult(intent, requestCode);
    }

    // ── Утилиты ───────────────────────────────────────────────────────

    private void addHeader(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        lp.bottomMargin = dp(4);
        parent.addView(tv, lp);
    }

    private void addLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        parent.addView(tv, lp);
    }

    private EditText makeIntField(int value) {
        EditText et = new EditText(this);
        et.setText(String.valueOf(value));
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        return et;
    }

    private TextView makeUriLabel(String uri) {
        TextView tv = new TextView(this);
        tv.setText(friendlyUri(uri));
        tv.setTextSize(12);
        tv.setTextColor(0xFF888888);
        return tv;
    }

    private String friendlyUri(String uri) {
        if (uri == null || uri.length() == 0) return "Звук не выбран";
        int lastSlash = uri.lastIndexOf('/');
        return lastSlash >= 0 && lastSlash < uri.length() - 1
                ? uri.substring(lastSlash + 1) : uri;
    }

    private int parseInt(EditText et, int def) {
        try { return Integer.parseInt(et.getText().toString().trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private int clamp(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
