package com.ahmed.uwucalendar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Fires 2 minutes after the alarm is dismissed (when wakeUpCheck = true).
 * Shows a notification with an "I'm awake" action button.
 * If not tapped within 2 minutes, WakeUpTimeoutReceiver fires the alarm again.
 */
public class WakeUpCheckReceiver extends BroadcastReceiver {

    public static final String CHANNEL_ID      = "uwu_wakeup_check_channel";
    public static final int    NOTIF_ID_OFFSET = 30000;

    @Override
    public void onReceive(Context context, Intent intent) {
        String title   = intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_TITLE);
        String time    = intent.getStringExtra(AlarmReceiver.EXTRA_EVENT_TIME);
        long   eventId = intent.getLongExtra(AlarmReceiver.EXTRA_EVENT_ID, 0);
        String equationTypes = intent.getStringExtra(AlarmReceiver.EXTRA_EQUATION_TYPES);
        if (equationTypes == null) equationTypes = "[]";
        int    snooze  = intent.getIntExtra(AlarmReceiver.EXTRA_SNOOZE_MIN, 5);
        String ring    = intent.getStringExtra(AlarmReceiver.EXTRA_RINGTONE);
        int    eqCount = intent.getIntExtra(AlarmReceiver.EXTRA_EQ_COUNT, 2);
        boolean gentle = intent.getBooleanExtra(AlarmReceiver.EXTRA_GENTLE_WAKE, true);

        int notifId = (int)(eventId % Integer.MAX_VALUE) + NOTIF_ID_OFFSET;

        // "I'm awake" dismiss action
        Intent dismissIntent = new Intent(context, WakeUpDismissReceiver.class);
        dismissIntent.putExtra(AlarmReceiver.EXTRA_EVENT_ID, eventId);
        dismissIntent.putExtra("notif_id", notifId);
        // also cancel the timeout alarm
        dismissIntent.putExtra("timeout_req_code", (int)(eventId % Integer.MAX_VALUE) + 25000);
        PendingIntent dismissPi = PendingIntent.getBroadcast(context,
                (int)(eventId % Integer.MAX_VALUE) + 21000,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Schedule the re-fire timeout in 2 more minutes if user ignores
        Intent timeoutIntent = new Intent(context, AlarmReceiver.class);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, title);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,  time);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,    eventId);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, equationTypes);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,  snooze);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_RINGTONE,    ring);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,    eqCount);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE, gentle);
        timeoutIntent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK, true);

        int timeoutReqCode = (int)(eventId % Integer.MAX_VALUE) + 25000;
        PendingIntent timeoutPi = PendingIntent.getBroadcast(context, timeoutReqCode,
                timeoutIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            long fireAt = System.currentTimeMillis() + 2 * 60 * 1000L;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, timeoutPi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, fireAt, timeoutPi);
            }
        }

        // Build and show the notification
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Wake Up Check", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Confirm you are awake after an alarm");
            ch.enableVibration(true);
            ch.setBypassDnd(true);
            nm.createNotificationChannel(ch);
        }

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
            builder.setPriority(Notification.PRIORITY_MAX);
        }

        String notifTitle = "Are you awake?";
        String notifBody  = (title != null && !title.isEmpty() ? title + " · " : "")
                + "Tap to confirm or alarm will fire again in 2 min";

        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
               .setContentTitle(notifTitle)
               .setContentText(notifBody)
               .setStyle(new Notification.BigTextStyle().bigText(notifBody))
               .setCategory(Notification.CATEGORY_ALARM)
               .setAutoCancel(false)
               .setOngoing(true)
               .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                       "I'm awake", dismissPi);

        nm.notify(notifId, builder.build());
    }
}
