package com.ahmed.uwucalendar;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Receives the "I'm awake" tap from the wake up check notification.
 * Cancels the timeout alarm and dismisses the notification.
 */
public class WakeUpDismissReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        int  notifId         = intent.getIntExtra("notif_id", 0);
        int  timeoutReqCode  = intent.getIntExtra("timeout_req_code", 0);

        // Cancel the timeout re-fire alarm
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am != null && timeoutReqCode != 0) {
            Intent timeoutIntent = new Intent(context, AlarmReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(context, timeoutReqCode,
                    timeoutIntent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pi != null) am.cancel(pi);
        }

        // Dismiss the wake up check notification
        NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && notifId != 0) nm.cancel(notifId);
    }
}
