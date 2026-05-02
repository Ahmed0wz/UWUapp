package com.ahmed.uwucalendar;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

public class EventsWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new EventsRemoteViewsFactory(getApplicationContext());
    }

    static class EventsRemoteViewsFactory implements RemoteViewsFactory {
        private final Context ctx;
        private JSONArray events = new JSONArray();

        EventsRemoteViewsFactory(Context ctx) { this.ctx = ctx; }

        @Override public void onCreate() { loadData(); }
        @Override public void onDataSetChanged() { loadData(); }
        @Override public void onDestroy() {}

        private void loadData() {
            try {
                JSONObject data = WidgetData.load(ctx);
                JSONArray ev = data.optJSONArray("events");
                events = ev != null ? ev : new JSONArray();
            } catch (Exception e) { events = new JSONArray(); }
        }

        @Override public int getCount() { return events.length(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_event_item);
            try {
                JSONObject ev = events.getJSONObject(position);
                String title  = ev.optString("title", "");
                String start  = ev.optString("startTime", "");
                String end    = ev.optString("endTime", "");
                int color     = WidgetData.colorForKey(ev.optString("color", "blue"));
                String time   = formatTimeRange(start, end);

                rv.setTextViewText(R.id.item_title, title);
                rv.setTextViewText(R.id.item_time, time);
                rv.setInt(R.id.item_bar, "setBackgroundColor", color);
            } catch (Exception ignored) {}
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int pos) { return pos; }
        @Override public boolean hasStableIds() { return true; }

        private String formatTimeRange(String start, String end) {
            if (start == null || start.isEmpty()) return "";
            return fmt(start) + (end != null && !end.isEmpty() ? " – " + fmt(end) : "");
        }

        private String fmt(String t) {
            try {
                String[] p = t.split(":");
                int h = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
                String ap = h >= 12 ? " pm" : " am";
                int h12 = h % 12 == 0 ? 12 : h % 12;
                return m == 0 ? h12 + ap : h12 + ":" + String.format("%02d", m) + ap;
            } catch (Exception e) { return t; }
        }
    }
}
