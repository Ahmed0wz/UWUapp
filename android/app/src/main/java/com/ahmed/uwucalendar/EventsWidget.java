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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class EventsWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            try { update(context, mgr, id); }
            catch (Exception e) { }
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle options) {
        try { update(context, mgr, id); } catch (Exception e) { }
    }

    public static void update(Context context, AppWidgetManager mgr, int widgetId) {
        try {
            JSONObject data = WidgetData.load(context);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_events_layout);

            // Tap open app
            Intent tapIntent = new Intent(context, MainActivity.class);
            tapIntent.putExtra("open_view", "day");
            tapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(context, 10, tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_root, pi);

            // Language
            boolean ar = WidgetData.isAr(context);
            Locale locale = ar ? new Locale("ar") : Locale.ENGLISH;

            // Date labels
            Date today = new Date();
            views.setTextViewText(R.id.widget_month_name,
                    new SimpleDateFormat("MMM", locale).format(today).toUpperCase());
            views.setTextViewText(R.id.widget_day_num,
                    new SimpleDateFormat("d", locale).format(today));
            views.setTextViewText(R.id.widget_day_name,
                    new SimpleDateFormat("EEE", locale).format(today).toUpperCase());

            // Hijri date
            String hijriDate = data.optString("hijriDate", "");
            views.setTextViewText(R.id.widget_hijri, hijriDate);
            views.setViewVisibility(R.id.widget_hijri, hijriDate.isEmpty() ? View.GONE : View.VISIBLE);

            // All-day events
            JSONArray allDayArr = data.optJSONArray("allDayEvents");
            boolean hasAllDay = allDayArr != null && allDayArr.length() > 0;
            int[] allDayIds = { R.id.allday1, R.id.allday2 };
            for (int i = 0; i <  allDayIds.length; i++) {
                if (hasAllDay && i < allDayArr.length()) {
                    JSONObject ev = allDayArr.getJSONObject(i);
                    int color = WidgetData.colorForKey(ev.optString("color", "blue"));
                    String title = ev.optString("title", "");
                    if (i == 1 && allDayArr.length() > 2)
                        title = "+" + (allDayArr.length() - 1) + (ar ? " \u0623\u062e\u0631\u0649" : " more");
                    views.setTextViewText(allDayIds[i], title);
                    views.setInt(allDayIds[i], "setBackgroundColor", (color & 0x00FFFFFF) | 0xAA000000);
                    views.setViewVisibility(allDayIds[i], View.VISIBLE);
                } else {
                    views.setViewVisibility(allDayIds[i], View.GONE);
                }
            }

            // No-events placeholder
            JSONArray events = data.optJSONArray("events");
            boolean hasEvents = events != null && events.length() > 0;
            views.setViewVisibility(R.id.no_events, (!hasEvents && !hasAllDay) ? View.VISIBLE : View.GONE);
            views.setTextViewText(R.id.no_events, ar ? "\u0644\u0627 \u0623\u062d\u062f\u0627\u062b \u0627\u0644\u064a\u0648\u0645" : "No events today");

            // Scrollable list
            Intent serviceIntent = new Intent(context, EventsWidgetService.class);
            views.setRemoteAdapter(R.id.events_list, serviceIntent);
            views.setEmptyView(R.id.events_list, R.id.no_events);

            mgr.updateAppWidget(widgetId, views);
            mgr.notifyAppWidgetViewDataChanged(widgetId, R.id.events_list);

        } catch (Exception e) {
            try {
                RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_events_layout);
                views.setTextViewText(R.id.widget_day_num, "\u2014");
                mgr.updateAppWidget(widgetId, views);
            } catch (Exception ignored) { }
        }
    }

}
