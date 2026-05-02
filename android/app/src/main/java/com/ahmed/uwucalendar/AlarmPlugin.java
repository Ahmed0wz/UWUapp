package com.ahmed.uwucalendar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "AlarmPlugin")
public class AlarmPlugin extends Plugin {

    @PluginMethod
    public void scheduleAlarm(PluginCall call) {
        long    eventId    = call.getLong("eventId", 0L);
        String  title      = call.getString("title", "Event");
        String  time       = call.getString("time", "");
        long    timestamp  = call.getLong("timestamp", 0L);
        String  difficulty = call.getString("difficulty", "medium");
        int     eqCount    = call.getInt("eqCount", 2);
        int     snoozeMins   = call.getInt("snoozeMins", 5);
        int     snoozeLimit  = call.getInt("snoozeLimit", 0);
        String  ringtone     = call.getString("ringtoneUri", "");
        String  eqTypes      = call.getString("equationTypes", "[]");
        boolean gentleWake   = Boolean.TRUE.equals(call.getBoolean("gentleWake", true));
        boolean wakeUpCheck  = Boolean.TRUE.equals(call.getBoolean("wakeUpCheck", false));
        boolean safetyStop   = Boolean.TRUE.equals(call.getBoolean("safetyStop", false));
        int     safetyStopMins = call.getInt("safetyStopMins", 5);
        int     eqTimer      = call.getInt("eqTimer", 0);

        Context ctx = getContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);

