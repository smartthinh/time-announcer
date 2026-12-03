package com.smartthinh.timeannouncer;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.UserManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.File;
import java.util.Calendar;
import java.util.Locale;
import java.util.Set;

public class TimeAnnouncementService extends Service implements TextToSpeech.OnInitListener {

    private static final String TAG = "TimeAnnouncerService";
    private static final String CHANNEL_ID = "TimeAnnouncerChannel";
    public static final String ACTION_ANNOUNCE_NOW = "com.smartthinh.timeannouncer.ACTION_ANNOUNCE_NOW";
    public static final String ACTION_TRIGGER_REMINDER = "com.smartthinh.timeannouncer.ACTION_TRIGGER_REMINDER";
    public static final String ACTION_REFRESH_TTS = "com.smartthinh.timeannouncer.ACTION_REFRESH_TTS";
    public static final String EXTRA_REMINDER_ID = "reminder_id";

    private TextToSpeech tts;
    private volatile boolean isTtsReady = false;
    private volatile boolean isTtsInitializing = false;
    private long ttsInitStartTime = 0;
    private boolean ttsInitializedWhileLocked = false;
    private int ttsInitRetryCount = 0;
    private Runnable ttsInitRetryRunnable;
    private BroadcastReceiver userUnlockReceiver;

    private boolean isAutoSpeakEnabled = false;
    private int interval = 60;
    private boolean[] hours = new boolean[24];
    private String enginePackage = "";
    private String voiceName = "";
    private float speechRate = 1.0f;
    private float speechPitch = 1.0f;
    private int speechVolume = 50;
    private int audioStreamIndex = 0;

    // Announcement sound and vibration configuration
    private boolean isPlaySoundEnabled = false;
    private boolean isCustomSound = false;
    private String soundPath = "";
    private boolean isVibrateEnabled = false;

    // Custom voice announcement configuration
    private boolean isCustomVoiceEnabled = false;
    private String activeCustomVoiceId = "";
    private MediaPlayer nextPlayer;

    // App language ("en" or "vi")
    private String appLanguage = "en";

    // Shake to speak configuration
    private boolean isShakeToSpeakEnabled = false;
    private int shakeSensitivity = 1;
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private SensorEventListener shakeEventListener;
    private long lastShakeTimestamp = 0;

    private MediaPlayer currentPlayer;
    private LoudnessEnhancer currentPlayerEnhancer;
    private LoudnessEnhancer nextPlayerEnhancer;
    private MediaPlayer chimePlayer;
    private LoudnessEnhancer chimePlayerEnhancer;
    private final MainActivity.TtsVolumeController ttsVolumeCtrl = new MainActivity.TtsVolumeController();
    private Runnable pendingSpeakRunnable;
    private Runnable chimeTimeoutRunnable;
    private Handler handler;
    private Runnable checkTimeRunnable;
    private int lastAnnouncedMinute = -1;
    private int lastAnnouncedHour = -1;
    private PowerManager.WakeLock wakeLock;
    private SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener;

    public static void startAnnouncerService(Context context) {
        Intent intent = new Intent(context, TimeAnnouncementService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to start TimeAnnouncementService", e);
        }
    }

