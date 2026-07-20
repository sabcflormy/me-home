package com.example.imnearhome;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RouterRulesActivity extends Activity {

    private CredentialsStore store;
    private LinearLayout rulesListContainer;
    private TextView statusText;
    private final ExecutorService testExecutor = Executors.newSingleThreadExecutor();

    private EditText hostInput, portInput, userInput, passInput;
    private EditText ssidInput, commandInput, labelInput;
    private Button addRuleBtn;
    private boolean passwordVisible = false;

    private int editingIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new CredentialsStore(this);

        CredentialsStore.RouterConfig router = store.getRouterConfig();

        hostInput = new EditText(this);
        hostInput.setHint("IP роутера, напр. 192.168.1.2");
        if (router != null) hostInput.setText(router.host);

        portInput = new EditText(this);
        portInput.setHint("Порт SSH (обычно 22)");
        portInput.setText(String.valueOf(router != null ? router.port : 22));

        userInput = new EditText(this);
        userInput.setHint("Имя пользователя");
        if (router != null) userInput.setText(router.username);

        passInput = new EditText(this);
        passInput.setHint("Пароль");
        passInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        if (router != null) passInput.setText(router.password);

        ssidInput = new EditText(this);
        ssidInput.setHint("SSID домашней сети");

        commandInput = new EditText(this);
        commandInput.setHint("Команда на роутере, напр. sh /root/scripts/arrive-home.sh");

        labelInput = new EditText(this);
        labelInput.setHint("Название правила (для уведомления)");

        statusText = new TextView(this);
        statusText.setTextSize(13);

        rulesListContainer = new LinearLayout(this);
        rulesListContainer.setOrientation(LinearLayout.VERTICAL);

        final Button togglePassBtn = new Button(this);
        togglePassBtn.setText("Показать пароль");
        UiUtils.compact(this, togglePassBtn);
        togglePassBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                passwordVisible = !passwordVisible;
                if (passwordVisible) {
                    passInput.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                    togglePassBtn.setText("Скрыть пароль");
                } else {
                    passInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
                    togglePassBtn.setText("Показать пароль");
                }
                passInput.setSelection(passInput.getText().length());
            }
        });

        Button saveRouterBtn = new Button(this);
        saveRouterBtn.setText("Сохранить роутер");
        UiUtils.compact(this, saveRouterBtn);
        saveRouterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int port = 22;
                try {
                    port = Integer.parseInt(portInput.getText().toString().trim());
                } catch (Exception ignored) {
                }
                store.saveRouterConfig(
                        hostInput.getText().toString().trim(),
                        port,
                        userInput.getText().toString().trim(),
                        passInput.getText().toString());
                statusText.setText("Сохранено: " + hostInput.getText().toString().trim()
                        + ":" + port + " (" + userInput.getText().toString().trim() + ")");
                Logger.log(RouterRulesActivity.this, "Сохранена конфигурация роутера: "
                        + hostInput.getText().toString().trim() + ":" + port);
            }
        });

        addRuleBtn = new Button(this);
        addRuleBtn.setText("Добавить правило");
        UiUtils.compact(this, addRuleBtn);
        addRuleBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String ssid = ssidInput.getText().toString().trim();
                if (ssid.length() == 0) {
                    statusText.setText("Укажите SSID — без него правило никогда не сработает");
                    return;
                }
                List<CredentialsStore.TriggerRule> rules =
                        new ArrayList<CredentialsStore.TriggerRule>(store.getRules());
                String label = labelInput.getText().toString().trim();
                if (label.length() == 0) label = ssid;
                CredentialsStore.TriggerRule newRule = new CredentialsStore.TriggerRule(
                        ssid, commandInput.getText().toString().trim(), label);

                if (editingIndex >= 0 && editingIndex < rules.size()) {
                    rules.set(editingIndex, newRule);
                    statusText.setText("Правило обновлено: " + label);
                    Logger.log(RouterRulesActivity.this, "Изменено правило \"" + label + "\"");
                } else {
                    rules.add(newRule);
                    statusText.setText("Правило добавлено: " + label);
                    Logger.log(RouterRulesActivity.this, "Добавлено правило \"" + label + "\" для SSID \"" + ssid + "\"");
                }
                store.saveRules(rules);
                stopEditing();
                ssidInput.getText().clear();
                commandInput.getText().clear();
                labelInput.getText().clear();
                refreshRulesList();
            }
        });

        Button cancelEditBtn = new Button(this);
        cancelEditBtn.setText("Отменить редактирование");
        UiUtils.compact(this, cancelEditBtn);
        cancelEditBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopEditing();
                ssidInput.getText().clear();
                commandInput.getText().clear();
                labelInput.getText().clear();
                statusText.setText("Редактирование отменено");
            }
        });

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiUtils.dp(this, 16), UiUtils.dp(this, 12), UiUtils.dp(this, 16), UiUtils.dp(this, 24));

        TextView title = new TextView(this);
        title.setText("Роутер и правила");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        layout.addView(UiUtils.header(this, "Роутер (OpenWrt)"));
        UiUtils.addSpaced(this, layout, hostInput, 0);
        UiUtils.addSpaced(this, layout, portInput, 4);
        UiUtils.addSpaced(this, layout, userInput, 4);
        UiUtils.addSpaced(this, layout, passInput, 4);
        UiUtils.addSpaced(this, layout, togglePassBtn, 6);
        UiUtils.addSpaced(this, layout, saveRouterBtn, 6);

        layout.addView(UiUtils.header(this, "Правило: SSID -> команда"));
        UiUtils.addSpaced(this, layout, ssidInput, 0);
        UiUtils.addSpaced(this, layout, commandInput, 4);
        UiUtils.addSpaced(this, layout, labelInput, 4);
        UiUtils.addSpaced(this, layout, addRuleBtn, 6);
        UiUtils.addSpaced(this, layout, cancelEditBtn, 6);
        UiUtils.addSpaced(this, layout, statusText, 6);

        layout.addView(UiUtils.header(this, "Сохранённые правила"));
        UiUtils.addSpaced(this, layout, rulesListContainer, 4);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        refreshRulesList();
    }

    private void stopEditing() {
        editingIndex = -1;
        addRuleBtn.setText("Добавить правило");
    }

    private void startEditing(int index, CredentialsStore.TriggerRule rule) {
        editingIndex = index;
        ssidInput.setText(rule.ssid);
        commandInput.setText(rule.command);
        labelInput.setText(rule.label);
        addRuleBtn.setText("Сохранить изменения");
        statusText.setText("Редактирование правила \"" + rule.label + "\" — измените поля выше и нажмите \"Сохранить изменения\"");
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
        for (int i = 0; i < rules.size(); i++) {
            final int index = i;
            final CredentialsStore.TriggerRule rule = rules.get(i);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(UiUtils.dp(this, 10), UiUtils.dp(this, 8), UiUtils.dp(this, 10), UiUtils.dp(this, 8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFEDEDF2);
            bg.setCornerRadius(UiUtils.dp(this, 8));
            card.setBackground(bg);

            TextView text = new TextView(this);
            text.setText(rule.label + "  [" + rule.ssid + "]\n" + rule.command);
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
                    startEditing(index, rule);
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
                    stopEditing();
                    ssidInput.setText(rule.ssid);
                    commandInput.setText(rule.command);
                    labelInput.setText(rule.label + " (копия)");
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
                    current.remove(index);
                    store.saveRules(current);
                    if (editingIndex == index) stopEditing();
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
            final CredentialsStore.RouterConfig router = store.getRouterConfig();
            if (router == null) {
                Logger.log(this, "РУЧНОЙ ТЕСТ невозможен: роутер не настроен");
                return;
            }
            final String fullCommand = rule.command + " " + SshExecutor.shellQuote(rule.ssid);
            Logger.log(this, "РУЧНОЙ ТЕСТ правила \"" + rule.label + "\" -> " + router.host + ":" + router.port);
            testExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    SshExecutor.Result result;
                    try {
                        result = SshExecutor.runCommand(
                                router.host, router.port, router.username, router.password, fullCommand);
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
            Logger.log(this, "РУЧНОЙ ТЕСТ: ошибка ДО запуска SSH: " + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }
}
