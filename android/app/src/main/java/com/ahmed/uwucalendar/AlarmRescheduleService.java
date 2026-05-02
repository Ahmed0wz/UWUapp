package com.ahmed.uwucalendar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

public class AlarmRescheduleService extends Service {

    private static final String TAG = "UWU_RescheduleService";
    private static final String CHANNEL_ID = "uwu_reschedule_channel";
    private static final int NOTIF_ID = 99999;
    private static boolean sRunning = false;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Prevent duplicate runs from multiple boot broadcasts
        if (sRunning) {
            Log.d(TAG, "Already running, skipping");
            stopSelf();
            return START_NOT_STICKY;
        }
        sRunning = true;
        Log.d(TAG, "Starting alarm reschedule");

        // Must call startForeground immediately
        startForeground(NOTIF_ID, buildNotification());

        // Do work then stop on a handler so startForeground has time to register
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                int count = rescheduleAlarms();
                Log.d(TAG, "Rescheduled " + count + " alarms");
            } catch (Exception e) {
                Log.e(TAG, "Failed to reschedule", e);
            } finally {
                // Explicitly remove notification and stop
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE);
                } else {
                    stopForeground(true);
                }
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(NOTIF_ID);
                sRunning = false;
                stopSelf();
            }
        });

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        sRunning = false;
        // Belt and suspenders — make sure notification is gone
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(NOTIF_ID);
        Log.d(TAG, "onDestroy");
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Alarm Reschedule", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            ch.enableVibration(false);
            ch.setSound(null, null);
            ch.setDescription("Brief service to restore alarms after restart");
            nm.createNotificationChannel(ch);
        }

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Restoring alarms")
                .setPriority(Notification.PRIORITY_MIN)
                .build();
    }

    /** Shared reschedule logic — also callable from MainActivity as fallback */
    public static int rescheduleFromStorage(Context context) {
        Context dpc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? context.createDeviceProtectedStorageContext() : context;

        SharedPreferences prefs = dpc.getSharedPreferences("uwu_boot_alarms", MODE_PRIVATE);
        String ids = prefs.getString("alarm_ids", "");
        Log.d(TAG, "Device-protected alarm_ids = '" + ids + "' (all keys: " + prefs.getAll().size() + ")");
        if (ids.isEmpty()) return 0;

        AlarmManager am = (AlarmManager) context.getSystemService(ALARM_SERVICE);
        if (am == null) return 0;

        long now = System.currentTimeMillis();
        int scheduled = 0;

        for (String idStr : ids.split("\\|")) {
            if (idStr.isEmpty()) continue;
            long eventId;
            try { eventId = Long.parseLong(idStr); } catch (NumberFormatException e) { continue; }

            String pfx = "alarm_" + eventId + "_";
            long timestamp = prefs.getLong(pfx + "ts", 0);
            if (timestamp <= now) continue;

            String  title      = prefs.getString (pfx + "title",       "Alarm");
            String  time       = prefs.getString (pfx + "time",        "");
            String  difficulty = prefs.getString (pfx + "difficulty",   "medium");
            String  eqTypes    = prefs.getString (pfx + "eqTypes",     "[]");
            int     eqCount    = prefs.getInt    (pfx + "eqCount",     2);
            int     snoozeMins = prefs.getInt    (pfx + "snoozeMins",  5);
            int     snoozeLimit= prefs.getInt    (pfx + "snoozeLimit", 0);
            String  ringtone   = prefs.getString (pfx + "ringtone",    "");
            boolean gentleWake = prefs.getBoolean(pfx + "gentleWake",  true);
            boolean wakeUpCheck= prefs.getBoolean(pfx + "wakeUpCheck", false);
            boolean safetyStop = prefs.getBoolean(pfx + "safetyStop",  false);
            int     safetyStopMins = prefs.getInt(pfx + "safetyStopMins", 5);
            int     eqTimer    = prefs.getInt    (pfx + "eqTimer",     0);

            Intent alarmIntent = new Intent(context, AlarmReceiver.class);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,       eventId);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,    title);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,     time);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_DIFFICULTY,     difficulty);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, eqTypes);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       eqCount);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     snoozeMins);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,   snoozeLimit);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT,   0);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_RINGTONE,       ringtone);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,    gentleWake);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,  wakeUpCheck);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,    safetyStop);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
            alarmIntent.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,       eqTimer);

            int reqCode = (int)(eventId % Integer.MAX_VALUE);
            PendingIntent pi = PendingIntent.getBroadcast(context, reqCode, alarmIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Intent showIntent = new Intent(context, MainActivity.class);
            PendingIntent showPi = PendingIntent.getActivity(context, reqCode, showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            try {
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(timestamp, showPi), pi);
                scheduled++;
                Log.d(TAG, "Scheduled alarm " + eventId + " at " + timestamp);
            } catch (SecurityException e) {
                Log.e(TAG, "SecurityException for alarm " + eventId, e);
            }
        }
        return scheduled;
    }

    private int rescheduleAlarms() {
        return rescheduleFromStorage(this);
    }
}
