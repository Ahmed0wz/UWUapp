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

public class ScoreWidget extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) {
            try { update(context, mgr, id, mgr.getAppWidgetOptions(id)); }
            catch (Exception ignored) {}
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle options) {
        try { update(context, mgr, id, options); } catch (Exception ignored) {}
    }

    public static void update(Context context, AppWidgetManager mgr, int widgetId, Bundle options) {
        try {
            int minH = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 73) : 73;
            int minW = options != null ? options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 146) : 146;

            JSONObject data = WidgetData.load(context);
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_score_layout);

            // Tap score area → open app to score page
            Intent tapIntent = new Intent(context, MainActivity.class);
            tapIntent.putExtra("open_view", "score");
            tapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent tapPi = PendingIntent.getActivity(context, 40, tapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_score_root, tapPi);

            // + button
            Intent addIntent = new Intent(context, ScoreAdjustReceiver.class);
            addIntent.setAction(ScoreAdjustReceiver.ACTION_ADD);
            addIntent.putExtra(ScoreAdjustReceiver.EXTRA_AMOUNT, 5);
            PendingIntent addPi = PendingIntent.getBroadcast(context, 41, addIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.score_add_btn, addPi);

            // - button
            Intent subIntent = new Intent(context, ScoreAdjustReceiver.class);
            subIntent.setAction(ScoreAdjustReceiver.ACTION_SUBTRACT);
            subIntent.putExtra(ScoreAdjustReceiver.EXTRA_AMOUNT, 5);
            PendingIntent subPi = PendingIntent.getBroadcast(context, 42, subIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.score_sub_btn, subPi);

            // Scores
            boolean ar = WidgetData.isAr(context);
            int scoreDay     = data.optInt("scoreDay",     0);
            int scoreWeek    = data.optInt("scoreWeek",    0);
            int scoreMonth   = data.optInt("scoreMonth",   0);
            int scoreYear    = data.optInt("scoreYear",    0);
            int scoreAllTime = data.optInt("scoreAllTime", 0);

            views.setTextViewText(R.id.score_today,   fmtScore(scoreDay));
            views.setTextViewText(R.id.score_week,    fmtScore(scoreWeek));
            views.setTextViewText(R.id.score_month,   fmtScore(scoreMonth));
            views.setTextViewText(R.id.score_year,    fmtScore(scoreYear));
            views.setTextViewText(R.id.score_alltime, fmtScore(scoreAllTime));

            // Translated static labels
            views.setTextViewText(R.id.score_label,        ar ? "النقاط"  : "Score");
            views.setTextViewText(R.id.score_today_label,  ar ? "اليوم"   : "TODAY");
            views.setTextViewText(R.id.score_week_label,   ar ? "أسبوع"   : "WK");
            views.setTextViewText(R.id.score_month_label,  ar ? "شهر"     : "MO");
            views.setTextViewText(R.id.score_year_label,   ar ? "سنة"     : "YR");
            views.setTextViewText(R.id.score_alltime_label,ar ? "الكل"    : "ALL");
            views.setTextViewText(R.id.score_vars_label,   ar ? "المتغيرات" : "Variables");
            views.setTextViewText(R.id.score_pts_label,    ar ? "٥ نقاط"  : "5pts");

            // Show detail row when tall enough
            boolean showDetail = minH >= 160;
            views.setViewVisibility(R.id.score_detail_row, showDetail ? View.VISIBLE : View.GONE);

            // Show variables when wide enough
            boolean showVars = minW >= 280;
            if (showVars) {
                views.setViewVisibility(R.id.score_vars_container, View.VISIBLE);

                // Set adapter
                Intent serviceIntent = new Intent(context, ScoreVariablesService.class);
                views.setRemoteAdapter(R.id.score_vars_list, serviceIntent);

                // Template intent for variable taps — ScoreAdjustReceiver handles it
                Intent templateIntent = new Intent(context, ScoreAdjustReceiver.class);
                templateIntent.setAction(ScoreAdjustReceiver.ACTION_ADD);
                PendingIntent templatePi = PendingIntent.getBroadcast(context, 43, templateIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                views.setPendingIntentTemplate(R.id.score_vars_list, templatePi);

                mgr.notifyAppWidgetViewDataChanged(widgetId, R.id.score_vars_list);
            } else {
                views.setViewVisibility(R.id.score_vars_container, View.GONE);
            }

            mgr.updateAppWidget(widgetId, views);

        } catch (Exception ignored) {}
    }

    private static String fmtScore(int n) {
        if (n >= 1_000_000) return Math.round(n / 1_000_000.0 * 10) / 10.0 + "M";
        if (n >= 1_000)     return Math.round(n / 1_000.0 * 10) / 10.0 + "K";
        return String.valueOf(n);
    }
}
