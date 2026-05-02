package com.ahmed.uwucalendar;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(WidgetPlugin.class);
        registerPlugin(AlarmPlugin.class);
        super.onCreate(savedInstanceState);

        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.setStatusBarColor(Color.parseColor("#0d0d0d"));

        // Register back press handler via OnBackPressedDispatcher (works on all Android versions
        // including 13+ where the deprecated onBackPressed() is bypassed)
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                getBridge().getWebView().evaluateJavascript(
                    "(function(){try{return String(handleAndroidBack());}catch(e){return 'false';}})()",
                    result -> {
                        if (!"true".equals(result) && !"\"true\"".equals(result)) {
                            moveTaskToBack(true);
                        }
                    }
                );
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences prefs = getSharedPreferences(AlarmActivity.PREFS_ALARM, MODE_PRIVATE);
        if (prefs.getBoolean(AlarmActivity.PREF_ACTIVE, false)) {
            Intent intent = new Intent(this, AlarmActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,    prefs.getString(AlarmActivity.PREF_TITLE,    ""));
            intent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,     prefs.getString(AlarmActivity.PREF_TIME,     ""));
            intent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,       prefs.getLong  (AlarmActivity.PREF_EVENT_ID, 0));
            intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, prefs.getString("equation_types",            "[]"));
            intent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       prefs.getInt   ("eq_count",                  2));
            intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     prefs.getInt   (AlarmActivity.PREF_SNOOZE,   5));
            intent.putExtra(AlarmReceiver.EXTRA_RINGTONE,       prefs.getString(AlarmActivity.PREF_RINGTONE, ""));
            startActivity(intent);
            return;
        }
        handleOpenViewIntent(getIntent());

        // Fallback: reschedule any pending alarms from device-protected storage.
        // This covers the case where BootReceiver was killed by Samsung battery optimization.
        // It's safe to call every time — setAlarmClock with the same reqCode just updates in place.
        try {
            int count = AlarmRescheduleService.rescheduleFromStorage(this);
            if (count > 0) android.util.Log.d("UWU_Main", "Fallback rescheduled " + count + " alarms");
        } catch (Exception e) {
            android.util.Log.e("UWU_Main", "Fallback reschedule failed", e);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenViewIntent(intent);
    }

    private void handleOpenViewIntent(Intent intent) {
        if (intent == null) return;
        String openView = intent.getStringExtra("open_view");
        if (openView == null || openView.isEmpty()) return;
        intent.removeExtra("open_view");
        final String view = openView;
        getBridge().getWebView().postDelayed(() -> {
            String js;
            switch (view) {
                case "day":     js = "closeAllOverlays();switchView('day');";      break;
                case "tasks":   js = "closeAllOverlays();openViewAllTasks();";     break;
                case "journal": js = "closeAllOverlays();showJournalEditor();";    break;
                case "score":   js = "closeAllOverlays();openScoreView();";        break;
                default: return;
            }
            getBridge().getWebView().evaluateJavascript(js, null);
        }, 800);
    }
}
