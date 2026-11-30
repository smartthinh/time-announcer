package com.smartthinh.timeannouncer;

import android.content.Context;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Calendar;
import java.util.Locale;

public class ReminderItem {

    private long id;
    private int hour; // 0 - 23 (internal 24h format)
    private int minute; // 0, 5, 10, ... 55
    private String prefixMessage;
    private String suffixMessage;
    private boolean enabled;

    public ReminderItem() {
        this.id = System.currentTimeMillis();
        Calendar now = Calendar.getInstance();
        this.hour = now.get(Calendar.HOUR_OF_DAY);
        this.minute = now.get(Calendar.MINUTE);
        this.prefixMessage = "";
        this.suffixMessage = "";
        this.enabled = true;
    }

    public ReminderItem(long id, int hour, int minute, String prefixMessage, String suffixMessage, boolean enabled) {
        this.id = id;
        this.hour = hour;
        this.minute = minute;
        this.prefixMessage = prefixMessage != null ? prefixMessage : "";
        this.suffixMessage = suffixMessage != null ? suffixMessage : "";
        this.enabled = enabled;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public int getHour() { return hour; }
    public void setHour(int hour) { this.hour = Math.max(0, Math.min(23, hour)); }

    public int getMinute() { return minute; }
    public void setMinute(int minute) { this.minute = Math.max(0, Math.min(59, minute)); }

    public String getPrefixMessage() { return prefixMessage != null ? prefixMessage : ""; }
    public void setPrefixMessage(String prefixMessage) { this.prefixMessage = prefixMessage != null ? prefixMessage : ""; }

    public String getSuffixMessage() { return suffixMessage != null ? suffixMessage : ""; }
    public void setSuffixMessage(String suffixMessage) { this.suffixMessage = suffixMessage != null ? suffixMessage : ""; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getFormattedTime(Context context) {
        if (context != null && !MainActivity.is24HourMode(context)) {
            int h = hour % 12;
            if (h == 0) h = 12;
            String amPm = (hour < 12) ? "AM" : "PM";
            return String.format(Locale.US, "%02d:%02d %s", h, minute, amPm);
        }
        return getFormattedTime();
    }

    public String getFormattedTime() {
        return String.format(Locale.US, "%02d:%02d", hour, minute);
    }

    public long getNextTriggerTimeMillis() {
        Calendar target = Calendar.getInstance();
        target.set(Calendar.HOUR_OF_DAY, hour);
        target.set(Calendar.MINUTE, minute);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);
        if (target.getTimeInMillis() <= System.currentTimeMillis()) {
            target.add(Calendar.DAY_OF_YEAR, 1);
        }
        return target.getTimeInMillis();
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("hour", hour);
            obj.put("minute", minute);
            obj.put("prefixMessage", prefixMessage);
            obj.put("suffixMessage", suffixMessage);
            obj.put("enabled", enabled);
        } catch (JSONException ignored) {}
        return obj;
    }

    public static ReminderItem fromJson(JSONObject obj) {
        ReminderItem item = new ReminderItem();
        item.setId(obj.optLong("id", System.currentTimeMillis()));
        item.setHour(obj.optInt("hour", 0));
        item.setMinute(obj.optInt("minute", 0));
        item.setPrefixMessage(obj.optString("prefixMessage", ""));
        item.setSuffixMessage(obj.optString("suffixMessage", ""));
        item.setEnabled(obj.optBoolean("enabled", true));
        return item;
    }
}
