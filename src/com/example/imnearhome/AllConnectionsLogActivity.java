package com.example.imnearhome;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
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
 * Настройка журнала всех подключений.
 *
 * — Включить запись всех подключений (с именем правила или "—")
 * — Дополнительно писать в локальный файл по произвольному пути
 * — Запрос разрешения WRITE_EXTERNAL_STORAGE (Android < 10)
 */
public class AllConnectionsLogActivity extends Activity {

    private static final int REQ_STORAGE = 101;

    private CredentialsStore store;
    private CheckBox  cbEnabled;
    private CheckBox  cbLocalEnabled;
    private EditText  etLocalPath;
    private TextView  tvPrivatePath;
    private Button    btnPermission;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Журнал всех подключений");

        store = new CredentialsStore(this);
        CredentialsStore.AllConnectionsLogConfig cfg = store.getAllConnectionsLogConfig();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);

        // Описание
        TextView tvDesc = new TextView(this);
        tvDesc.setText(
            "Запись абсолютно всех Wi-Fi подключений в хронологический файл. " +
            "Для каждой сети сохраняется: дата/время, SSID и имя сработавшего правила " +
            "(или «—» если правила нет).\n\n" +
            "Файл по умолчанию: Documents/all_connections.txt");
        tvDesc.setTextSize(13);
        UiUtils.addSpaced(this, root, tvDesc, 16);

        // Включить запись
        cbEnabled = new CheckBox(this);
        cbEnabled.setText("Записывать все подключения");
        cbEnabled.setChecked(cfg.enabled);
        UiUtils.addSpaced(this, root, cbEnabled, 12);

        // Разделитель
        addHeader(root, "Дополнительный локальный файл");

        TextView tvLocalDesc = new TextView(this);
        tvLocalDesc.setText(
            "Помимо Documents/all_connections.txt можно дублировать лог по произвольному пути. " +
            "На Android 10+ запись в произвольную папку требует разрешения «Доступ ко всем файлам»; " +
            "если путь недоступен — запись в Documents/all_connections.txt всё равно работает.");
        tvLocalDesc.setTextSize(12);
        tvLocalDesc.setTextColor(0xFF666666);
        UiUtils.addSpaced(this, root, tvLocalDesc, 8);

        cbLocalEnabled = new CheckBox(this);
        cbLocalEnabled.setText("Дополнительно писать в локальный файл");
        cbLocalEnabled.setChecked(cfg.localEnabled);
        UiUtils.addSpaced(this, root, cbLocalEnabled, 8);

        addLabel(root, "Путь к файлу (пусто = Documents/all_connections.txt):");
        etLocalPath = new EditText(this);
        etLocalPath.setText(cfg.localPath);
        etLocalPath.setHint("/storage/emulated/0/Documents/all_connections.txt");
        etLocalPath.setSingleLine(true);
        UiUtils.addSpaced(this, root, etLocalPath, 12);

        // Разрешение хранилища (только < Android 10)
        if (Build.VERSION.SDK_INT < 29) {
            btnPermission = new Button(this);
            updatePermissionButton();
            UiUtils.compact(this, btnPermission);
            btnPermission.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    requestPermissions(
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
                }
            });
            UiUtils.addSpaced(this, root, btnPermission, 8);
        } else {
            TextView tvNewAndroid = new TextView(this);
            tvNewAndroid.setText("Android 10+: для записи в Documents/all_connections.txt разрешения не нужны (используется MediaStore). Для произвольного пути — управление файлами в настройках системы → Специальный доступ.");
            tvNewAndroid.setTextSize(12);
            tvNewAndroid.setTextColor(0xFF888888);
            UiUtils.addSpaced(this, root, tvNewAndroid, 8);
        }

        // Путь к приватному файлу
        addHeader(root, "Расположение файлов");
        tvPrivatePath = new TextView(this);
        tvPrivatePath.setTextSize(12);
        tvPrivatePath.setTextColor(0xFF444444);
        tvPrivatePath.setText(
            "Приватный (основной):  " + Logger.getAllConnectionsPath(this) +
            "\nPublic Documents:       Documents/all_connections.txt");
        UiUtils.addSpaced(this, root, tvPrivatePath, 16);

        // Кнопки
        Button btnSave = new Button(this);
        btnSave.setText("Сохранить");
        UiUtils.compact(this, btnSave);
        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });
        UiUtils.addSpaced(this, root, btnSave, 8);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQ_STORAGE && btnPermission != null) {
            updatePermissionButton();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (btnPermission != null) updatePermissionButton();
    }

    private void save() {
        String path = etLocalPath.getText().toString().trim();
        store.saveAllConnectionsLogConfig(
            cbEnabled.isChecked(),
            cbLocalEnabled.isChecked(),
            path);
        Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
    }

    private void updatePermissionButton() {
        if (btnPermission == null) return;
        boolean granted = checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
        btnPermission.setText(granted
            ? "✓ Доступ к хранилищу разрешён"
            : "Запросить доступ к хранилищу");
        btnPermission.setEnabled(!granted);
    }

    private void addHeader(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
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

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
