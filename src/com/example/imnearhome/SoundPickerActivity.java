package com.example.imnearhome;

import android.app.Activity;
import android.content.Intent;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Экран выбора звука.
 *
 * Вызывается через startActivityForResult(). Возвращает выбранный URI
 * в Intent.EXTRA_TEXT (или пустую строку = без звука).
 *
 * Параметры при запуске:
 *   EXTRA_TITLE   — заголовок (опционально)
 *   EXTRA_CURRENT — текущий URI (опционально, для подсветки)
 *
 * Две секции:
 *   — Встроенные звуки (builtin_1..8) с кнопкой ▶ Прослушать
 *   — «Выбрать из телефона» через RingtoneManager
 *   — «Без звука» — возвращает ""
 */
public class SoundPickerActivity extends Activity {

    public static final String EXTRA_TITLE   = "sound_picker_title";
    public static final String EXTRA_CURRENT = "sound_picker_current";

    private static final int REQ_RINGTONE = 1;

    private MediaPlayer previewPlayer;
    private String currentUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        setTitle(title != null ? title : "Выбор звука");
        currentUri = getIntent().getStringExtra(EXTRA_CURRENT);
        if (currentUri == null) currentUri = "";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);

        // ── Встроенные звуки ─────────────────────────────────────────
        addHeader(root, "Встроенные звуки");

        for (int i = 0; i < BuiltinSounds.ALL.length; i++) {
            final BuiltinSounds.Sound sound = BuiltinSounds.ALL[i];
            final String uri = sound.toUri();

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            // Выбрать кнопка
            Button btnSelect = new Button(this);
            boolean isCurrent = uri.equals(currentUri);
            btnSelect.setText(isCurrent ? "✓ " + sound.name : sound.name);
            if (isCurrent) btnSelect.setTextColor(0xFF1976D2);
            LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lpBtn.rightMargin = dp(8);
            UiUtils.compact(this, btnSelect);
            btnSelect.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { returnUri(uri); }
            });
            row.addView(btnSelect, lpBtn);

            // ▶ Прослушать
            Button btnPlay = new Button(this);
            btnPlay.setText("▶");
            UiUtils.compact(this, btnPlay);
            LinearLayout.LayoutParams lpPlay = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            btnPlay.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { previewSound(uri); }
            });
            row.addView(btnPlay, lpPlay);

            LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lpRow.bottomMargin = dp(4);
            root.addView(row, lpRow);
        }

        // ── Из телефона ───────────────────────────────────────────────
        addHeader(root, "Из памяти телефона");

        Button btnPhone = new Button(this);
        btnPhone.setText("Выбрать звук / мелодию...");
        UiUtils.compact(this, btnPhone);
        btnPhone.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openRingtonePicker(); }
        });
        UiUtils.addSpaced(this, root, btnPhone, 12);

        // ── Без звука ─────────────────────────────────────────────────
        addHeader(root, "Отключить");

        Button btnNone = new Button(this);
        btnNone.setText("Без звука");
        UiUtils.compact(this, btnNone);
        btnNone.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { returnUri(""); }
        });
        UiUtils.addSpaced(this, root, btnNone, 4);

        // Показываем текущий выбор
        if (currentUri.length() > 0 && !BuiltinSounds.isBuiltin(currentUri)) {
            TextView tvCurrent = new TextView(this);
            tvCurrent.setTextSize(12);
            tvCurrent.setTextColor(0xFF666666);
            tvCurrent.setText("Текущий звук из телефона: " + friendlyUri(currentUri));
            UiUtils.addSpaced(this, root, tvCurrent, 4);

            Button btnPreviewCurrent = new Button(this);
            btnPreviewCurrent.setText("▶ Прослушать текущий");
            UiUtils.compact(this, btnPreviewCurrent);
            final String cu = currentUri;
            btnPreviewCurrent.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { previewSound(cu); }
            });
            UiUtils.addSpaced(this, root, btnPreviewCurrent, 4);
        }

        // Стоп превью
        Button btnStop = new Button(this);
        btnStop.setText("⬛ Стоп");
        UiUtils.compact(this, btnStop);
        btnStop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { stopPreview(); }
        });
        UiUtils.addSpaced(this, root, btnStop, 4);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_RINGTONE && res == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            returnUri(uri != null ? uri.toString() : "");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPreview();
    }

    private void openRingtonePicker() {
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,
                RingtoneManager.TYPE_ALL);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true);
        intent.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        if (currentUri.length() > 0 && !BuiltinSounds.isBuiltin(currentUri)) {
            try {
                intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        Uri.parse(currentUri));
            } catch (Exception ignored) {}
        }
        startActivityForResult(intent, REQ_RINGTONE);
    }

    private void previewSound(String uri) {
        stopPreview();
        if (uri == null || uri.length() == 0) return;
        try {
            previewPlayer = new MediaPlayer();
            previewPlayer.setDataSource(this, Uri.parse(uri));
            previewPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) { mp.release(); previewPlayer = null; }
            });
            previewPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int w, int e) {
                    mp.release(); previewPlayer = null;
                    Toast.makeText(SoundPickerActivity.this, "Ошибка воспроизведения", Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            previewPlayer.prepareAsync();
            previewPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer mp) { mp.start(); }
            });
        } catch (Exception e) {
            if (previewPlayer != null) { previewPlayer.release(); previewPlayer = null; }
            Toast.makeText(this, "Не удалось открыть звук", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPreview() {
        if (previewPlayer != null) {
            try { if (previewPlayer.isPlaying()) previewPlayer.stop(); previewPlayer.release(); }
            catch (Exception ignored) {}
            previewPlayer = null;
        }
    }

    private void returnUri(String uri) {
        stopPreview();
        Intent result = new Intent();
        result.putExtra(Intent.EXTRA_TEXT, uri);
        setResult(RESULT_OK, result);
        finish();
    }

    private void addHeader(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16); lp.bottomMargin = dp(6);
        parent.addView(tv, lp);
    }

    private String friendlyUri(String uri) {
        if (uri == null || uri.length() == 0) return "не выбран";
        int s = uri.lastIndexOf('/');
        return (s >= 0 && s < uri.length()-1) ? uri.substring(s+1) : uri;
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
