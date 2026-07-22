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
import java.util.UUID;

/**
 * Список роутеров (с алиасами) — каждый роутер может иметь несколько адресов
 * (основной + резервные, например: локальный IP, ZeroTier, frpc/VDS). Правила
 * в RulesActivity ссылаются на роутер по id, а не хранят IP/пароль сами.
 */
public class RoutersActivity extends Activity {

    private CredentialsStore store;
    private LinearLayout routersListContainer;
    private LinearLayout addressesContainer;
    private TextView statusText;

    private EditText aliasInput, userInput, passInput;
    private EditText addrHostInput, addrPortInput, addrLabelInput;
    private Button saveRouterBtn;
    private boolean passwordVisible = false;

    private String editingRouterId = null;
    private final List<CredentialsStore.RouterAddress> workingAddresses =
            new ArrayList<CredentialsStore.RouterAddress>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new CredentialsStore(this);

        aliasInput = new EditText(this);
        aliasInput.setHint("Название роутера, напр. \"Дом\"");

        userInput = new EditText(this);
        userInput.setHint("Имя пользователя (общее для всех адресов роутера)");

        passInput = new EditText(this);
        passInput.setHint("Пароль");
        passInput.setTransformationMethod(PasswordTransformationMethod.getInstance());

        addrHostInput = new EditText(this);
        addrHostInput.setHint("IP или адрес, напр. 192.168.1.2 или zerotier-IP");

        addrPortInput = new EditText(this);
        addrPortInput.setHint("Порт (обычно 22)");

        addrLabelInput = new EditText(this);
        addrLabelInput.setHint("Название адреса, напр. \"Локально\" / \"ZeroTier\" / \"frpc/VDS\"");

        statusText = new TextView(this);
        statusText.setTextSize(13);

        addressesContainer = new LinearLayout(this);
        addressesContainer.setOrientation(LinearLayout.VERTICAL);

        routersListContainer = new LinearLayout(this);
        routersListContainer.setOrientation(LinearLayout.VERTICAL);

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

