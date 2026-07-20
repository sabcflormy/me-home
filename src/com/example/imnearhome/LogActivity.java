package com.example.imnearhome;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class LogActivity extends Activity {

    private TextView logText;
    private TextView logPathText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(UiUtils.dp(this, 16), UiUtils.dp(this, 12), UiUtils.dp(this, 16), UiUtils.dp(this, 24));

        TextView title = new TextView(this);
        title.setText("Журнал событий");
        title.setTextSize(20);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        layout.addView(title);

        logPathText = new TextView(this);
        logPathText.setTextIsSelectable(true);
        logPathText.setTextSize(11);
        UiUtils.addSpaced(this, layout, logPathText, 8);

        Button refreshBtn = new Button(this);
        refreshBtn.setText("Обновить лог");
        UiUtils.compact(this, refreshBtn);
        refreshBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                refresh();
            }
        });
        UiUtils.addSpaced(this, layout, refreshBtn, 10);

        Button clearBtn = new Button(this);
        clearBtn.setText("Очистить лог");
        UiUtils.compact(this, clearBtn);
        clearBtn.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                Logger.clear(LogActivity.this);
                refresh();
            }
        });
        UiUtils.addSpaced(this, layout, clearBtn, 6);

        logText = new TextView(this);
        logText.setTextIsSelectable(true);
        logText.setTextSize(11);
        UiUtils.addSpaced(this, layout, logText, 10);

        ScrollView scrollView = new ScrollView(this);
        scrollView.addView(layout);
        setContentView(scrollView);

        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        logPathText.setText("Файлы лога:\n" + Logger.getLogPath(this));
        logText.setText(Logger.readLog(this));
    }
}
