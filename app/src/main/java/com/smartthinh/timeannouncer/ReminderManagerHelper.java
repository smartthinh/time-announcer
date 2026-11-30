package com.smartthinh.timeannouncer;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

public class ReminderManagerHelper {

    private static final String TAG = "ReminderManagerHelper";
    public static final String ACTION_REMINDER_TRIGGER = "com.smartthinh.timeannouncer.ACTION_REMINDER_TRIGGER";
    public static final String EXTRA_REMINDER_ID = "reminder_id";
    public static final String PREF_KEY_REMINDERS = "saved_reminders_list";

    public static List<ReminderItem> loadReminders(Context context) {
        List<ReminderItem> list = new ArrayList<>();
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(context);
        String jsonStr = prefs.getString(PREF_KEY_REMINDERS, null);
        if (jsonStr != null && !jsonStr.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(jsonStr);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    list.add(ReminderItem.fromJson(obj));
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed to parse reminders JSON", e);
            }
        }
        // Sort by time: hour then minute
        Collections.sort(list, new Comparator<ReminderItem>() {
            @Override
            public int compare(ReminderItem r1, ReminderItem r2) {
                if (r1.getHour() != r2.getHour()) {
                    return Integer.compare(r1.getHour(), r2.getHour());
                }
                return Integer.compare(r1.getMinute(), r2.getMinute());
            }
        });
        return list;
    }

    public static void saveReminders(Context context, List<ReminderItem> reminders) {
        JSONArray arr = new JSONArray();
        for (ReminderItem item : reminders) {
            arr.put(item.toJson());
        }
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(context);
        prefs.edit().putString(PREF_KEY_REMINDERS, arr.toString()).apply();
    }

    public static ReminderItem getReminderById(Context context, long id) {
        List<ReminderItem> list = loadReminders(context);
        for (ReminderItem item : list) {
            if (item.getId() == id) {
                return item;
            }
        }
        return null;
    }

    public static ReminderItem getReminderForTime(Context context, int hour, int minute) {
        List<ReminderItem> list = loadReminders(context);
        for (ReminderItem item : list) {
            if (item.isEnabled() && item.getHour() == hour && item.getMinute() == minute) {
                return item;
            }
        }
        return null;
    }

    public static void saveOrUpdateReminder(Context context, ReminderItem reminder) {
        List<ReminderItem> list = loadReminders(context);
        boolean found = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId() == reminder.getId()) {
                list.set(i, reminder);
                found = true;
                break;
            }
        }
        if (!found) {
            list.add(reminder);
        }
        saveReminders(context, list);
        scheduleNextReminder(context);
    }

    public static void deleteReminders(Context context, List<Long> idsToDelete) {
        List<ReminderItem> list = loadReminders(context);
        Iterator<ReminderItem> iterator = list.iterator();
        while (iterator.hasNext()) {
            ReminderItem item = iterator.next();
            if (idsToDelete.contains(item.getId())) {
                iterator.remove();
            }
        }
        saveReminders(context, list);
        scheduleNextReminder(context);
    }

    public static void scheduleNextReminder(Context context) {
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(context);
        boolean customVoiceEnabled = prefs.getBoolean("custom_voice_enabled", false);

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REMINDER_TRIGGER);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pi = PendingIntent.getBroadcast(context, 8888, intent, flags);

        if (customVoiceEnabled) {
            am.cancel(pi);
            Log.d(TAG, "Custom voice is enabled; cancelled reminder alarms.");
            return;
        }

        List<ReminderItem> list = loadReminders(context);
        ReminderItem nextItem = null;
        long minTriggerTime = Long.MAX_VALUE;

        for (ReminderItem item : list) {
            if (item.isEnabled()) {
                long trigger = item.getNextTriggerTimeMillis();
                if (trigger < minTriggerTime) {
                    minTriggerTime = trigger;
                    nextItem = item;
                }
            }
        }

        if (nextItem == null) {
            am.cancel(pi);
            Log.d(TAG, "No enabled reminders to schedule");
            return;
        }

        intent.putExtra(EXTRA_REMINDER_ID, nextItem.getId());
        pi = PendingIntent.getBroadcast(context, 8888, intent, flags);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Intent showIntent = new Intent(context, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(context, 8888, showIntent, flags);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(minTriggerTime, showPi), pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, minTriggerTime, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, minTriggerTime, pi);
            }
            Log.d(TAG, "Scheduled next reminder ID=" + nextItem.getId() + " at " + minTriggerTime);
        } catch (SecurityException se) {
            Log.e(TAG, "SecurityException scheduling exact reminder", se);
            try {
                am.set(AlarmManager.RTC_WAKEUP, minTriggerTime, pi);
            } catch (Exception e) {
                Log.e(TAG, "Fallback reminder schedule failed", e);
            }
        }
    }
}
