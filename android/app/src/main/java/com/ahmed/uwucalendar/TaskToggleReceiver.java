package com.ahmed.uwucalendar;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public class TaskToggleReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        int taskIndex = intent.getIntExtra(TasksWidgetService.EXTRA_TASK_INDEX, -1);
        if (taskIndex < 0) return;

        try {
            SharedPreferences prefs = context.getSharedPreferences("UWUWidget", Context.MODE_PRIVATE);
            String raw = prefs.getString("widget_data", "{}");
            JSONObject data = new JSONObject(raw);
            JSONArray taskList = data.optJSONArray("taskList");
            if (taskList == null) return;

            // Toggle the task at the given index
            for (int i = 0; i < taskList.length(); i++) {
                JSONObject task = taskList.getJSONObject(i);
                if (task.optInt("index", i) == taskIndex) {
                    boolean current = task.optBoolean("completed", false);
                    task.put("completed", !current);

                    // Update counters
                    int done  = data.optInt("tasksDone",  0);
                    done = !current ? done + 1 : Math.max(0, done - 1);
                    data.put("tasksDone", done);
                    break;
                }
            }

            prefs.edit().putString("widget_data", data.toString()).apply();

            // Refresh widgets
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context, TasksWidget.class));
            for (int id : ids) {
                TasksWidget.update(context, mgr, id, mgr.getAppWidgetOptions(id));
            }
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.tasks_list);

        } catch (Exception e) { /* ignore */ }
    }
}
