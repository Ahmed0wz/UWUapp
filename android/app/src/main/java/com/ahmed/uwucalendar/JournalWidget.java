package com.ahmed.uwucalendar;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

public class JournalWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            try { update(context, mgr, id); } catch (Exception ignored) {}
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle options) {
        try { update(context, mgr, id); } catch (Exception ignored) {}
    }

    public static void update(Context context, AppWidgetManager mgr, int widgetId) {
        try {
            JSONObject data = WidgetData.load(context);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_journal_layout);

            // Tap anywhere → open app to journal
            Intent intent = new Intent(context, MainActivity.class);
            intent.putExtra("open_view", "journal");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(context, 30, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_journal_root, pi);
            views.setOnClickPendingIntent(R.id.journal_edit_btn, pi);

            // Streak
            boolean ar = WidgetData.isAr(context);
            views.setTextViewText(R.id.journal_header_label, ar ? "اليومية" : "Journal");
            views.setTextViewText(R.id.journal_edit_btn, ar ? "فتح اليومية ←" : "Open Journal →");
            int streak = data.optInt("journalStreak", 0);
            if (streak > 0) {
                views.setTextViewText(R.id.journal_streak, "🔥 " + streak);
                views.setViewVisibility(R.id.journal_streak, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.journal_streak, View.GONE);
            }

            // Journal content
            String title   = data.optString("journalTitle", "");
            String content = data.optString("journalContent", "");
            int    score   = data.optInt("journalScore", 0);
            boolean hasEntry = !title.isEmpty() || !content.isEmpty();

            if (hasEntry) {
                views.setViewVisibility(R.id.journal_empty, View.GONE);
                views.setViewVisibility(R.id.journal_content, View.VISIBLE);

                if (!title.isEmpty()) {
                    views.setTextViewText(R.id.journal_title, title);
                    views.setViewVisibility(R.id.journal_title, View.VISIBLE);
                } else {
                    views.setViewVisibility(R.id.journal_title, View.GONE);
                }

                views.setTextViewText(R.id.journal_content, content);
                views.setTextViewText(R.id.journal_score,
                        score > 0 ? "⭐ " + score + (ar ? " نقطة" : " pts") : "");
            } else {
                views.setViewVisibility(R.id.journal_empty, View.VISIBLE);
                views.setViewVisibility(R.id.journal_content, View.GONE);
                views.setViewVisibility(R.id.journal_title, View.GONE);
                views.setTextViewText(R.id.journal_score, "");
                views.setTextViewText(R.id.journal_empty,
                        ar ? "لا يوجد مدخل اليوم\nاضغط للكتابة" : "No entry today\nTap to write");
            }

            mgr.updateAppWidget(widgetId, views);

        } catch (Exception ignored) {}
    }
}