        Intent intent = new Intent(ctx, AlarmReceiver.class);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,       eventId);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,    title);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,     time);
        intent.putExtra(AlarmReceiver.EXTRA_DIFFICULTY,     difficulty);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     snoozeMins);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,   snoozeLimit);
        intent.putExtra(AlarmReceiver.EXTRA_RINGTONE,       ringtone);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       eqCount);
        intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, eqTypes);
        intent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,    gentleWake);
        intent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,  wakeUpCheck);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,    safetyStop);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,       eqTimer);

        int reqCode = (int)(eventId % Integer.MAX_VALUE);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (am != null && timestamp > 0) {
            // setAlarmClock is the highest-priority alarm type — shown in status bar,
            // immune to Doze, fires even on lock screen. Used by all alarm clock apps.
            Intent showIntent = new Intent(ctx, MainActivity.class);
            PendingIntent showPi = PendingIntent.getActivity(ctx, reqCode, showIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(timestamp, showPi), pi);

            // Persist to device-protected storage so BootReceiver can read it
            // before first unlock (credential-encrypted storage isn't accessible then)
            saveToDeviceProtectedStorage(ctx, eventId, timestamp, title, time,
                    difficulty, eqTypes, eqCount, snoozeMins, snoozeLimit, ringtone,
                    gentleWake, wakeUpCheck, safetyStop, safetyStopMins, eqTimer);
        }
        call.resolve();
    }

    private void saveToDeviceProtectedStorage(Context ctx, long eventId, long timestamp,
            String title, String time, String difficulty, String eqTypes, int eqCount,
            int snoozeMins, int snoozeLimit, String ringtone, boolean gentleWake,
            boolean wakeUpCheck, boolean safetyStop, int safetyStopMins, int eqTimer) {
        // Use device-protected storage — readable before first unlock after reboot
        Context dpc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? ctx.createDeviceProtectedStorageContext() : ctx;
        SharedPreferences prefs = dpc.getSharedPreferences("uwu_boot_alarms", Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        String pfx = "alarm_" + eventId + "_";
        ed.putLong   (pfx + "ts",         timestamp);
        ed.putString (pfx + "title",       title);
        ed.putString (pfx + "time",        time);
        ed.putString (pfx + "difficulty",  difficulty != null ? difficulty : "medium");
        ed.putString (pfx + "eqTypes",     eqTypes);
        ed.putInt    (pfx + "eqCount",     eqCount);
        ed.putInt    (pfx + "snoozeMins",  snoozeMins);
        ed.putInt    (pfx + "snoozeLimit", snoozeLimit);
        ed.putString (pfx + "ringtone",    ringtone);
        ed.putBoolean(pfx + "gentleWake",  gentleWake);
        ed.putBoolean(pfx + "wakeUpCheck", wakeUpCheck);
        ed.putBoolean(pfx + "safetyStop",  safetyStop);
        ed.putInt    (pfx + "safetyStopMins", safetyStopMins);
        ed.putInt    (pfx + "eqTimer",     eqTimer);
        String ids = prefs.getString("alarm_ids", "");
        String idStr = String.valueOf(eventId);
        if (!ids.contains("|" + idStr + "|")) ed.putString("alarm_ids", ids + "|" + idStr + "|");
        // commit() is synchronous — guarantees data is on disk before returning.
        // apply() is async and Samsung can kill the process before it flushes.
        boolean saved = ed.commit();
        android.util.Log.d("UWU_AlarmPlugin", "Saved alarm " + eventId + " to boot storage: " + saved
                + " ids=" + prefs.getString("alarm_ids", ""));
    }

    private void removeFromDeviceProtectedStorage(Context ctx, long eventId) {
        Context dpc = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                ? ctx.createDeviceProtectedStorageContext() : ctx;
        SharedPreferences prefs = dpc.getSharedPreferences("uwu_boot_alarms", Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        String pfx = "alarm_" + eventId + "_";
        for (String k : new String[]{"ts","title","time","difficulty","eqTypes","eqCount",
                "snoozeMins","snoozeLimit","ringtone","gentleWake","wakeUpCheck","safetyStop","safetyStopMins","eqTimer"})
            ed.remove(pfx + k);
        ed.putString("alarm_ids", prefs.getString("alarm_ids","").replace("|"+eventId+"|","|"));
        ed.commit();
    }

    @PluginMethod
    public void saveAlarmStore(PluginCall call) {
        call.resolve(); // no-op, persistence now happens in scheduleAlarm
    }

    @PluginMethod
    public void previewAlarm(PluginCall call) {
        String eqTypes    = call.getString("equationTypes", "[]");
        int    eqCount    = call.getInt("eqCount", 2);
        int    snoozeMins = call.getInt("snoozeMins", 5);
        String ringtone   = call.getString("ringtoneUri", "");
        boolean gentleWake = Boolean.TRUE.equals(call.getBoolean("gentleWake", true));

        Context ctx = getContext();
        Intent intent = new Intent(ctx, AlarmActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra(AlarmActivity.EXTRA_PREVIEW_MODE,    true);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,     "Preview");
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,      "");
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,        -1L);
        intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES,  eqTypes);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,        eqCount);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,      snoozeMins);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,    0);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT,    0);
        intent.putExtra(AlarmReceiver.EXTRA_RINGTONE,        ringtone);
        intent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,     gentleWake);
        intent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,   false);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,     false);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,       call.getInt("eqTimer", 0));
        ctx.startActivity(intent);
        call.resolve();
    }

    @PluginMethod
    public void cancelAlarm(PluginCall call) {
        long eventId = call.getLong("eventId", 0L);
        Context ctx  = getContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);

        Intent intent = new Intent(ctx, AlarmReceiver.class);
        int reqCode   = (int)(eventId % Integer.MAX_VALUE);
        PendingIntent pi = PendingIntent.getBroadcast(ctx, reqCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null && am != null) am.cancel(pi);

        removeFromDeviceProtectedStorage(ctx, eventId);
        call.resolve();
    }

    // Launch the ringtone picker — result is stored in SharedPreferences
    @PluginMethod
    public void pickRingtone(PluginCall call) {
        String current = call.getString("currentUri", "");
        Intent intent = new Intent(getContext(), RingtonePickerActivity.class);
        intent.putExtra(RingtonePickerActivity.EXTRA_CURRENT_URI, current);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(intent);
        call.resolve(); // JS will poll for result via getRingtoneResult
    }

    // JS calls this after returning from the picker to get the selected ringtone
    @PluginMethod
    public void getRingtoneResult(PluginCall call) {
        SharedPreferences prefs = getContext().getSharedPreferences(
                RingtonePickerActivity.PREFS_NAME, Context.MODE_PRIVATE);
        boolean ready = prefs.getBoolean(RingtonePickerActivity.PREF_READY, false);
        JSObject ret = new JSObject();
        ret.put("ready", ready);
        if (ready) {
            ret.put("uri",  prefs.getString(RingtonePickerActivity.PREF_URI,  ""));
            ret.put("name", prefs.getString(RingtonePickerActivity.PREF_NAME, "Default"));
            // Clear after reading
            prefs.edit().putBoolean(RingtonePickerActivity.PREF_READY, false).apply();
        }
        call.resolve(ret);
    }


    public static final String BG_PREFS    = "uwu_alarm_bg";
    public static final String BG_PREF_URI = "bg_uri";

    @PluginMethod
    public void pickAlarmBackground(PluginCall call) {
        // Launch gallery picker via intent — result stored in SharedPreferences by BgPickerActivity
        Intent intent = new Intent(getContext(), BgPickerActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(intent);
        call.resolve();
    }

    @PluginMethod
    public void getAlarmBackground(PluginCall call) {
        String uri = getContext().getSharedPreferences(BG_PREFS, Context.MODE_PRIVATE)
                .getString(BG_PREF_URI, "");
        JSObject ret = new JSObject();
        ret.put("uri", uri);
        call.resolve(ret);
    }

    @PluginMethod
    public void removeAlarmBackground(PluginCall call) {
        getContext().getSharedPreferences(BG_PREFS, Context.MODE_PRIVATE)
                .edit().putString(BG_PREF_URI, "").apply();
        call.resolve();
    }


    @PluginMethod
    public void getLastDismissedEventAlarm(PluginCall call) {
        long eventId = getContext()
                .getSharedPreferences("uwu_prefs", Context.MODE_PRIVATE)
                .getLong("last_dismissed_event_alarm", 0);
        JSObject ret = new JSObject();
        ret.put("eventId", eventId);
        call.resolve(ret);
    }

    @PluginMethod
    public void clearLastDismissedEventAlarm(PluginCall call) {
        getContext().getSharedPreferences("uwu_prefs", Context.MODE_PRIVATE)
                .edit().putLong("last_dismissed_event_alarm", 0).apply();
        call.resolve();
    }

    @PluginMethod
    public void getPendingScoreAdjustment(PluginCall call) {
        android.content.SharedPreferences prefs = getContext()
                .getSharedPreferences("UWUWidget", android.content.Context.MODE_PRIVATE);
        int adj = prefs.getInt("score_pending_adjustment", 0);
        // Clear after reading
        prefs.edit().putInt("score_pending_adjustment", 0).apply();
        JSObject ret = new JSObject();
        ret.put("adjustment", adj);
        call.resolve(ret);
    }

    @PluginMethod
    public void checkOverlayPermission(PluginCall call) {
        JSObject ret = new JSObject();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            ret.put("granted", android.provider.Settings.canDrawOverlays(getContext()));
        } else {
            ret.put("granted", true);
        }
        call.resolve(ret);
    }

    @PluginMethod
    public void requestOverlayPermission(PluginCall call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !android.provider.Settings.canDrawOverlays(getContext())) {
            Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getContext().getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
        }
        call.resolve();
    }

    @PluginMethod
    public void checkBatteryOptimization(PluginCall call) {
        JSObject ret = new JSObject();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getContext().getSystemService(Context.POWER_SERVICE);
            ret.put("exempt", pm != null && pm.isIgnoringBatteryOptimizations(
                    getContext().getPackageName()));
        } else {
            ret.put("exempt", true);
        }
        call.resolve(ret);
    }

    @PluginMethod
    public void requestBatteryOptimization(PluginCall call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getContext().getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getContext().getPackageName())) {
                Intent intent = new Intent(
                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getContext().getPackageName()));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
            }
        }
        call.resolve();
    }
}
