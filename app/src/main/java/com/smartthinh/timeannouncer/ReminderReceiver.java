package com.smartthinh.timeannouncer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.util.Log;

public class ReminderReceiver extends BroadcastReceiver {

    private static final String TAG = "ReminderReceiver";
    private static PowerManager.WakeLock sWakeLock;

    public static synchronized void acquireWakeLock(Context context) {
        if (sWakeLock != null && sWakeLock.isHeld()) {
            return;
        }
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                sWakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "TimeAnnouncer:ReminderWakeLock"
                );
                sWakeLock.acquire(20 * 1000L);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to acquire WakeLock for reminder", e);
        }
    }

    public static synchronized void releaseWakeLock() {
        if (sWakeLock != null && sWakeLock.isHeld()) {
            try {
                sWakeLock.release();
            } catch (Exception ignored) {}
            sWakeLock = null;
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d(TAG, "Reminder alarm trigger received!");
        acquireWakeLock(context);

        long reminderId = intent != null ? intent.getLongExtra(ReminderManagerHelper.EXTRA_REMINDER_ID, -1) : -1;
        TimeAnnouncementService.announceReminder(context, reminderId);
    }
}