        Button addAddressBtn = new Button(this);
        addAddressBtn.setText("Добавить адрес в список ниже");
        UiUtils.compact(this, addAddressBtn);
        addAddressBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String host = addrHostInput.getText().toString().trim();
                if (host.length() == 0) {
                    statusText.setText("Укажите адрес (IP/хост)");
                    return;
                }
                int port = 22;
                try {
                    port = Integer.parseInt(addrPortInput.getText().toString().trim());
                } catch (Exception ignored) {
                }
                String label = addrLabelInput.getText().toString().trim();
                if (label.length() == 0) label = "Адрес " + (workingAddresses.size() + 1);
                workingAddresses.add(new CredentialsStore.RouterAddress(host, port, label));
                addrHostInput.getText().clear();
                addrPortInput.getText().clear();
                addrLabelInput.getText().clear();
                refreshAddressesList();
            }
        });

        saveRouterBtn = new Button(this);
        saveRouterBtn.setText("Сохранить роутер");
        UiUtils.compact(this, saveRouterBtn);
        saveRouterBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String alias = aliasInput.getText().toString().trim();
                if (alias.length() == 0) {
                    statusText.setText("Укажите название роутера");
                    return;
                }
                if (workingAddresses.isEmpty()) {
                    statusText.setText("Добавьте хотя бы один адрес (кнопка выше)");
                    return;
                }
                List<CredentialsStore.RouterProfile> routers =
                        new ArrayList<CredentialsStore.RouterProfile>(store.getRouters());

                String id = editingRouterId != null ? editingRouterId : UUID.randomUUID().toString();
                CredentialsStore.RouterProfile profile = new CredentialsStore.RouterProfile(
                        id, alias, userInput.getText().toString().trim(),
                        passInput.getText().toString(),
                        new ArrayList<CredentialsStore.RouterAddress>(workingAddresses));

                boolean replaced = false;
                for (int i = 0; i < routers.size(); i++) {
                    if (routers.get(i).id.equals(id)) {
                        routers.set(i, profile);
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) routers.add(profile);
                store.saveRouters(routers);

                statusText.setText((replaced ? "Роутер обновлён: " : "Роутер добавлен: ") + alias);
                Logger.log(RoutersActivity.this, (replaced ? "Обновлён роутер \"" : "Добавлен роутер \"") + alias + "\"");
                resetForm();
                refreshRoutersList();
            }
        });

        Button cancelBtn = new Button(this);
        cancelBtn.setText("Отменить редактирование");
        UiUtils.compact(this, cancelBtn);
        cancelBtn.setOnClickListener(new View.OnClickListener() {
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
        title.setText("Роутеры");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        layout.addView(UiUtils.header(this, "Новый / редактируемый роутер"));
        UiUtils.addSpaced(this, layout, aliasInput, 0);
        UiUtils.addSpaced(this, layout, userInput, 4);
        UiUtils.addSpaced(this, layout, passInput, 4);
        UiUtils.addSpaced(this, layout, togglePassBtn, 6);

        TextView addrHeader = new TextView(this);
        addrHeader.setText("\nАдреса (первый — основной, остальные — резервные)");
        addrHeader.setTextSize(14);
        addrHeader.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(addrHeader);
        UiUtils.addSpaced(this, layout, addressesContainer, 4);
        UiUtils.addSpaced(this, layout, addrHostInput, 8);
        UiUtils.addSpaced(this, layout, addrPortInput, 4);
        UiUtils.addSpaced(this, layout, addrLabelInput, 4);
        UiUtils.addSpaced(this, layout, addAddressBtn, 6);

        UiUtils.addSpaced(this, layout, saveRouterBtn, 12);
        UiUtils.addSpaced(this, layout, cancelBtn, 6);
        UiUtils.addSpaced(this, layout, statusText, 6);

        layout.addView(UiUtils.header(this, "Сохранённые роутеры"));
        UiUtils.addSpaced(this, layout, routersListContainer, 4);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        refreshAddressesList();
        refreshRoutersList();
    }

    private void resetForm() {
        editingRouterId = null;
        workingAddresses.clear();
        aliasInput.getText().clear();
        userInput.getText().clear();
        passInput.getText().clear();
        saveRouterBtn.setText("Сохранить роутер");
        refreshAddressesList();
    }

    private void startEditing(CredentialsStore.RouterProfile router) {
        editingRouterId = router.id;
        aliasInput.setText(router.alias);
        userInput.setText(router.username);
        passInput.setText(router.password);
        workingAddresses.clear();
        workingAddresses.addAll(router.addresses);
        saveRouterBtn.setText("Сохранить изменения");
        statusText.setText("Редактирование роутера \"" + router.alias + "\"");
        refreshAddressesList();
    }

    private void refreshAddressesList() {
        addressesContainer.removeAllViews();
        if (workingAddresses.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока нет ни одного адреса — добавьте ниже");
            empty.setTextSize(12);
            addressesContainer.addView(empty);
            return;
        }
        for (int i = 0; i < workingAddresses.size(); i++) {
            final int index = i;
            CredentialsStore.RouterAddress addr = workingAddresses.get(i);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            TextView text = new TextView(this);
            String prefix = (i == 0) ? "[основной] " : "[резерв " + i + "] ";
            text.setText(prefix + addr.label + ": " + addr.host + ":" + addr.port);
            text.setTextSize(12);
            text.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text);

            Button removeBtn = new Button(this);
            removeBtn.setText("Убрать");
            UiUtils.compact(this, removeBtn);
            removeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    workingAddresses.remove(index);
                    refreshAddressesList();
                }
            });
            row.addView(removeBtn);

            addressesContainer.addView(row);
        }
    }

    private void refreshRoutersList() {
        routersListContainer.removeAllViews();
        List<CredentialsStore.RouterProfile> routers = store.getRouters();
        if (routers.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Пока нет ни одного роутера");
            empty.setTextSize(13);
            routersListContainer.addView(empty);
            return;
        }
        for (final CredentialsStore.RouterProfile router : routers) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(UiUtils.dp(this, 10), UiUtils.dp(this, 8), UiUtils.dp(this, 10), UiUtils.dp(this, 8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFEDEDF2);
            bg.setCornerRadius(UiUtils.dp(this, 8));
            card.setBackground(bg);

            StringBuilder addrSummary = new StringBuilder();
            for (int i = 0; i < router.addresses.size(); i++) {
                if (i > 0) addrSummary.append(", ");
                addrSummary.append(router.addresses.get(i).label);
            }

            TextView text = new TextView(this);
            text.setText(router.alias + "  (" + router.username + ")\nАдреса: " + addrSummary);
            text.setTextSize(13);
            card.addView(text);

            LinearLayout buttonRow = new LinearLayout(this);
            buttonRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams buttonRowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            buttonRowLp.topMargin = UiUtils.dp(this, 6);
            buttonRow.setLayoutParams(buttonRowLp);

            Button editBtn = new Button(this);
            editBtn.setText("Изменить");
            UiUtils.compact(this, editBtn);
            editBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startEditing(router);
                }
            });
            buttonRow.addView(editBtn);

            Button duplicateBtn = new Button(this);
            duplicateBtn.setText("Клонировать");
            UiUtils.compact(this, duplicateBtn);
            LinearLayout.LayoutParams dupLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dupLp.leftMargin = UiUtils.dp(this, 6);
            duplicateBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editingRouterId = null;
                    aliasInput.setText(router.alias + " (копия)");
                    userInput.setText(router.username);
                    passInput.setText(router.password);
                    workingAddresses.clear();
                    workingAddresses.addAll(router.addresses);
                    saveRouterBtn.setText("Сохранить роутер");
                    statusText.setText("Поля заполнены копией роутера \"" + router.alias + "\" — поправьте и сохраните");
                    refreshAddressesList();
                }
            });
            buttonRow.addView(duplicateBtn, dupLp);

            Button deleteBtn = new Button(this);
            deleteBtn.setText("Удалить");
            UiUtils.compact(this, deleteBtn);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            delLp.leftMargin = UiUtils.dp(this, 6);
            deleteBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<CredentialsStore.RouterProfile> routers2 =
                            new ArrayList<CredentialsStore.RouterProfile>(store.getRouters());
                    for (int i = 0; i < routers2.size(); i++) {
                        if (routers2.get(i).id.equals(router.id)) {
                            routers2.remove(i);
                            break;
                        }
                    }
                    store.saveRouters(routers2);
                    if (router.id.equals(editingRouterId)) resetForm();
                    refreshRoutersList();
                }
            });
            buttonRow.addView(deleteBtn, delLp);

            card.addView(buttonRow);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.topMargin = UiUtils.dp(this, 8);
            routersListContainer.addView(card, cardLp);
        }
    }
}
