package com.example.imnearhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Главный экран — теперь просто хаб-меню с общим статусом и переходами на
 * остальные разделы, вместо одной длинной простыни со всем подряд.
 */
public class MainMenuActivity extends Activity {

    private TextView statusSummary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtils.startHomeAutomationService(this);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiUtils.dp(this, 16), UiUtils.dp(this, 16), UiUtils.dp(this, 16), UiUtils.dp(this, 24));

        TextView title = new TextView(this);
        title.setText("Me home  v2.1");
        title.setTextSize(22);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        statusSummary = new TextView(this);
        statusSummary.setTextSize(14);
        UiUtils.addSpaced(this, layout, statusSummary, 8);

        Button permBtn = new Button(this);
        permBtn.setText("Разрешения и автозапуск");
        UiUtils.compact(this, permBtn);
        permBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, PermissionsActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, permBtn, 20);

        Button routersBtn = new Button(this);
        routersBtn.setText("Роутеры");
        UiUtils.compact(this, routersBtn);
        routersBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, RoutersActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, routersBtn, 8);

        Button routerBtn = new Button(this);
        routerBtn.setText("Правила");
        UiUtils.compact(this, routerBtn);
        routerBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, RouterRulesActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, routerBtn, 8);

        Button logBtn = new Button(this);
        logBtn.setText("Журнал событий");
        UiUtils.compact(this, logBtn);
        logBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, LogActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, logBtn, 8);

        Button feedbackBtn = new Button(this);
        feedbackBtn.setText("Звук и вибрация");
        UiUtils.compact(this, feedbackBtn);
        feedbackBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, FeedbackActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, feedbackBtn, 8);

        Button allConnBtn = new Button(this);
        allConnBtn.setText("Журнал всех подключений");
        UiUtils.compact(this, allConnBtn);
        allConnBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                startActivity(new Intent(MainMenuActivity.this, AllConnectionsLogActivity.class));
            }
        });
        UiUtils.addSpaced(this, layout, allConnBtn, 8);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        updateStatusSummary();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusSummary();
    }

    private void updateStatusSummary() {
        boolean serviceOk = UiUtils.isServiceRunning(this);
        int issues = PermissionsActivity.countIssues(this);

        StringBuilder sb = new StringBuilder();
        sb.append(serviceOk ? "Служба: работает\n" : "Служба: НЕ ЗАПУЩЕНА\n");
        if (issues == 0) {
            sb.append("Проверка готовности: всё в порядке");
        } else {
            sb.append("Проверка готовности: обратите внимание — пунктов: ").append(issues);
        }
        statusSummary.setText(sb.toString());
    }
}
