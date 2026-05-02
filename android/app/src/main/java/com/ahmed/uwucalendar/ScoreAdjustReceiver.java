package com.ahmed.uwucalendar;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

public class ScoreAdjustReceiver extends BroadcastReceiver {

    public static final String ACTION_ADD      = "com.ahmed.uwucalendar.SCORE_ADD";
    public static final String ACTION_SUBTRACT = "com.ahmed.uwucalendar.SCORE_SUBTRACT";
    public static final String EXTRA_AMOUNT    = "amount";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;

        int amount = intent.getIntExtra(EXTRA_AMOUNT, 5);
        if (ACTION_SUBTRACT.equals(action)) amount = -amount;

        try {
            SharedPreferences prefs = context.getSharedPreferences("UWUWidget", Context.MODE_PRIVATE);

            // Store pending adjustment — JS will apply it to actual score on next resume
            int pending = prefs.getInt("score_pending_adjustment", 0) + amount;
            prefs.edit().putInt("score_pending_adjustment", pending).apply();

            // Update only scoreDay display in widget data (visual feedback only)
            String raw = prefs.getString("widget_data", "{}");
            JSONObject data = new JSONObject(raw);
            int scoreDay = Math.max(0, data.optInt("scoreDay", 0) + amount);
            data.put("scoreDay", scoreDay);
            prefs.edit().putString("widget_data", data.toString()).apply();

            // Refresh score widgets
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, ScoreWidget.class));
            for (int id : ids) {
                ScoreWidget.update(context, mgr, id, mgr.getAppWidgetOptions(id));
            }

        } catch (Exception ignored) {}
    }
}
