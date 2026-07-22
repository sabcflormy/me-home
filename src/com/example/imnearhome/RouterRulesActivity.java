package com.example.imnearhome;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Правила SSID -> роутер + команда. Настройка самих роутеров (алиасы, адреса,
 * пароль) вынесена в RoutersActivity — здесь только выбор из уже созданных
 * роутеров через выпадающий список.
 */
public class RouterRulesActivity extends Activity {

    private CredentialsStore store;
    private LinearLayout rulesListContainer;
    private TextView statusText;
    private final ExecutorService testExecutor = Executors.newSingleThreadExecutor();

    private EditText ssidInput, commandInput, labelInput;
    private Spinner routerSpinner;
    private Button addRuleBtn;
    private List<CredentialsStore.RouterProfile> spinnerRouters = new ArrayList<CredentialsStore.RouterProfile>();

    private int editingIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new CredentialsStore(this);

        ssidInput = new EditText(this);
        ssidInput.setHint("SSID домашней сети");

        routerSpinner = new Spinner(this);

        commandInput = new EditText(this);
        commandInput.setHint("Команда на роутере, напр. sh /root/scripts/arrive-home.sh");

        labelInput = new EditText(this);
        labelInput.setHint("Название правила (для уведомления)");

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
                String ssid = ssidInput.getText().toString().trim();
                if (ssid.length() == 0) {
                    statusText.setText("Укажите SSID — без него правило никогда не сработает");
                    return;
                }
                if (spinnerRouters.isEmpty()) {
                    statusText.setText("Сначала создайте хотя бы один роутер (кнопка \"Управление роутерами\")");
                    return;
                }
                int pos = routerSpinner.getSelectedItemPosition();
                if (pos < 0 || pos >= spinnerRouters.size()) {
                    statusText.setText("Выберите роутер из списка");
                    return;
                }
                String routerId = spinnerRouters.get(pos).id;

                List<CredentialsStore.TriggerRule> rules =
                        new ArrayList<CredentialsStore.TriggerRule>(store.getRules());
                String label = labelInput.getText().toString().trim();
                if (label.length() == 0) label = ssid;
                CredentialsStore.TriggerRule newRule = new CredentialsStore.TriggerRule(
                        ssid, routerId, commandInput.getText().toString().trim(), label);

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
        title.setText("Правила");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);
        UiUtils.addSpaced(this, layout, manageRoutersBtn, 8);

        layout.addView(UiUtils.header(this, "Правило: SSID -> роутер -> команда"));
        UiUtils.addSpaced(this, layout, ssidInput, 0);
        UiUtils.addSpaced(this, layout, routerSpinner, 8);
        UiUtils.addSpaced(this, layout, commandInput, 8);
        UiUtils.addSpaced(this, layout, labelInput, 4);
        UiUtils.addSpaced(this, layout, addRuleBtn, 6);
        UiUtils.addSpaced(this, layout, cancelEditBtn, 6);
        UiUtils.addSpaced(this, layout, statusText, 6);

        layout.addView(UiUtils.header(this, "Сохранённые правила"));
        UiUtils.addSpaced(this, layout, rulesListContainer, 4);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        refreshRouterSpinner();
        refreshRulesList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Список роутеров мог измениться на экране RoutersActivity.
        refreshRouterSpinner();
        refreshRulesList();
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

    private void stopEditing() {
        editingIndex = -1;
        addRuleBtn.setText("Добавить правило");
    }

    private void startEditing(int index, CredentialsStore.TriggerRule rule) {
        editingIndex = index;
        ssidInput.setText(rule.ssid);
        commandInput.setText(rule.command);
        labelInput.setText(rule.label);
        selectRouterInSpinner(rule.routerId);
        addRuleBtn.setText("Сохранить изменения");
        statusText.setText("Редактирование правила \"" + rule.label + "\" — измените поля выше и нажмите \"Сохранить изменения\"");
    }

    private String routerAliasFor(String routerId) {
        CredentialsStore.RouterProfile r = store.findRouter(routerId);
        return r == null ? "(роутер удалён)" : r.alias;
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
            text.setText(rule.label + "  [" + rule.ssid + "]\nроутер: " + routerAliasFor(rule.routerId)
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
                    selectRouterInSpinner(rule.routerId);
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
            final CredentialsStore.RouterProfile router = store.findRouter(rule.routerId);
            if (router == null) {
                Logger.log(this, "РУЧНОЙ ТЕСТ невозможен: у правила не выбран роутер");
                return;
            }
            final String fullCommand = rule.command + " " + SshExecutor.shellQuote(rule.ssid);
            Logger.log(this, "РУЧНОЙ ТЕСТ правила \"" + rule.label + "\" -> роутер \"" + router.alias + "\"");
            testExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    SshExecutor.Result result;
                    try {
                        result = SshExecutor.runCommandWithFailover(router, fullCommand);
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
