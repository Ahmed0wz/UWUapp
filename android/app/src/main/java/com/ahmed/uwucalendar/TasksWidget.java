package com.ahmed.uwucalendar;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

public class TasksWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) update(context, mgr, id, mgr.getAppWidgetOptions(id));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle options) {
        update(context, mgr, id, options);
    }

    public static void update(Context context, AppWidgetManager mgr, int widgetId, Bundle options) {
        try {
            int minH = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 73) : 73;

            JSONObject data = WidgetData.load(context);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_tasks_layout);

            // Tap header → open app
            Intent tapIntent = new Intent(context, MainActivity.class);
            tapIntent.putExtra("open_view", "tasks");
            tapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(context, 20, tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_tasks_root, pi);

            // Progress
            boolean ar = WidgetData.isAr(context);
            int total = data.optInt("tasksTotal", 0);
            int done  = data.optInt("tasksDone",  0);
            int pct   = total > 0 ? done * 100 / total : 0;
            views.setTextViewText(R.id.task_count, done + " / " + total);
            views.setTextViewText(R.id.task_percentage, pct + "%");
            views.setProgressBar(R.id.task_progress_bar, 100, pct, false);
            views.setTextViewText(R.id.task_header_label, ar ? "المهام" : "Tasks");

            JSONArray taskList = data.optJSONArray("taskList");
            boolean hasTasks = taskList != null && taskList.length() > 0;
            boolean showList  = minH >= 160;

            // Always set remote adapter (required before setViewVisibility)
            Intent serviceIntent = new Intent(context, TasksWidgetService.class);
            serviceIntent.putExtra("widgetId", widgetId);
            views.setRemoteAdapter(R.id.tasks_list, serviceIntent);

            // Toggle intent template
            Intent toggleIntent = new Intent(context, TaskToggleReceiver.class);
            toggleIntent.setAction("com.ahmed.uwucalendar.TASK_TOGGLE");
            PendingIntent togglePi = PendingIntent.getBroadcast(context, widgetId,
                    toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            views.setPendingIntentTemplate(R.id.tasks_list, togglePi);

            // Set visibility after adapter
            if (!hasTasks) {
                views.setViewVisibility(R.id.tasks_list, View.GONE);
                views.setViewVisibility(R.id.no_tasks, View.VISIBLE);
                views.setTextViewText(R.id.no_tasks, ar ? "لا مهام اليوم" : "No tasks today");
            } else if (!showList) {
                views.setViewVisibility(R.id.tasks_list, View.GONE);
                views.setViewVisibility(R.id.no_tasks, View.GONE);
            } else {
                views.setViewVisibility(R.id.tasks_list, View.VISIBLE);
                views.setViewVisibility(R.id.no_tasks, View.GONE);
            }

            mgr.updateAppWidget(widgetId, views);
            // Force data refresh
            mgr.notifyAppWidgetViewDataChanged(widgetId, R.id.tasks_list);

        } catch (Exception e) { /* ignore */ }
    }
}
