package com.ahmed.uwucalendar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "UWU_BootReceiver";
    private static volatile boolean sFired = false;

    @Override
    public void onReceive(Context context, Intent intent) {
        final String action = intent.getAction();
        if (action == null) return;

        // Only act on boot-related broadcasts
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.LOCKED_BOOT_COMPLETED".equals(action)
                && !"android.intent.action.USER_UNLOCKED".equals(action)) {
            return;
        }

        // Prevent running multiple times (we listen for 3 broadcasts but only need to act once)
        if (sFired) {
            Log.d(TAG, "Already handled boot, skipping: " + action);
            return;
        }
        sFired = true;

        Log.d(TAG, "Boot broadcast: " + action + " — starting reschedule service");

        try {
            Intent serviceIntent = new Intent(context, AlarmRescheduleService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to start service, falling back to direct reschedule", e);
            // Fallback: try rescheduling directly (may get killed by Samsung but worth trying)
            try {
                AlarmRescheduleService.rescheduleFromStorage(context);
            } catch (Exception e2) {
                Log.e(TAG, "Direct reschedule also failed", e2);
            }
        }
    }
}
