package com.example.imnearhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class FeedbackActivity extends Activity {

    private static final int REQ_SOUND_SUCCESS = 1;
    private static final int REQ_SOUND_LOST    = 2;

    private CredentialsStore store;
    private CredentialsStore.FeedbackConfig cfg;

    private CheckBox cbSuccessEnabled;
    private TextView tvSuccessUri;
    private EditText etSuccessVolume;
    private CheckBox cbSuccessScreenOff;

    private CheckBox cbLostEnabled;
    private TextView tvLostUri;
    private EditText etLostVolume;
    private CheckBox cbLostScreenOff;

    private CheckBox cbVibrateEnabled;
    private EditText etPulseDuration;
    private EditText etDutyCycle;
    private EditText etPulseCount;
    private EditText etPauseBetweenSeries;
    private EditText etSeriesCount;
    private CheckBox cbVibrateScreenOff;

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

        // ── Звук при успехе ──────────────────────────────────────────
        addHeader(root, "Звук при успешном выполнении правила");

        cbSuccessEnabled = new CheckBox(this);
        cbSuccessEnabled.setText("Включить звук успеха");
        cbSuccessEnabled.setChecked(cfg.soundSuccessEnabled);
        UiUtils.addSpaced(this, root, cbSuccessEnabled, 4);

        tvSuccessUri = makeUriLabel(cfg.soundSuccessUri);
        UiUtils.addSpaced(this, root, tvSuccessUri, 2);

        LinearLayout rowSuccess = makeRow();
        Button btnPickSuccess = makeBtn("Выбрать звук...");
        btnPickSuccess.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openPicker(REQ_SOUND_SUCCESS, cfg.soundSuccessUri, "Звук успеха");
            }
        });
        Button btnTestSuccess = makeBtn("▶ Тест");
        btnTestSuccess.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                if (cfg.soundSuccessUri.length() == 0) {
                    Toast.makeText(FeedbackActivity.this, "Звук не выбран", Toast.LENGTH_SHORT).show();
                } else {
                    FeedbackPlayer.testSound(FeedbackActivity.this, cfg.soundSuccessUri);
                }
            }
        });
        rowSuccess.addView(btnPickSuccess, rowLpGrow());
        rowSuccess.addView(btnTestSuccess, rowLpFixed());
        UiUtils.addSpaced(this, root, rowSuccess, 4);

        addLabel(root, "Громкость (0–100):");
        etSuccessVolume = makeIntField(cfg.soundSuccessVolume);
        UiUtils.addSpaced(this, root, etSuccessVolume, 4);

        cbSuccessScreenOff = new CheckBox(this);
        cbSuccessScreenOff.setText("Только при выключенном экране");
        cbSuccessScreenOff.setChecked(cfg.soundSuccessScreenOffOnly);
        UiUtils.addSpaced(this, root, cbSuccessScreenOff, 12);

        // ── Звук при потере ──────────────────────────────────────────
        addHeader(root, "Звук при потере Wi-Fi");

        cbLostEnabled = new CheckBox(this);
        cbLostEnabled.setText("Включить звук потери сети");
        cbLostEnabled.setChecked(cfg.soundLostEnabled);
        UiUtils.addSpaced(this, root, cbLostEnabled, 4);

        tvLostUri = makeUriLabel(cfg.soundLostUri);
        UiUtils.addSpaced(this, root, tvLostUri, 2);

        LinearLayout rowLost = makeRow();
        Button btnPickLost = makeBtn("Выбрать звук...");
        btnPickLost.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                openPicker(REQ_SOUND_LOST, cfg.soundLostUri, "Звук потери сети");
            }
        });
        Button btnTestLost = makeBtn("▶ Тест");
        btnTestLost.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                if (cfg.soundLostUri.length() == 0) {
                    Toast.makeText(FeedbackActivity.this, "Звук не выбран", Toast.LENGTH_SHORT).show();
                } else {
                    FeedbackPlayer.testSound(FeedbackActivity.this, cfg.soundLostUri);
                }
            }
        });
        rowLost.addView(btnPickLost, rowLpGrow());
        rowLost.addView(btnTestLost, rowLpFixed());
        UiUtils.addSpaced(this, root, rowLost, 4);

        addLabel(root, "Громкость (0–100):");
        etLostVolume = makeIntField(cfg.soundLostVolume);
        UiUtils.addSpaced(this, root, etLostVolume, 4);

        cbLostScreenOff = new CheckBox(this);
        cbLostScreenOff.setText("Только при выключенном экране");
        cbLostScreenOff.setChecked(cfg.soundLostScreenOffOnly);
        UiUtils.addSpaced(this, root, cbLostScreenOff, 12);

        // ── Вибрация ─────────────────────────────────────────────────
        addHeader(root, "Вибрация (срабатывает при успехе)");

        cbVibrateEnabled = new CheckBox(this);
        cbVibrateEnabled.setText("Включить вибрацию");
        cbVibrateEnabled.setChecked(cfg.vibrateEnabled);
        UiUtils.addSpaced(this, root, cbVibrateEnabled, 8);

        addLabel(root, "Длительность импульса (мс):");
        etPulseDuration = makeIntField(cfg.pulseDurationMs);
        UiUtils.addSpaced(this, root, etPulseDuration, 4);

        addLabel(root, "Скважность — пауза между импульсами (% от длительности):");
        etDutyCycle = makeIntField(cfg.dutyCyclePercent);
        UiUtils.addSpaced(this, root, etDutyCycle, 4);

        addLabel(root, "Импульсов в серии:");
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
        UiUtils.addSpaced(this, root, cbVibrateScreenOff, 12);

        // ── Кнопки управления ────────────────────────────────────────
        Button btnSave = makeBtn("Сохранить");
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); Toast.makeText(FeedbackActivity.this,"Сохранено",Toast.LENGTH_SHORT).show(); }
        });
        UiUtils.addSpaced(this, root, btnSave, 8);

        LinearLayout rowTest = makeRow();

        Button btnTestVib = makeBtn("⚡ Тест вибрации");
        btnTestVib.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                FeedbackPlayer.testVibration(FeedbackActivity.this);
            }
        });

        rowTest.addView(btnTestVib, rowLpGrow());
        UiUtils.addSpaced(this, root, rowTest, 4);

        TextView tvNote = new TextView(this);
        tvNote.setText("Примечание: тест звука и тест вибрации работают даже при включённом экране — флаг «только при выключенном экране» при тесте игнорируется.");
        tvNote.setTextSize(12);
        tvNote.setTextColor(0xFF888888);
        UiUtils.addSpaced(this, root, tvNote, 8);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        String uri = data.getStringExtra(Intent.EXTRA_TEXT);
        if (uri == null) uri = "";
        if (req == REQ_SOUND_SUCCESS) {
            updateCfgSuccessUri(uri);
            tvSuccessUri.setText(friendlyUri(uri));
        } else if (req == REQ_SOUND_LOST) {
            updateCfgLostUri(uri);
            tvLostUri.setText(friendlyUri(uri));
        }
    }

    // ── Приватные хелперы ─────────────────────────────────────────────

    private void save() {
        int sv = parseInt(etSuccessVolume, 80);
        int lv = parseInt(etLostVolume, 80);
        int pd = parseInt(etPulseDuration, 200);
        int dc = parseInt(etDutyCycle, 50);
        int pc = parseInt(etPulseCount, 3);
        int ps = parseInt(etPauseBetweenSeries, 800);
        int sc = parseInt(etSeriesCount, 1);
        cfg = new CredentialsStore.FeedbackConfig(
                cbSuccessEnabled.isChecked(), cfg.soundSuccessUri, clamp(sv,0,100), cbSuccessScreenOff.isChecked(),
                cbLostEnabled.isChecked(),    cfg.soundLostUri,    clamp(lv,0,100), cbLostScreenOff.isChecked(),
                cbVibrateEnabled.isChecked(),
                Math.max(10,pd), clamp(dc,1,500), Math.max(1,pc), Math.max(0,ps), Math.max(1,sc),
                cbVibrateScreenOff.isChecked());
        store.saveFeedbackConfig(cfg);
    }

    private void openPicker(int reqCode, String currentUri, String title) {
        Intent i = new Intent(this, SoundPickerActivity.class);
        i.putExtra(SoundPickerActivity.EXTRA_TITLE, title);
        i.putExtra(SoundPickerActivity.EXTRA_CURRENT, currentUri);
        startActivityForResult(i, reqCode);
    }

    private void updateCfgSuccessUri(String uri) {
        cfg = new CredentialsStore.FeedbackConfig(
                cfg.soundSuccessEnabled, uri, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly,
                cfg.soundLostEnabled, cfg.soundLostUri, cfg.soundLostVolume, cfg.soundLostScreenOffOnly,
                cfg.vibrateEnabled, cfg.pulseDurationMs, cfg.dutyCyclePercent,
                cfg.pulseCount, cfg.pauseBetweenSeriesMs, cfg.seriesCount, cfg.vibrateScreenOffOnly);
        store.saveFeedbackConfig(cfg);
    }

    private void updateCfgLostUri(String uri) {
        cfg = new CredentialsStore.FeedbackConfig(
                cfg.soundSuccessEnabled, cfg.soundSuccessUri, cfg.soundSuccessVolume, cfg.soundSuccessScreenOffOnly,
                cfg.soundLostEnabled, uri, cfg.soundLostVolume, cfg.soundLostScreenOffOnly,
                cfg.vibrateEnabled, cfg.pulseDurationMs, cfg.dutyCyclePercent,
                cfg.pulseCount, cfg.pauseBetweenSeriesMs, cfg.seriesCount, cfg.vibrateScreenOffOnly);
        store.saveFeedbackConfig(cfg);
    }

    private void addHeader(LinearLayout p, String t) {
        TextView tv = new TextView(this); tv.setText(t); tv.setTextSize(15);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16); lp.bottomMargin = dp(4); p.addView(tv, lp);
    }
    private void addLabel(LinearLayout p, String t) {
        TextView tv = new TextView(this); tv.setText(t); tv.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6); p.addView(tv, lp);
    }
    private EditText makeIntField(int v) {
        EditText et = new EditText(this); et.setText(String.valueOf(v));
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); return et;
    }
    private TextView makeUriLabel(String uri) {
        TextView tv = new TextView(this); tv.setText(friendlyUri(uri));
        tv.setTextSize(12); tv.setTextColor(0xFF888888); return tv;
    }
    private Button makeBtn(String text) {
        Button b = new Button(this); b.setText(text); UiUtils.compact(this, b); return b;
    }
    private LinearLayout makeRow() {
        LinearLayout r = new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL); return r;
    }
    private LinearLayout.LayoutParams rowLpGrow() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(4); return lp;
    }
    private LinearLayout.LayoutParams rowLpFixed() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private String friendlyUri(String uri) {
        if (uri == null || uri.length() == 0) return "Звук не выбран";
        String n = BuiltinSounds.nameForUri(uri);
        if (n != null) return "Встроенный: " + n;
        int s = uri.lastIndexOf('/');
        return (s >= 0 && s < uri.length()-1) ? uri.substring(s+1) : uri;
    }
    private int parseInt(EditText et, int def) {
        try { return Integer.parseInt(et.getText().toString().trim()); } catch (NumberFormatException e) { return def; }
    }
    private int clamp(int v, int mn, int mx) { return v < mn ? mn : (v > mx ? mx : v); }
    private int dp(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }
}
