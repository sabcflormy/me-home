package com.example.imnearhome;
import android.content.Intent;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Правила: ГРУППА SSID -> (роутер по SSH ИЛИ локально через root) -> команда.
 * Несколько SSID в одной группе (например разные, никак не связанные
 * роутеры рядом с домом) считаются ОДНИМ правилом — переключение телефона
 * между ними внутри cooldown-окна не считается новым событием, а вот
 * действительно другое правило (другое место) — считается независимо.
 * Настройка самих роутеров вынесена в RoutersActivity.
 */
public class RouterRulesActivity extends Activity {

    private CredentialsStore store;
    private LinearLayout rulesListContainer;
    private LinearLayout workingSsidsContainer;
    private TextView statusText;
    private final ExecutorService testExecutor = Executors.newSingleThreadExecutor();

    private EditText ssidInput, commandInput, labelInput;
    private TextView tvRuleSound;
    private String   workingRuleSoundUri = "";
    private static final int REQ_RULE_SOUND = 77;
    private Spinner routerSpinner;
    private RadioGroup executionModeGroup;
    private RadioButton sshRadio, localRadio;
    private Button addRuleBtn;
    private List<CredentialsStore.RouterProfile> spinnerRouters = new ArrayList<CredentialsStore.RouterProfile>();
    private final List<String> workingSsids = new ArrayList<String>();

    private String editingRuleId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new CredentialsStore(this);

        ssidInput = new EditText(this);
        ssidInput.setHint("SSID сети (можно добавить несколько в одну группу)");

        workingSsidsContainer = new LinearLayout(this);
        workingSsidsContainer.setOrientation(LinearLayout.VERTICAL);

