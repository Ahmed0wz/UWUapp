package com.ahmed.uwucalendar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

public class AlarmReceiver extends BroadcastReceiver {

    public static final String EXTRA_EVENT_TITLE   = "event_title";
    public static final String EXTRA_EVENT_TIME    = "event_time";
    public static final String EXTRA_EVENT_ID      = "event_id";
    public static final String EXTRA_DIFFICULTY    = "difficulty";
    public static final String EXTRA_SNOOZE_MIN    = "snooze_min";
    public static final String EXTRA_SNOOZE_LIMIT  = "snooze_limit";
    public static final String EXTRA_SNOOZE_COUNT  = "snooze_count";
    public static final String EXTRA_RINGTONE      = "ringtone_uri";
    public static final String EXTRA_EQ_COUNT      = "eq_count";
    public static final String EXTRA_EQUATION_TYPES = "equation_types";
    public static final String EXTRA_GENTLE_WAKE   = "gentle_wake";
    public static final String EXTRA_WAKE_UP_CHECK = "wake_up_check";
    public static final String EXTRA_SAFETY_STOP   = "safety_stop";
    public static final String EXTRA_SAFETY_STOP_MINS = "safety_stop_mins";
    public static final String EXTRA_EQ_TIMER      = "eq_timer";

    public static final String CHANNEL_ID = "uwu_alarm_channel";

    @Override
    public void onReceive(Context context, Intent intent) {
        String title      = intent.getStringExtra(EXTRA_EVENT_TITLE);
        String time       = intent.getStringExtra(EXTRA_EVENT_TIME);
        long   eventId    = intent.getLongExtra(EXTRA_EVENT_ID, 0);
        String diff       = intent.getStringExtra(EXTRA_DIFFICULTY);
        int    snooze     = intent.getIntExtra(EXTRA_SNOOZE_MIN, 5);
        int    snoozeLimit = intent.getIntExtra(EXTRA_SNOOZE_LIMIT, 0);
        int    snoozeCount = intent.getIntExtra(EXTRA_SNOOZE_COUNT, 0);
        String ringtone   = intent.getStringExtra(EXTRA_RINGTONE);
        String eqTypes    = intent.getStringExtra(EXTRA_EQUATION_TYPES);
        boolean gentleWake   = intent.getBooleanExtra(EXTRA_GENTLE_WAKE, true);
        boolean wakeUpCheck  = intent.getBooleanExtra(EXTRA_WAKE_UP_CHECK, false);
        boolean safetyStop   = intent.getBooleanExtra(EXTRA_SAFETY_STOP, false);
        int     safetyStopMins = intent.getIntExtra(EXTRA_SAFETY_STOP_MINS, 5);
        int    eqTimer    = intent.getIntExtra(EXTRA_EQ_TIMER, 0);

        Intent alarmIntent = new Intent(context, AlarmActivity.class);
        alarmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        alarmIntent.putExtra(EXTRA_EVENT_TITLE,    title);
        alarmIntent.putExtra(EXTRA_EVENT_TIME,     time);
        alarmIntent.putExtra(EXTRA_EVENT_ID,       eventId);
        alarmIntent.putExtra(EXTRA_DIFFICULTY,     diff);
        alarmIntent.putExtra(EXTRA_SNOOZE_MIN,     snooze);
        alarmIntent.putExtra(EXTRA_SNOOZE_LIMIT,   snoozeLimit);
        alarmIntent.putExtra(EXTRA_SNOOZE_COUNT,   snoozeCount);
        alarmIntent.putExtra(EXTRA_RINGTONE,       ringtone);
        alarmIntent.putExtra(EXTRA_EQ_COUNT,       intent.getIntExtra(EXTRA_EQ_COUNT, 2));
        alarmIntent.putExtra(EXTRA_EQUATION_TYPES, eqTypes != null ? eqTypes : "[]");
        alarmIntent.putExtra(EXTRA_GENTLE_WAKE,    gentleWake);
        alarmIntent.putExtra(EXTRA_WAKE_UP_CHECK,  wakeUpCheck);
        alarmIntent.putExtra(EXTRA_SAFETY_STOP,    safetyStop);
        alarmIntent.putExtra(EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        alarmIntent.putExtra(EXTRA_EQ_TIMER,       eqTimer);

        int reqCode = (int)(eventId % Integer.MAX_VALUE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && Settings.canDrawOverlays(context)) {
            context.startActivity(alarmIntent);
            return;
        }

        PendingIntent fullScreenPI = PendingIntent.getActivity(
                context, reqCode, alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Event alarm notifications");
            channel.enableVibration(true);
            channel.setBypassDnd(true);
            if (nm != null) nm.createNotificationChannel(channel);
        }

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_MAX);
        }

        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
               .setContentTitle(title != null ? title : "Event Reminder")
               .setContentText(time != null ? time : "")
               .setCategory(Notification.CATEGORY_ALARM)
               .setAutoCancel(false)
               .setOngoing(true)
               .setFullScreenIntent(fullScreenPI, true)
               .setContentIntent(fullScreenPI);

        if (nm != null) nm.notify(reqCode, builder.build());
    }
}
