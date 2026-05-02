package com.ahmed.uwucalendar;

import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class TasksWidgetService extends RemoteViewsService {

    public static final String EXTRA_TASK_INDEX = "task_index";

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new TasksRemoteViewsFactory(getApplicationContext());
    }

    static class TasksRemoteViewsFactory implements RemoteViewsFactory {
        private final Context ctx;
        private final List<JSONObject> tasks = new ArrayList<>();

        TasksRemoteViewsFactory(Context ctx) { this.ctx = ctx; }

        @Override public void onCreate() { loadData(); }
        @Override public void onDataSetChanged() { loadData(); }
        @Override public void onDestroy() {}

        private void loadData() {
            tasks.clear();
            try {
                JSONObject data = WidgetData.load(ctx);
                JSONArray taskList = data.optJSONArray("taskList");
                if (taskList == null) return;

                // Sort: incomplete first, completed last
                List<JSONObject> incomplete = new ArrayList<>();
                List<JSONObject> complete   = new ArrayList<>();
                for (int i = 0; i < taskList.length(); i++) {
                    JSONObject t = taskList.getJSONObject(i);
                    if (t.optBoolean("completed", false)) complete.add(t);
                    else incomplete.add(t);
                }
                tasks.addAll(incomplete);
                tasks.addAll(complete);
            } catch (Exception ignored) {}
        }

        @Override public int getCount() { return tasks.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_task_item);
            try {
                JSONObject task   = tasks.get(position);
                String title      = task.optString("title", "");
                boolean completed = task.optBoolean("completed", false);
                int points        = task.optInt("points", 0);
                String period     = task.optString("period", "Day");
                int taskIndex     = task.optInt("index", position);

                rv.setTextViewText(R.id.task_item_check, completed ? "■" : "□");
                rv.setTextColor(R.id.task_item_check, completed ? 0xFF22C55E : 0xFF3B82F6);
                rv.setTextViewText(R.id.task_item_title, title);
                rv.setTextViewText(R.id.task_item_period, period + " task");
                rv.setTextViewText(R.id.task_item_points, points > 0 ? points + " pts" : "");

                if (completed) {
                    rv.setInt(R.id.task_item_title, "setPaintFlags",
                            Paint.STRIKE_THRU_TEXT_FLAG | Paint.ANTI_ALIAS_FLAG);
                    rv.setTextColor(R.id.task_item_title, 0xFF555555);
                    rv.setTextColor(R.id.task_item_period, 0xFF444444);
                } else {
                    rv.setInt(R.id.task_item_title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG);
                    rv.setTextColor(R.id.task_item_title, 0xFFCCCCCC);
                    rv.setTextColor(R.id.task_item_period, 0xFF666666);
                }

                // Tap to toggle
                Intent fillIntent = new Intent();
                fillIntent.putExtra(EXTRA_TASK_INDEX, taskIndex);
                rv.setOnClickFillInIntent(R.id.task_item_check, fillIntent);
                rv.setOnClickFillInIntent(R.id.task_item_title, fillIntent);

            } catch (Exception ignored) {}
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return false; }
    }
}