        Button addSsidBtn = new Button(this);
        addSsidBtn.setText("Добавить SSID в группу этого правила");
        UiUtils.compact(this, addSsidBtn);
        addSsidBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String ssid = ssidInput.getText().toString().trim();
                if (ssid.length() == 0) {
                    statusText.setText("Введите SSID перед добавлением");
                    return;
                }
                if (!workingSsids.contains(ssid)) workingSsids.add(ssid);
                ssidInput.getText().clear();
                refreshWorkingSsidsList();
            }
        });

        sshRadio = new RadioButton(this);
        sshRadio.setText("По SSH (роутер)");
        sshRadio.setChecked(true);

        localRadio = new RadioButton(this);
        localRadio.setText("Локально на этом телефоне (нужен root)");

        executionModeGroup = new RadioGroup(this);
        executionModeGroup.setOrientation(RadioGroup.VERTICAL);
        executionModeGroup.addView(sshRadio);
        executionModeGroup.addView(localRadio);
        executionModeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                updateModeVisibility();
            }
        });

        routerSpinner = new Spinner(this);

        commandInput = new EditText(this);
        commandInput.setHint("Команда, напр. sh /root/scripts/arrive-home.sh (или локальная команда для root-режима)");

        labelInput = new EditText(this);
        labelInput.setHint("Название правила (для уведомления)");

        tvRuleSound = new TextView(this);
        tvRuleSound.setTextSize(12);
        tvRuleSound.setTextColor(0xFF666666);
        tvRuleSound.setText("Индивидуальный звук: не выбран");

        statusText = new TextView(this);
        statusText.setTextSize(13);

        rulesListContainer = new LinearLayout(this);
        rulesListContainer.setOrientation(LinearLayout.VERTICAL);

        Button manageRoutersBtn = new Button(this);
        manageRoutersBtn.setText("Управление роутерами");
        UiUtils.compact(this, manageRoutersBtn);
        manageRoutersBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(RouterRulesActivity.this, RoutersActivity.class));
            }
        });

        addRuleBtn = new Button(this);
        addRuleBtn.setText("Добавить правило");
        UiUtils.compact(this, addRuleBtn);
        addRuleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (workingSsids.isEmpty()) {
                    statusText.setText("Добавьте хотя бы один SSID в группу (кнопка выше)");
                    return;
                }

                boolean isLocal = localRadio.isChecked();
                String routerId = null;
                if (!isLocal) {
                    if (spinnerRouters.isEmpty()) {
                        statusText.setText("Сначала создайте хотя бы один роутер (кнопка \"Управление роутерами\")");
                        return;
                    }
                    int pos = routerSpinner.getSelectedItemPosition();
                    if (pos < 0 || pos >= spinnerRouters.size()) {
                        statusText.setText("Выберите роутер из списка");
                        return;
                    }
                    routerId = spinnerRouters.get(pos).id;
                }

                List<CredentialsStore.TriggerRule> rules =
                        new ArrayList<CredentialsStore.TriggerRule>(store.getRules());
                String label = labelInput.getText().toString().trim();
                if (label.length() == 0) label = workingSsids.get(0);

                String ruleId = editingRuleId != null ? editingRuleId : UUID.randomUUID().toString();
                CredentialsStore.TriggerRule newRule = new CredentialsStore.TriggerRule(
                        ruleId, new ArrayList<String>(workingSsids), routerId,
                        commandInput.getText().toString().trim(), label,
                        isLocal ? CredentialsStore.TriggerRule.EXEC_LOCAL : CredentialsStore.TriggerRule.EXEC_SSH);

                boolean replaced = false;
                for (int i = 0; i < rules.size(); i++) {
                    if (rules.get(i).id.equals(ruleId)) {
                        rules.set(i, newRule);
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) rules.add(newRule);

                store.saveRules(rules);
                store.setRuleSoundUri(ruleId, workingRuleSoundUri);
                statusText.setText((replaced ? "Правило обновлено: " : "Правило добавлено: ") + label);
                Logger.log(RouterRulesActivity.this, (replaced ? "Изменено правило \"" : "Добавлено правило \"") + label
                        + "\" для SSID: " + workingSsids);
                resetForm();
                refreshRulesList();
            }
        });

        Button cancelEditBtn = new Button(this);
        cancelEditBtn.setText("Отменить редактирование");
        UiUtils.compact(this, cancelEditBtn);
        cancelEditBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetForm();
                statusText.setText("Редактирование отменено");
            }
        });

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiUtils.dp(this, 16), UiUtils.dp(this, 12), UiUtils.dp(this, 16), UiUtils.dp(this, 24));

        TextView title = new TextView(this);
        title.setText("Правила");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);
        UiUtils.addSpaced(this, layout, manageRoutersBtn, 8);

        layout.addView(UiUtils.header(this, "Правило"));

        TextView ssidGroupHeader = new TextView(this);
        ssidGroupHeader.setText("SSID в группе этого правила (переключение между ними не считается новым событием):");
        ssidGroupHeader.setTextSize(12);
        UiUtils.addSpaced(this, layout, ssidGroupHeader, 0);
        UiUtils.addSpaced(this, layout, workingSsidsContainer, 4);
        UiUtils.addSpaced(this, layout, ssidInput, 8);
        UiUtils.addSpaced(this, layout, addSsidBtn, 4);

        UiUtils.addSpaced(this, layout, executionModeGroup, 12);
        UiUtils.addSpaced(this, layout, routerSpinner, 4);
        UiUtils.addSpaced(this, layout, commandInput, 8);
        UiUtils.addSpaced(this, layout, labelInput, 4);

        // Выбор индивидуального звука для правила
        UiUtils.addSpaced(this, layout, tvRuleSound, 2);
        android.widget.LinearLayout ruleRow = new android.widget.LinearLayout(this);
        ruleRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        Button btnRuleSound = new Button(this);
        btnRuleSound.setText("Звук правила...");
        UiUtils.compact(this, btnRuleSound);
        btnRuleSound.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent si = new Intent(RouterRulesActivity.this, SoundPickerActivity.class);
                si.putExtra(SoundPickerActivity.EXTRA_TITLE, "Звук для правила");
                si.putExtra(SoundPickerActivity.EXTRA_CURRENT, workingRuleSoundUri);
                startActivityForResult(si, REQ_RULE_SOUND);
            }
        });
        Button btnTestRuleSound = new Button(this);
        btnTestRuleSound.setText("▶");
        UiUtils.compact(this, btnTestRuleSound);
        btnTestRuleSound.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (workingRuleSoundUri.length() == 0) {
                    android.widget.Toast.makeText(RouterRulesActivity.this, "Звук не выбран", android.widget.Toast.LENGTH_SHORT).show();
                } else {
                    FeedbackPlayer.testSound(RouterRulesActivity.this, workingRuleSoundUri);
                }
            }
        });
        android.widget.LinearLayout.LayoutParams rrGrow = new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rrGrow.rightMargin = 8;
        ruleRow.addView(btnRuleSound, rrGrow);
        ruleRow.addView(btnTestRuleSound);
        UiUtils.addSpaced(this, layout, ruleRow, 8);

        UiUtils.addSpaced(this, layout, addRuleBtn, 6);
        UiUtils.addSpaced(this, layout, cancelEditBtn, 6);
        UiUtils.addSpaced(this, layout, statusText, 6);

        layout.addView(UiUtils.header(this, "Сохранённые правила"));
        UiUtils.addSpaced(this, layout, rulesListContainer, 4);

        addCatchAllSection(layout);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        refreshRouterSpinner();
        refreshWorkingSsidsList();
        updateModeVisibility();
        refreshRulesList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshRouterSpinner();
        refreshRulesList();
    }

    private void updateModeVisibility() {
        routerSpinner.setVisibility(localRadio.isChecked() ? View.GONE : View.VISIBLE);
    }

    private void refreshRouterSpinner() {
        spinnerRouters = store.getRouters();
        List<String> names = new ArrayList<String>();
        if (spinnerRouters.isEmpty()) {
            names.add("(нет роутеров — создайте в \"Управление роутерами\")");
        } else {
            for (CredentialsStore.RouterProfile r : spinnerRouters) {
                names.add(r.alias + " (" + r.addresses.size() + " адрес(ов))");
            }
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        routerSpinner.setAdapter(adapter);
    }

    private void selectRouterInSpinner(String routerId) {
        for (int i = 0; i < spinnerRouters.size(); i++) {
            if (spinnerRouters.get(i).id.equals(routerId)) {
                routerSpinner.setSelection(i);
                return;
            }
        }
    }

    private void refreshWorkingSsidsList() {
        workingSsidsContainer.removeAllViews();
        if (workingSsids.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока пусто — добавьте SSID ниже");
            empty.setTextSize(12);
            workingSsidsContainer.addView(empty);
            return;
        }
        for (int i = 0; i < workingSsids.size(); i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            TextView text = new TextView(this);
            text.setText("• " + workingSsids.get(i));
            text.setTextSize(13);
            text.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text);

            Button removeBtn = new Button(this);
            removeBtn.setText("Убрать");
            UiUtils.compact(this, removeBtn);
            removeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    workingSsids.remove(index);
                    refreshWorkingSsidsList();
                }
            });
            row.addView(removeBtn);

            workingSsidsContainer.addView(row);
        }
    }

    private void resetForm() {
        editingRuleId = null;
        workingSsids.clear();
        workingRuleSoundUri = "";
        tvRuleSound.setText("Индивидуальный звук: не выбран");
        ssidInput.getText().clear();
        commandInput.getText().clear();
        labelInput.getText().clear();
        addRuleBtn.setText("Добавить правило");
        sshRadio.setChecked(true);
        updateModeVisibility();
        refreshWorkingSsidsList();
    }

    private void startEditing(CredentialsStore.TriggerRule rule) {
        editingRuleId = rule.id;
        workingRuleSoundUri = store.getRuleSoundUri(rule.id);
        if (workingRuleSoundUri == null) workingRuleSoundUri = "";
        tvRuleSound.setText(workingRuleSoundUri.length() == 0 ? "Индивидуальный звук: не выбран"
                : "Звук: " + friendlySoundUri(workingRuleSoundUri));
        workingSsids.clear();
        workingSsids.addAll(rule.ssids);
        commandInput.setText(rule.command);
        labelInput.setText(rule.label);
        boolean isLocal = CredentialsStore.TriggerRule.EXEC_LOCAL.equals(rule.executionMode);
        localRadio.setChecked(isLocal);
        sshRadio.setChecked(!isLocal);
        if (!isLocal) selectRouterInSpinner(rule.routerId);
        updateModeVisibility();
        addRuleBtn.setText("Сохранить изменения");
        refreshWorkingSsidsList();
        statusText.setText("Редактирование правила \"" + rule.label + "\" — измените поля выше и нажмите \"Сохранить изменения\"");
    }

    private String targetDescriptionFor(CredentialsStore.TriggerRule rule) {
        if (CredentialsStore.TriggerRule.EXEC_LOCAL.equals(rule.executionMode)) {
            return "локально (root на этом телефоне)";
        }
        CredentialsStore.RouterProfile r = store.findRouter(rule.routerId);
        return "роутер: " + (r == null ? "(роутер удалён)" : r.alias);
    }

    private void refreshRulesList() {
        rulesListContainer.removeAllViews();
        List<CredentialsStore.TriggerRule> rules = store.getRules();
        if (rules.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока нет ни одного правила");
            empty.setTextSize(13);
            rulesListContainer.addView(empty);
            return;
        }
        for (final CredentialsStore.TriggerRule rule : rules) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(UiUtils.dp(this, 10), UiUtils.dp(this, 8), UiUtils.dp(this, 10), UiUtils.dp(this, 8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFEDEDF2);
            bg.setCornerRadius(UiUtils.dp(this, 8));
            card.setBackground(bg);

            StringBuilder ssidSummary = new StringBuilder();
            for (int i = 0; i < rule.ssids.size(); i++) {
                if (i > 0) ssidSummary.append(", ");
                ssidSummary.append(rule.ssids.get(i));
            }

            TextView text = new TextView(this);
            text.setText(rule.label + "  [" + ssidSummary + "]\n" + targetDescriptionFor(rule)
                    + "\n" + rule.command);
            text.setTextSize(13);
            card.addView(text);

            LinearLayout buttonRow = new LinearLayout(this);
            buttonRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams buttonRowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            buttonRowParams.topMargin = UiUtils.dp(this, 6);
            buttonRow.setLayoutParams(buttonRowParams);

            Button testBtn = new Button(this);
            testBtn.setText("Тест");
            UiUtils.compact(this, testBtn);
            testBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    runTest(rule);
                }
            });
            buttonRow.addView(testBtn);

            Button editBtn = new Button(this);
            editBtn.setText("Изменить");
            UiUtils.compact(this, editBtn);
            LinearLayout.LayoutParams marginLp1 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            marginLp1.leftMargin = UiUtils.dp(this, 6);
            editBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startEditing(rule);
                }
            });
            buttonRow.addView(editBtn, marginLp1);

            Button duplicateBtn = new Button(this);
            duplicateBtn.setText("Копия");
            UiUtils.compact(this, duplicateBtn);
            LinearLayout.LayoutParams marginLp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            marginLp2.leftMargin = UiUtils.dp(this, 6);
            duplicateBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editingRuleId = null;
                    workingSsids.clear();
                    workingSsids.addAll(rule.ssids);
                    commandInput.setText(rule.command);
                    labelInput.setText(rule.label + " (копия)");
                    boolean isLocal = CredentialsStore.TriggerRule.EXEC_LOCAL.equals(rule.executionMode);
                    localRadio.setChecked(isLocal);
                    sshRadio.setChecked(!isLocal);
                    if (!isLocal) selectRouterInSpinner(rule.routerId);
                    updateModeVisibility();
                    addRuleBtn.setText("Добавить правило");
                    refreshWorkingSsidsList();
                    statusText.setText("Поля заполнены копией правила \"" + rule.label + "\" — поправьте и нажмите \"Добавить правило\"");
                }
            });
            buttonRow.addView(duplicateBtn, marginLp2);

            Button deleteBtn = new Button(this);
            deleteBtn.setText("Удалить");
            UiUtils.compact(this, deleteBtn);
            LinearLayout.LayoutParams marginLp3 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            marginLp3.leftMargin = UiUtils.dp(this, 6);
            deleteBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<CredentialsStore.TriggerRule> current =
                            new ArrayList<CredentialsStore.TriggerRule>(store.getRules());
                    for (int i = 0; i < current.size(); i++) {
                        if (current.get(i).id.equals(rule.id)) {
                            current.remove(i);
                            break;
                        }
                    }
                    store.saveRules(current);
                    if (rule.id.equals(editingRuleId)) resetForm();
                    refreshRulesList();
                }
            });
            buttonRow.addView(deleteBtn, marginLp3);

            card.addView(buttonRow);

            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardParams.topMargin = UiUtils.dp(this, 8);
            rulesListContainer.addView(card, cardParams);
        }
    }

    private void runTest(final CredentialsStore.TriggerRule rule) {
        try {
            final boolean isLocal = CredentialsStore.TriggerRule.EXEC_LOCAL.equals(rule.executionMode);
            final CredentialsStore.RouterProfile router = isLocal ? null : store.findRouter(rule.routerId);
            if (!isLocal && router == null) {
                Logger.log(this, "РУЧНОЙ ТЕСТ невозможен: у правила не выбран роутер");
                return;
            }
            String testSsid = rule.ssids.isEmpty() ? "" : rule.ssids.get(0);
            final String fullCommand = rule.command + " " + SshExecutor.shellQuote(testSsid);
            Logger.log(this, "РУЧНОЙ ТЕСТ правила \"" + rule.label + "\" -> "
                    + (isLocal ? "локально (root)" : "роутер \"" + router.alias + "\""));
            testExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    SshExecutor.Result result;
                    try {
                        result = isLocal
                                ? LocalExecutor.runCommand(fullCommand)
                                : SshExecutor.runCommandWithFailover(router, fullCommand);
                    } catch (Throwable t) {
                        result = null;
                        Logger.log(RouterRulesActivity.this,
                                "РУЧНОЙ ТЕСТ: неожиданная ошибка " + t.getClass().getSimpleName() + ": " + t.getMessage());
                    }
                    if (result != null) {
                        Logger.log(RouterRulesActivity.this, result.success
                                ? "РУЧНОЙ ТЕСТ успешно, вывод: " + result.output
                                : "РУЧНОЙ ТЕСТ ОШИБКА: " + result.error);
                    }
                }
            });
        } catch (Throwable t) {
            Logger.log(this, "РУЧНОЙ ТЕСТ: ошибка ДО запуска: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private void addCatchAllSection(LinearLayout layout) {
        layout.addView(UiUtils.header(this, "Все другие (лог вообще всех подключений)"));

        final CredentialsStore.CatchAllConfig cfg = store.getCatchAllConfig();

        final android.widget.CheckBox enabledCheck = new android.widget.CheckBox(this);
        enabledCheck.setText("Логировать все подключения, для которых нет своего правила");
        enabledCheck.setChecked(cfg.enabled);
        UiUtils.addSpaced(this, layout, enabledCheck, 4);

        TextView pathLabel = new TextView(this);
        pathLabel.setText("Локальный лог: " + Logger.getAllConnectionsLogPath(this));
        pathLabel.setTextSize(11);
        UiUtils.addSpaced(this, layout, pathLabel, 4);

        final Spinner sftpRouterSpinner = new Spinner(this);
        final List<CredentialsStore.RouterProfile> allRouters = store.getRouters();
        List<String> routerNames = new ArrayList<String>();
        routerNames.add("(не отправлять по SFTP, только локальный лог)");
        for (CredentialsStore.RouterProfile r : allRouters) routerNames.add(r.alias);
        ArrayAdapter<String> sftpAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, routerNames);
        sftpAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sftpRouterSpinner.setAdapter(sftpAdapter);
        for (int i = 0; i < allRouters.size(); i++) {
            if (allRouters.get(i).id.equals(cfg.routerId)) sftpRouterSpinner.setSelection(i + 1);
        }
        UiUtils.addSpaced(this, layout, sftpRouterSpinner, 8);

        final EditText remotePathInput = new EditText(this);
        remotePathInput.setHint("Путь на роутере, напр. /root/all_connections.txt");
        remotePathInput.setText(cfg.remotePath);
        UiUtils.addSpaced(this, layout, remotePathInput, 4);

        Button saveCatchAllBtn = new Button(this);
        saveCatchAllBtn.setText("Сохранить \"Все другие\"");
        UiUtils.compact(this, saveCatchAllBtn);
        saveCatchAllBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = sftpRouterSpinner.getSelectedItemPosition();
                String routerId = (pos <= 0 || pos > allRouters.size()) ? null : allRouters.get(pos - 1).id;
                store.saveCatchAllConfig(enabledCheck.isChecked(), routerId, remotePathInput.getText().toString().trim());
                statusText.setText("Настройки \"Все другие\" сохранены");
                Logger.log(RouterRulesActivity.this, "Сохранены настройки \"Все другие\": включено=" + enabledCheck.isChecked());
            }
        });
        UiUtils.addSpaced(this, layout, saveCatchAllBtn, 6);
    }
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RULE_SOUND && resultCode == RESULT_OK && data != null) {
            workingRuleSoundUri = data.getStringExtra(Intent.EXTRA_TEXT);
            if (workingRuleSoundUri == null) workingRuleSoundUri = "";
            tvRuleSound.setText(workingRuleSoundUri.length() == 0 ? "Индивидуальный звук: не выбран"
                    : "Звук: " + friendlySoundUri(workingRuleSoundUri));
        }
    }


    private String friendlySoundUri(String uri) {
        if (uri == null || uri.length() == 0) return "не выбран";
        String n = BuiltinSounds.nameForUri(uri);
        if (n != null) return "Встроенный: " + n;
        int s = uri.lastIndexOf('/');
        return (s >= 0 && s < uri.length()-1) ? uri.substring(s+1) : uri;
    }


}
