package com.ahmed.uwucalendar;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;

import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "WidgetPlugin")
public class WidgetPlugin extends Plugin {

    @PluginMethod
    public void updateData(PluginCall call) {
        String data = call.getString("data", "{}");
        Context ctx = getContext();

        ctx.getSharedPreferences("UWUWidget", Context.MODE_PRIVATE)
                .edit().putString("widget_data", data).apply();

        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);

        // Update EventsWidget instances
        int[] eventIds = mgr.getAppWidgetIds(new ComponentName(ctx, EventsWidget.class));
        for (int id : eventIds) {
            EventsWidget.update(ctx, mgr, id);
        }

        // Update TasksWidget instances
        int[] taskIds = mgr.getAppWidgetIds(new ComponentName(ctx, TasksWidget.class));
        for (int id : taskIds) {
            TasksWidget.update(ctx, mgr, id, mgr.getAppWidgetOptions(id));
        }
        if (taskIds.length > 0) mgr.notifyAppWidgetViewDataChanged(taskIds, R.id.tasks_list);

        // Update JournalWidget instances
        int[] journalIds = mgr.getAppWidgetIds(new ComponentName(ctx, JournalWidget.class));
        for (int id : journalIds) {
            JournalWidget.update(ctx, mgr, id);
        }

        // Update ScoreWidget instances
        int[] scoreIds = mgr.getAppWidgetIds(new ComponentName(ctx, ScoreWidget.class));
        for (int id : scoreIds) {
            ScoreWidget.update(ctx, mgr, id, mgr.getAppWidgetOptions(id));
        }

        call.resolve();
    }
}