    public static void refreshAfterBootOrUnlock(Context context) {
        Intent intent = new Intent(context, TimeAnnouncementService.class);
        intent.setAction(ACTION_REFRESH_TTS);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to refresh TimeAnnouncementService after boot/unlock", e);
        }
    }

    public static void stopAnnouncerService(Context context) {
        Intent intent = new Intent(context, TimeAnnouncementService.class);
        try {
            context.stopService(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to stop TimeAnnouncementService", e);
        }
    }

    public static void announceNow(Context context) {
        Intent intent = new Intent(context, TimeAnnouncementService.class);
        intent.setAction(ACTION_ANNOUNCE_NOW);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to send announceNow to TimeAnnouncementService", e);
        }
    }

    public static void announceReminder(Context context, long reminderId) {
        Intent intent = new Intent(context, TimeAnnouncementService.class);
        intent.setAction(ACTION_TRIGGER_REMINDER);
        intent.putExtra(EXTRA_REMINDER_ID, reminderId);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to send announceReminder to TimeAnnouncementService", e);
        }
    }

    public static long getNextAnnouncementTimeMillis(int interval, boolean[] hours) {
        if (interval <= 0) interval = 60;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        int currentMinute = cal.get(Calendar.MINUTE);
        int remainder = currentMinute % interval;
        int minutesToAdd = interval - remainder;
        cal.add(Calendar.MINUTE, minutesToAdd);

        for (int i = 0; i < 48 * 60 / interval; i++) {
            int h = cal.get(Calendar.HOUR_OF_DAY);
            if (hours == null || hours.length < 24 || hours[h]) {
                return cal.getTimeInMillis();
            }
            cal.add(Calendar.MINUTE, interval);
        }
        return cal.getTimeInMillis();
    }

    public static void scheduleNextAnnouncement(Context context) {
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(context);
        boolean autoSpeak = prefs.getBoolean("auto_speak", false);
        if (!autoSpeak) {
            cancelAnnouncement(context);
            return;
        }

        int interval = prefs.getInt("interval", 60);
        boolean[] hours = new boolean[24];
        for (int i = 0; i < 24; i++) {
            hours[i] = prefs.getBoolean("hour_" + i, true);
        }

        long nextTime = getNextAnnouncementTimeMillis(interval, hours);

        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(context, TimeAnnouncementReceiver.class);
        intent.setAction(TimeAnnouncementReceiver.ACTION_TRIGGER_ANNOUNCEMENT);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pi = PendingIntent.getBroadcast(context, 7777, intent, flags);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Intent showIntent = new Intent(context, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(context, 7777, showIntent, flags);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(nextTime, showPi), pi);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTime, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, nextTime, pi);
            }
            Log.d(TAG, "Scheduled next time announcement via AlarmManager at " + nextTime);
        } catch (SecurityException se) {
            Log.e(TAG, "SecurityException scheduling exact announcement alarm", se);
            try {
                am.set(AlarmManager.RTC_WAKEUP, nextTime, pi);
            } catch (Exception e) {
                Log.e(TAG, "Fallback announcement alarm failed", e);
            }
        }
    }

    public static void cancelAnnouncement(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(context, TimeAnnouncementReceiver.class);
        intent.setAction(TimeAnnouncementReceiver.ACTION_TRIGGER_ANNOUNCEMENT);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pi = PendingIntent.getBroadcast(context, 7777, intent, flags);
        am.cancel(pi);
        Log.d(TAG, "Cancelled time announcement alarm in AlarmManager");
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(newBase);
        String lang = prefs.getString("app_language", "en");
        super.attachBaseContext(MainActivity.updateLocaleContext(newBase, lang));
    }

    @Override
    public void onCreate() {
        super.onCreate();

        // 1. Immediately create channel and enter foreground (Android 8+ requires startForeground quickly)
        createNotificationChannel();
        Notification notification = buildForegroundNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1, notification);
        }

        // 2. Load settings, handler, and init TTS
        handler = new Handler(Looper.getMainLooper());
        loadSettings();
        initTts();
        updateShakeSensorState();

        // Listen for device unlock after Direct Boot so third-party TTS engines can bind cleanly
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            userUnlockReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (Intent.ACTION_USER_UNLOCKED.equals(intent.getAction())) {
                        if (!isTtsReady || tts == null || ttsInitializedWhileLocked) {
                            Log.d(TAG, "Device unlocked after boot; re-initializing TTS");
                            ttsInitRetryCount = 0;
                            initTts();
                        }
                    }
                }
            };
            try {
                IntentFilter unlockFilter = new IntentFilter(Intent.ACTION_USER_UNLOCKED);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(userUnlockReceiver, unlockFilter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    registerReceiver(userUnlockReceiver, unlockFilter);
                }
            } catch (Exception ignored) {}
        }

        // 3. Keep partial wake lock for reliability
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TimeAnnouncer::WakeLock");
            try {
                wakeLock.acquire(24 * 60 * 60 * 1000L);
            } catch (Exception ignored) {}
        }

        // 4. Start 1-second check loop for foreground precision
        checkTimeRunnable = new Runnable() {
            @Override
            public void run() {
                checkAndAnnounce();
                handler.postDelayed(this, 1000);
            }
        };
        handler.post(checkTimeRunnable);

        // 5. Ensure AlarmManager exact trigger is scheduled for deep sleep/doze mode
        scheduleNextAnnouncement(this);

        // 6. Register preferences listener to update settings immediately without service restart
        prefChangeListener = (prefs, key) -> {
            loadSettings();
            if ("tts_engine".equals(key) || "tts_voice".equals(key) || "speech_rate".equals(key) || "speech_pitch".equals(key) || "audio_stream_index".equals(key)) {
                new Thread(this::applyTtsSettings).start();
            }
            if ("interval".equals(key)) {
                scheduleNextAnnouncement(this);
            }
            if ("shake_to_speak".equals(key) || "shake_sensitivity".equals(key)) {
                updateShakeSensorState();
            }
        };
        try {
            MainActivity.getSafeSharedPreferences(this).registerOnSharedPreferenceChangeListener(prefChangeListener);
        } catch (Exception ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        loadSettings();
        if (wakeLock != null && !wakeLock.isHeld()) {
            try {
                wakeLock.acquire(24 * 60 * 60 * 1000L);
            } catch (Exception ignored) {}
        }

        String action = (intent != null) ? intent.getAction() : null;
        if (ACTION_REFRESH_TTS.equals(action) || (!isTtsReady && (!isTtsInitializing || System.currentTimeMillis() - ttsInitStartTime > 6000))) {
            ttsInitRetryCount = 0;
            initTts();
        } else {
            new Thread(this::applyTtsSettings).start();
        }

        if (ACTION_ANNOUNCE_NOW.equals(action)) {
            Calendar calendar = Calendar.getInstance();
            if (calendar.get(Calendar.SECOND) >= 55) {
                calendar.add(Calendar.SECOND, 10);
            }
            int hour = calendar.get(Calendar.HOUR_OF_DAY);
            int minute = calendar.get(Calendar.MINUTE);

            // Prioritize hourly reminder if one exists and is enabled for this time
            ReminderItem reminder = (!isCustomVoiceEnabled) ? ReminderManagerHelper.getReminderForTime(this, hour, minute) : null;
            if (reminder != null && reminder.isEnabled()) {
                performReminderAnnouncement(reminder);
                ReminderManagerHelper.scheduleNextReminder(this);
            } else if (isAutoSpeakEnabled && hours[hour]) {
                performAnnouncement(hour, minute);
            }
            scheduleNextAnnouncement(this);
        }

        if (intent != null && ACTION_TRIGGER_REMINDER.equals(intent.getAction())) {
            if (isCustomVoiceEnabled) {
                ReminderReceiver.releaseWakeLock();
                ReminderManagerHelper.scheduleNextReminder(this);
                return START_STICKY;
            }
            long reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1);
            ReminderItem reminder = null;
            if (reminderId != -1) {
                reminder = ReminderManagerHelper.getReminderById(this, reminderId);
            }
            if (reminder == null) {
                Calendar cal = Calendar.getInstance();
                if (cal.get(Calendar.SECOND) >= 55) {
                    cal.add(Calendar.SECOND, 10);
                }
                int h = cal.get(Calendar.HOUR_OF_DAY);
                int m = cal.get(Calendar.MINUTE);
                reminder = ReminderManagerHelper.getReminderForTime(this, h, m);
            }
            if (reminder != null && reminder.isEnabled()) {
                performReminderAnnouncement(reminder);
            } else {
                ReminderReceiver.releaseWakeLock();
            }
            ReminderManagerHelper.scheduleNextReminder(this);
        }

        return START_STICKY;
    }

    private void loadSettings() {
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(this);
        isAutoSpeakEnabled = prefs.getBoolean("auto_speak", false);
        interval = prefs.getInt("interval", 60);
        for (int i = 0; i < 24; i++) {
            hours[i] = prefs.getBoolean("hour_" + i, true);
        }
        String newEngine = prefs.getString("tts_engine", "");
        if (!newEngine.equals(enginePackage)) {
            enginePackage = newEngine;
            if (tts != null) {
                initTts();
            }
        }
        voiceName = prefs.getString("tts_voice", "");
        speechRate = prefs.getFloat("speech_rate", 1.0f);
        speechPitch = prefs.getFloat("speech_pitch", 1.0f);
        speechVolume = prefs.getInt("speech_volume", 50);
        audioStreamIndex = prefs.getInt("audio_stream_index", 0);

        isPlaySoundEnabled = prefs.getBoolean("play_sound", false);
        isCustomSound = prefs.getBoolean("sound_is_custom", false);
        soundPath = prefs.getString("sound_path", "sounds/bell.wav");
        isVibrateEnabled = prefs.getBoolean("announce_vibrate", false);

        isCustomVoiceEnabled = prefs.getBoolean("custom_voice_enabled", false);
        activeCustomVoiceId = prefs.getString("custom_voice_active_id", "");

        isShakeToSpeakEnabled = prefs.getBoolean("shake_to_speak", false);
        shakeSensitivity = prefs.getInt("shake_sensitivity", 1);

        appLanguage = prefs.getString("app_language", "en");
    }

    private boolean isDeviceUnlocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            UserManager um = (UserManager) getSystemService(Context.USER_SERVICE);
            return um == null || um.isUserUnlocked();
        }
        return true;
    }

    private synchronized void initTts() {
        if (handler != null && ttsInitRetryRunnable != null) {
            handler.removeCallbacks(ttsInitRetryRunnable);
            ttsInitRetryRunnable = null;
        }
        if (tts != null) {
            final TextToSpeech oldTts = tts;
            tts = null;
            new Thread(() -> {
                try {
                    oldTts.stop();
                    oldTts.shutdown();
                } catch (Exception ignored) {}
            }).start();
        }
        isTtsReady = false;
        isTtsInitializing = true;
        ttsInitStartTime = System.currentTimeMillis();
        ttsInitializedWhileLocked = !isDeviceUnlocked();

        try {
            if (enginePackage != null && !enginePackage.isEmpty()) {
                tts = new TextToSpeech(this, this, enginePackage);
            } else {
                tts = new TextToSpeech(this, this);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to instantiate TextToSpeech", e);
            isTtsInitializing = false;
            scheduleTtsReinit();
        }
    }

    private void scheduleTtsReinit() {
        if (handler == null || ttsInitRetryCount >= 5) return;
        final long[] delaysMs = {3000L, 6000L, 12000L, 20000L, 30000L};
        long delay = delaysMs[Math.min(ttsInitRetryCount, delaysMs.length - 1)];
        ttsInitRetryCount++;
        if (ttsInitRetryRunnable != null) {
            handler.removeCallbacks(ttsInitRetryRunnable);
        }
        ttsInitRetryRunnable = () -> {
            ttsInitRetryRunnable = null;
            if (!isTtsReady && !isTtsInitializing) {
                initTts();
            }
        };
        handler.postDelayed(ttsInitRetryRunnable, delay);
    }

    private Locale getTargetLocale() {
        return new Locale(appLanguage);
    }

    private void applyTtsSettings() {
        if (!isTtsReady || tts == null) return;
        applyTtsSettingsInternal(tts);
    }

    private void applyTtsSettingsInternal(TextToSpeech targetTts) {
        if (targetTts == null) return;

        try {
            targetTts.setSpeechRate(speechRate);
            targetTts.setPitch(speechPitch);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                if (!voiceName.isEmpty()) {
                    Set<Voice> voices = targetTts.getVoices();
                    if (voices != null) {
                        for (Voice v : voices) {
                            if (v.getName().equals(voiceName)) {
                                targetTts.setVoice(v);
                                break;
                            }
                        }
                    }
                } else {
                    targetTts.setLanguage(getTargetLocale());
                }

                int streamType = MainActivity.getStreamTypeFromIndex(audioStreamIndex);
                AudioAttributes.Builder aab = new AudioAttributes.Builder();
                switch (streamType) {
                    case AudioManager.STREAM_RING:
                        aab.setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                           .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                        break;
                    case AudioManager.STREAM_ALARM:
                        aab.setUsage(AudioAttributes.USAGE_ALARM)
                           .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                        break;
                    case AudioManager.STREAM_NOTIFICATION:
                        aab.setUsage(AudioAttributes.USAGE_NOTIFICATION)
                           .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                        break;
                    default:
                        if (Build.VERSION.SDK_INT >= 26 && streamType == AudioManager.STREAM_ACCESSIBILITY) {
                            aab.setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY);
                        } else {
                            aab.setUsage(AudioAttributes.USAGE_MEDIA);
                        }
                        aab.setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
                        break;
                }
                targetTts.setAudioAttributes(aab.build());
            }

            targetTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {}

                @Override
                public void onDone(String utteranceId) {
                    TimeAnnouncementReceiver.releaseWakeLock();
                    ReminderReceiver.releaseWakeLock();
                }

                @Override
                public void onError(String utteranceId) {
                    TimeAnnouncementReceiver.releaseWakeLock();
                    ReminderReceiver.releaseWakeLock();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Failed to apply TTS settings", e);
        }
    }

    private void checkAndAnnounce() {
        Calendar calendar = Calendar.getInstance();
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);
        int second = calendar.get(Calendar.SECOND);

        if (second <= 3 && (minute != lastAnnouncedMinute || hour != lastAnnouncedHour)) {
            // Check if there is an active reminder for this time (inactive when custom voice is enabled)
            ReminderItem reminder = isCustomVoiceEnabled ? null : ReminderManagerHelper.getReminderForTime(this, hour, minute);
            if (reminder != null && reminder.isEnabled()) {
                performReminderAnnouncement(reminder);
                ReminderManagerHelper.scheduleNextReminder(this);
                if (isAutoSpeakEnabled && hours[hour] && (minute % interval == 0)) {
                    scheduleNextAnnouncement(this);
                }
            } else if (isAutoSpeakEnabled && hours[hour] && (minute % interval == 0)) {
                performAnnouncement(hour, minute);
                scheduleNextAnnouncement(this);
            }
        }
    }

    private synchronized void performAnnouncement(int hour, int minute) {
        if (hour == lastAnnouncedHour && minute == lastAnnouncedMinute) {
            return;
        }

        // Prioritize hourly reminder if one exists and is enabled for this time
        ReminderItem reminder = (!isCustomVoiceEnabled) ? ReminderManagerHelper.getReminderForTime(this, hour, minute) : null;
        if (reminder != null && reminder.isEnabled()) {
            performReminderAnnouncement(reminder);
            return;
        }

        lastAnnouncedHour = hour;
        lastAnnouncedMinute = minute;

        executeAnnouncementWithSound(() -> {
            if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                return;
            }
            speakTimeTts(hour, minute);
        });
    }

    private float getShakeThreshold(int sensitivity) {
        switch (sensitivity) {
            case 0: return 3.3f; // Thấp (Low - cần lắc mạnh)
            case 2: return 2.1f; // Cao (High - lắc nhẹ)
            case 3: return 1.7f; // Rất cao (Very High - lắc rất nhẹ)
            case 1:
            default: return 2.6f; // Trung bình (Medium - khuyên dùng)
        }
    }

    private synchronized void updateShakeSensorState() {
        if (isShakeToSpeakEnabled) {
            registerShakeSensor();
        } else {
            unregisterShakeSensor();
        }
    }

    private void registerShakeSensor() {
        if (sensorManager == null) {
            sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        }
        if (sensorManager == null) return;
        if (accelerometer == null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        if (accelerometer == null) return;

        if (shakeEventListener == null) {
            shakeEventListener = new SensorEventListener() {
                @Override
                public void onSensorChanged(SensorEvent event) {
                    if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;

                    float x = event.values[0];
                    float y = event.values[1];
                    float z = event.values[2];

                    float gX = x / SensorManager.GRAVITY_EARTH;
                    float gY = y / SensorManager.GRAVITY_EARTH;
                    float gZ = z / SensorManager.GRAVITY_EARTH;

                    float gForce = (float) Math.sqrt(gX * gX + gY * gY + gZ * gZ);
                    float threshold = getShakeThreshold(shakeSensitivity);

                    if (gForce > threshold) {
                        long now = System.currentTimeMillis();
                        if (now - lastShakeTimestamp > 3000) {
                            lastShakeTimestamp = now;
                            onShakeDetected();
                        }
                    }
                }

                @Override
                public void onAccuracyChanged(Sensor sensor, int accuracy) {}
            };
            try {
                sensorManager.registerListener(shakeEventListener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
                Log.d(TAG, "Shake sensor registered with sensitivity: " + shakeSensitivity);
            } catch (Exception e) {
                Log.e(TAG, "Failed to register shake sensor", e);
            }
        }
    }

    private void unregisterShakeSensor() {
        if (sensorManager != null && shakeEventListener != null) {
            try {
                sensorManager.unregisterListener(shakeEventListener);
                Log.d(TAG, "Shake sensor unregistered");
            } catch (Exception ignored) {}
            shakeEventListener = null;
        }
    }

    private void onShakeDetected() {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    vibrator.vibrate(60);
                }
            }
        } catch (Exception ignored) {}

        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        performShakeAnnouncement(hour, minute);
    }

    private synchronized void performShakeAnnouncement(int hour, int minute) {
        // Prioritize hourly reminder if one exists and is enabled for this time
        final ReminderItem reminder = (!isCustomVoiceEnabled) ? ReminderManagerHelper.getReminderForTime(this, hour, minute) : null;
        final boolean hasActiveReminder = (reminder != null && reminder.isEnabled());

        executeAnnouncementWithSound(() -> {
            if (hasActiveReminder) {
                speakReminderTts(reminder);
            } else {
                if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                    return;
                }
                speakTimeTts(hour, minute);
            }
        });
    }

    private synchronized void performReminderAnnouncement(ReminderItem reminder) {
        if (reminder == null || isCustomVoiceEnabled) {
            ReminderReceiver.releaseWakeLock();
            TimeAnnouncementReceiver.releaseWakeLock();
            return;
        }
        int hour = reminder.getHour();
        int minute = reminder.getMinute();

        if (hour == lastAnnouncedHour && minute == lastAnnouncedMinute) {
            ReminderReceiver.releaseWakeLock();
            TimeAnnouncementReceiver.releaseWakeLock();
            return;
        }
        lastAnnouncedHour = hour;
        lastAnnouncedMinute = minute;

        executeAnnouncementWithSound(() -> speakReminderTts(reminder));
    }

    /**
     * Vibrates (if enabled) and plays the selected chime sound (if enabled) 500 ms before starting speech,
     * allowing the speech to overlap with the chime rather than waiting for the chime to finish.
     */
    private void executeAnnouncementWithSound(Runnable speakAction) {
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }

        if (isVibrateEnabled) {
            vibrateAnnouncement();
        }

        if (!isPlaySoundEnabled || soundPath == null || soundPath.isEmpty()) {
            speakAction.run();
            return;
        }

        stopChimePlayer();

        final MediaPlayer player = new MediaPlayer();
        chimePlayer = player;
        final boolean[] hasSpoken = {false};

        try {
            MainActivity.applyAudioAttributesToPlayer(player, audioStreamIndex);

            if (isCustomSound) {
                player.setDataSource(this, Uri.parse(soundPath));
            } else {
                AssetFileDescriptor afd = getAssets().openFd(soundPath);
                player.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }

            player.setOnCompletionListener(mp -> {
                if (chimePlayer == mp) {
                    stopChimePlayerOnly();
                }
            });

            player.setOnErrorListener((mp, what, extra) -> {
                if (chimePlayer == mp) {
                    stopChimePlayerOnly();
                    if (!hasSpoken[0]) {
                        hasSpoken[0] = true;
                        if (pendingSpeakRunnable != null) {
                            handler.removeCallbacks(pendingSpeakRunnable);
                            pendingSpeakRunnable = null;
                        }
                        speakAction.run();
                    }
                }
                return true;
            });

            player.setOnPreparedListener(mp -> {
                if (chimePlayer != mp) {
                    try {
                        mp.release();
                    } catch (Exception ignored) {}
                    return;
                }
                chimePlayerEnhancer = MainActivity.applyVolumeToPlayer(mp, speechVolume);
                mp.start();

                pendingSpeakRunnable = () -> {
                    pendingSpeakRunnable = null;
                    if (!hasSpoken[0]) {
                        hasSpoken[0] = true;
                        speakAction.run();
                    }
                };
                handler.postDelayed(pendingSpeakRunnable, 500);

                chimeTimeoutRunnable = () -> {
                    chimeTimeoutRunnable = null;
                    if (chimePlayer == mp) {
                        stopChimePlayerOnly();
                    }
                };
                handler.postDelayed(chimeTimeoutRunnable, 8000);
            });

            player.prepareAsync();

        } catch (Exception e) {
            if (chimePlayer == player) {
                stopChimePlayer();
            } else {
                try {
                    player.release();
                } catch (Exception ignored) {}
            }
            if (!hasSpoken[0]) {
                hasSpoken[0] = true;
                speakAction.run();
            }
        }
    }

    private void stopChimePlayerOnly() {
        if (handler != null && chimeTimeoutRunnable != null) {
            handler.removeCallbacks(chimeTimeoutRunnable);
            chimeTimeoutRunnable = null;
        }
        MainActivity.releaseLoudnessEnhancer(chimePlayerEnhancer);
        chimePlayerEnhancer = null;
        if (chimePlayer != null) {
            try {
                if (chimePlayer.isPlaying()) {
                    chimePlayer.stop();
                }
            } catch (Exception ignored) {}
            try {
                chimePlayer.release();
            } catch (Exception ignored) {}
            chimePlayer = null;
        }
    }

    private void stopChimePlayer() {
        if (handler != null && pendingSpeakRunnable != null) {
            handler.removeCallbacks(pendingSpeakRunnable);
            pendingSpeakRunnable = null;
        }
        stopChimePlayerOnly();
    }

    private void stopCurrentPlayer() {
        MainActivity.releaseLoudnessEnhancer(currentPlayerEnhancer);
        currentPlayerEnhancer = null;
        MainActivity.releaseLoudnessEnhancer(nextPlayerEnhancer);
        nextPlayerEnhancer = null;
        if (currentPlayer != null) {
            try {
                if (currentPlayer.isPlaying()) {
                    currentPlayer.stop();
                }
                currentPlayer.release();
            } catch (Exception ignored) {}
            currentPlayer = null;
        }
        if (nextPlayer != null) {
            try {
                if (nextPlayer.isPlaying()) {
                    nextPlayer.stop();
                }
                nextPlayer.release();
            } catch (Exception ignored) {}
            nextPlayer = null;
        }
    }

    private boolean playCustomVoiceAnnouncement(int hour, int minute) {
        try {
            if (activeCustomVoiceId == null || activeCustomVoiceId.isEmpty()) {
                return false;
            }

            File packDir = new File(CustomVoiceManager.getCustomVoicesDir(this), activeCustomVoiceId);
            if (!packDir.exists() || !packDir.isDirectory()) {
                return false;
            }

            stopCurrentPlayer();

            if (minute == 0) {
                File exactFile = CustomVoiceManager.getHourlyAudioFile(packDir, hour);
                if (exactFile == null || !exactFile.exists()) {
                    return false;
                }

                currentPlayer = new MediaPlayer();
                MainActivity.applyAudioAttributesToPlayer(currentPlayer, audioStreamIndex);
                currentPlayer.setDataSource(exactFile.getAbsolutePath());
                currentPlayer.setOnCompletionListener(mp -> {
                    stopCurrentPlayer();
                    TimeAnnouncementReceiver.releaseWakeLock();
                });
                currentPlayer.setOnErrorListener((mp, what, extra) -> {
                    stopCurrentPlayer();
                    TimeAnnouncementReceiver.releaseWakeLock();
                    return true;
                });
                currentPlayer.prepare();
                currentPlayerEnhancer = MainActivity.applyVolumeToPlayer(currentPlayer, speechVolume);
                currentPlayer.start();
                return true;

            } else {
                File hourFile = CustomVoiceManager.getHourAudioFile(packDir, hour);
                File minFile = CustomVoiceManager.getMinuteAudioFile(packDir, minute);

                if (hourFile == null || !hourFile.exists() || minFile == null || !minFile.exists()) {
                    return false;
                }

                MediaPlayer player1 = new MediaPlayer();
                MediaPlayer player2 = new MediaPlayer();

                MainActivity.applyAudioAttributesToPlayer(player1, audioStreamIndex);
                MainActivity.applyAudioAttributesToPlayer(player2, audioStreamIndex);

                player1.setDataSource(hourFile.getAbsolutePath());
                player2.setDataSource(minFile.getAbsolutePath());

                player1.prepare();
                player2.prepare();

                currentPlayer = player1;
                nextPlayer = player2;
                currentPlayerEnhancer = MainActivity.applyVolumeToPlayer(player1, speechVolume);
                nextPlayerEnhancer = MainActivity.applyVolumeToPlayer(player2, speechVolume);

                try {
                    player1.setNextMediaPlayer(player2);
                    player1.setOnCompletionListener(mp -> {
                        MainActivity.releaseLoudnessEnhancer(currentPlayerEnhancer);
                        currentPlayerEnhancer = nextPlayerEnhancer;
                        nextPlayerEnhancer = null;
                        try {
                            mp.release();
                        } catch (Exception ignored) {}
                        currentPlayer = player2;
                    });
                } catch (Exception e) {
                    player1.setOnCompletionListener(mp -> {
                        MainActivity.releaseLoudnessEnhancer(currentPlayerEnhancer);
                        currentPlayerEnhancer = nextPlayerEnhancer;
                        nextPlayerEnhancer = null;
                        try {
                            mp.release();
                        } catch (Exception ignored) {}
                        currentPlayer = player2;
                        if (nextPlayer != null) {
                            try {
                                nextPlayer.start();
                            } catch (Exception ex) {
                                stopCurrentPlayer();
                                TimeAnnouncementReceiver.releaseWakeLock();
                            }
                        }
                    });
                }

                player2.setOnCompletionListener(mp -> {
                    stopCurrentPlayer();
                    TimeAnnouncementReceiver.releaseWakeLock();
                });

                player1.setOnErrorListener((mp, what, extra) -> {
                    stopCurrentPlayer();
                    TimeAnnouncementReceiver.releaseWakeLock();
                    return true;
                });

                player2.setOnErrorListener((mp, what, extra) -> {
                    stopCurrentPlayer();
                    TimeAnnouncementReceiver.releaseWakeLock();
                    return true;
                });

                player1.start();
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error playing custom voice announcement", e);
            stopCurrentPlayer();
            return false;
        }
    }

    private void vibrateAnnouncement() {
        try {
            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 500, 250, 500};
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    int usage = AudioAttributes.USAGE_NOTIFICATION;
                    if (audioStreamIndex == 2) {
                        usage = AudioAttributes.USAGE_ALARM;
                    } else if (audioStreamIndex == 1) {
                        usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE;
                    }
                    AudioAttributes audioAttributes = new AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();
                    VibrationEffect effect = VibrationEffect.createWaveform(pattern, -1);
                    vibrator.vibrate(effect, audioAttributes);
                } else {
                    vibrator.vibrate(pattern, -1);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error vibrating for time announcement", e);
        }
    }

    public String getTimeSpeechText(int hour, int minute) {
        return MainActivity.formatTimeSpeech(this, hour, minute, appLanguage);
    }

    private void speakReminderTts(ReminderItem reminder) {
        int hour = reminder.getHour();
        int minute = reminder.getMinute();

        String timeSpeech = getTimeSpeechText(hour, minute);
        StringBuilder fullSpeech = new StringBuilder();

        String prefix = reminder.getPrefixMessage().trim();
        if (!prefix.isEmpty()) {
            fullSpeech.append(prefix);
            if (!prefix.endsWith(".") && !prefix.endsWith("!") && !prefix.endsWith("?")) {
                fullSpeech.append(". ");
            } else {
                fullSpeech.append(" ");
            }
        }

        fullSpeech.append(timeSpeech);

        String suffix = reminder.getSuffixMessage().trim();
        if (!suffix.isEmpty()) {
            if (!fullSpeech.toString().endsWith(".") && !fullSpeech.toString().endsWith("!") && !fullSpeech.toString().endsWith("?")) {
                fullSpeech.append(". ");
            } else {
                fullSpeech.append(" ");
            }
            fullSpeech.append(suffix);
        }

        speakTextWithRetry(fullSpeech.toString(), "ReminderAnnouncement", true, 0);
    }

    private void speakTimeTts(int hour, int minute) {
        String speech = getTimeSpeechText(hour, minute);
        speakTextWithRetry(speech, "TimeAnnouncement", false, 0);
    }

    /**
     * Speaks the given text via TTS, automatically re-initializing TTS if it is unready
     * or if the bound TTS engine died during sleep/reboot.
     */
    private void speakTextWithRetry(String speech, String utteranceId, boolean releaseReminderWakeLock, int retryCount) {
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }

        if (!isTtsReady || tts == null) {
            if (!isTtsInitializing || System.currentTimeMillis() - ttsInitStartTime > 6000) {
                initTts();
            }
            if (retryCount < 30) {
                handler.postDelayed(() -> speakTextWithRetry(speech, utteranceId, releaseReminderWakeLock, retryCount + 1), 400);
            } else {
                TimeAnnouncementReceiver.releaseWakeLock();
                if (releaseReminderWakeLock) {
                    ReminderReceiver.releaseWakeLock();
                }
            }
            return;
        }

        applyTtsSettings();

        int streamType = MainActivity.getStreamTypeFromIndex(audioStreamIndex);

        int speakResult = TextToSpeech.ERROR;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Bundle params = new Bundle();
                params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, streamType);
                ttsVolumeCtrl.applyToBundle(this, params, speechVolume);
                speakResult = tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params, utteranceId);
            } else {
                float vol = MainActivity.getNormalizedVolume(speechVolume);
                java.util.HashMap<String, String> params = new java.util.HashMap<>();
                params.put(TextToSpeech.Engine.KEY_PARAM_STREAM, String.valueOf(streamType));
                params.put(TextToSpeech.Engine.KEY_PARAM_VOLUME, String.valueOf(vol));
                speakResult = tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params);
            }
        } catch (Exception e) {
            Log.e(TAG, "TTS speak failed for " + utteranceId, e);
        }

        if (speakResult != TextToSpeech.SUCCESS) {
            Log.w(TAG, "tts.speak returned error (" + speakResult + "); re-initializing TTS");
            isTtsReady = false;
            initTts();
            if (retryCount < 20) {
                handler.postDelayed(() -> speakTextWithRetry(speech, utteranceId, releaseReminderWakeLock, retryCount + 1), 500);
                return;
            }
            TimeAnnouncementReceiver.releaseWakeLock();
            if (releaseReminderWakeLock) {
                ReminderReceiver.releaseWakeLock();
            }
            return;
        }

        // Safety timeout to guarantee wake lock release if callback is missed
        handler.postDelayed(() -> {
            TimeAnnouncementReceiver.releaseWakeLock();
            if (releaseReminderWakeLock) {
                ReminderReceiver.releaseWakeLock();
            }
        }, 15000);
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            final TextToSpeech activeTts = tts;
            new Thread(() -> {
                try {
                    if (activeTts != null && activeTts == tts) {
                        activeTts.setLanguage(getTargetLocale());
                        applyTtsSettingsInternal(activeTts);
                        isTtsReady = true;
                        isTtsInitializing = false;
                        ttsInitRetryCount = 0;
                    } else {
                        isTtsInitializing = false;
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error initializing TTS language", e);
                    isTtsReady = false;
                    isTtsInitializing = false;
                    scheduleTtsReinit();
                }
            }).start();
        } else {
            Log.w(TAG, "TTS onInit failed with status: " + status);
            isTtsReady = false;
            isTtsInitializing = false;
            scheduleTtsReinit();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.notification_channel_desc));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildForegroundNotification() {
        Intent notifyIntent = new Intent(this, MainActivity.class);
        notifyIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            piFlags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notifyIntent, piFlags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        SharedPreferences prefs = MainActivity.getSafeSharedPreferences(this);
        if (prefs.getBoolean("auto_speak", false)) {
            scheduleNextAnnouncement(this);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterShakeSensor();
        if (prefChangeListener != null) {
            try {
                MainActivity.getSafeSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(prefChangeListener);
            } catch (Exception ignored) {}
        }
        if (userUnlockReceiver != null) {
            try {
                unregisterReceiver(userUnlockReceiver);
            } catch (Exception ignored) {}
            userUnlockReceiver = null;
        }
        stopCurrentPlayer();
        stopChimePlayer();
        ttsVolumeCtrl.release();
        try {
            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null) {
                vibrator.cancel();
            }
        } catch (Exception ignored) {}
        if (handler != null) {
            if (checkTimeRunnable != null) {
                handler.removeCallbacks(checkTimeRunnable);
            }
            if (ttsInitRetryRunnable != null) {
                handler.removeCallbacks(ttsInitRetryRunnable);
            }
        }
        if (tts != null) {
            final TextToSpeech ttsToShutdown = tts;
            tts = null;
            new Thread(() -> {
                try {
                    ttsToShutdown.stop();
                    ttsToShutdown.shutdown();
                } catch (Exception ignored) {}
            }).start();
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            try {
                wakeLock.release();
            } catch (Exception ignored) {}
        }
        TimeAnnouncementReceiver.releaseWakeLock();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
