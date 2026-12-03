package com.smartthinh.timeannouncer;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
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
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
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
    public static final String EXTRA_REMINDER_ID = "reminder_id";

    private TextToSpeech tts;
    private boolean isTtsReady = false;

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

        // 2. Load settings and init TTS
        loadSettings();
        initTts();
        updateShakeSensorState();

        // 3. Keep partial wake lock for reliability
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TimeAnnouncer::WakeLock");
            try {
                wakeLock.acquire(24 * 60 * 60 * 1000L);
            } catch (Exception ignored) {}
        }

        // 4. Start 1-second check loop for foreground precision
        handler = new Handler(Looper.getMainLooper());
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
        new Thread(this::applyTtsSettings).start();

        if (intent != null && ACTION_ANNOUNCE_NOW.equals(intent.getAction())) {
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

    private void initTts() {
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

        try {
            if (enginePackage != null && !enginePackage.isEmpty()) {
                tts = new TextToSpeech(this, this, enginePackage);
            } else {
                tts = new TextToSpeech(this, this);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to instantiate TextToSpeech", e);
        }
    }

    private Locale getTargetLocale() {
        return new Locale(appLanguage);
    }

    private void applyTtsSettings() {
        if (!isTtsReady || tts == null) return;

        try {
            tts.setSpeechRate(speechRate);
            tts.setPitch(speechPitch);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                if (!voiceName.isEmpty()) {
                    Set<Voice> voices = tts.getVoices();
                    if (voices != null) {
                        for (Voice v : voices) {
                            if (v.getName().equals(voiceName)) {
                                tts.setVoice(v);
                                break;
                            }
                        }
                    }
                } else {
                    tts.setLanguage(getTargetLocale());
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
                tts.setAudioAttributes(aab.build());
            }

            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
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

        if (isVibrateEnabled) {
            vibrateAnnouncement();
        }

        if (!isPlaySoundEnabled || soundPath == null || soundPath.isEmpty()) {
            if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                return;
            }
            speakTimeTts(hour, minute);
            return;
        }

        stopCurrentPlayer();

        try {
            currentPlayer = new MediaPlayer();
            MainActivity.applyAudioAttributesToPlayer(currentPlayer, audioStreamIndex);

            if (isCustomSound) {
                currentPlayer.setDataSource(this, Uri.parse(soundPath));
            } else {
                AssetFileDescriptor afd = getAssets().openFd(soundPath);
                currentPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }

            float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));
            currentPlayer.setVolume(vol, vol);

            currentPlayer.setOnCompletionListener(mp -> {
                stopCurrentPlayer();
                if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                    return;
                }
                speakTimeTts(hour, minute);
            });

            currentPlayer.setOnErrorListener((mp, what, extra) -> {
                stopCurrentPlayer();
                if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                    return true;
                }
                speakTimeTts(hour, minute);
                return true;
            });

            currentPlayer.prepare();
            currentPlayer.start();

            handler.postDelayed(() -> {
                if (currentPlayer != null && currentPlayer.isPlaying()) {
                    stopCurrentPlayer();
                    if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                        return;
                    }
                    speakTimeTts(hour, minute);
                }
            }, 8000);

        } catch (Exception e) {
            stopCurrentPlayer();
            if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                return;
            }
            speakTimeTts(hour, minute);
        }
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
        if (isVibrateEnabled) {
            vibrateAnnouncement();
        }

        // Prioritize hourly reminder if one exists and is enabled for this time
        final ReminderItem reminder = (!isCustomVoiceEnabled) ? ReminderManagerHelper.getReminderForTime(this, hour, minute) : null;
        final boolean hasActiveReminder = (reminder != null && reminder.isEnabled());

        Runnable speakAction = () -> {
            if (hasActiveReminder) {
                speakReminderTts(reminder);
            } else {
                if (isCustomVoiceEnabled && playCustomVoiceAnnouncement(hour, minute)) {
                    return;
                }
                speakTimeTts(hour, minute);
            }
        };

        if (!isPlaySoundEnabled || soundPath == null || soundPath.isEmpty()) {
            speakAction.run();
            return;
        }

        stopCurrentPlayer();

        try {
            currentPlayer = new MediaPlayer();
            MainActivity.applyAudioAttributesToPlayer(currentPlayer, audioStreamIndex);

            if (isCustomSound) {
                currentPlayer.setDataSource(this, Uri.parse(soundPath));
            } else {
                AssetFileDescriptor afd = getAssets().openFd(soundPath);
                currentPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }

            float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));
            currentPlayer.setVolume(vol, vol);

            currentPlayer.setOnCompletionListener(mp -> {
                stopCurrentPlayer();
                speakAction.run();
            });

            currentPlayer.setOnErrorListener((mp, what, extra) -> {
                stopCurrentPlayer();
                speakAction.run();
                return true;
            });

            currentPlayer.prepare();
            currentPlayer.start();

            handler.postDelayed(() -> {
                if (currentPlayer != null && currentPlayer.isPlaying()) {
                    stopCurrentPlayer();
                    speakAction.run();
                }
            }, 8000);

        } catch (Exception e) {
            stopCurrentPlayer();
            speakAction.run();
        }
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

        if (isVibrateEnabled) {
            vibrateAnnouncement();
        }

        if (!isPlaySoundEnabled || soundPath == null || soundPath.isEmpty()) {
            speakReminderTts(reminder);
            return;
        }

        stopCurrentPlayer();

        try {
            currentPlayer = new MediaPlayer();
            MainActivity.applyAudioAttributesToPlayer(currentPlayer, audioStreamIndex);

            if (isCustomSound) {
                currentPlayer.setDataSource(this, Uri.parse(soundPath));
            } else {
                AssetFileDescriptor afd = getAssets().openFd(soundPath);
                currentPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            }

            float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));
            currentPlayer.setVolume(vol, vol);

            currentPlayer.setOnCompletionListener(mp -> {
                stopCurrentPlayer();
                speakReminderTts(reminder);
            });

            currentPlayer.setOnErrorListener((mp, what, extra) -> {
                stopCurrentPlayer();
                speakReminderTts(reminder);
                return true;
            });

            currentPlayer.prepare();
            currentPlayer.start();

            handler.postDelayed(() -> {
                if (currentPlayer != null && currentPlayer.isPlaying()) {
                    stopCurrentPlayer();
                    speakReminderTts(reminder);
                }
            }, 8000);

        } catch (Exception e) {
            stopCurrentPlayer();
            speakReminderTts(reminder);
        }
    }

    private void stopCurrentPlayer() {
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

            float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));

            if (minute == 0) {
                File exactFile = CustomVoiceManager.getHourlyAudioFile(packDir, hour);
                if (exactFile == null || !exactFile.exists()) {
                    return false;
                }

                currentPlayer = new MediaPlayer();
                MainActivity.applyAudioAttributesToPlayer(currentPlayer, audioStreamIndex);
                currentPlayer.setDataSource(exactFile.getAbsolutePath());
                currentPlayer.setVolume(vol, vol);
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

                player1.setVolume(vol, vol);
                player2.setVolume(vol, vol);

                player1.prepare();
                player2.prepare();

                currentPlayer = player1;
                nextPlayer = player2;

                try {
                    player1.setNextMediaPlayer(player2);
                    player1.setOnCompletionListener(mp -> {
                        try {
                            mp.release();
                        } catch (Exception ignored) {}
                        currentPlayer = player2;
                    });
                } catch (Exception e) {
                    player1.setOnCompletionListener(mp -> {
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
        speakReminderTtsWithRetry(reminder, 0);
    }

    private void speakReminderTtsWithRetry(ReminderItem reminder, int retryCount) {
        if (!isTtsReady || tts == null) {
            if (retryCount < 10 && handler != null) {
                handler.postDelayed(() -> speakReminderTtsWithRetry(reminder, retryCount + 1), 250);
            } else {
                ReminderReceiver.releaseWakeLock();
                TimeAnnouncementReceiver.releaseWakeLock();
            }
            return;
        }

        applyTtsSettings();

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

        String speech = fullSpeech.toString();
        int streamType = MainActivity.getStreamTypeFromIndex(audioStreamIndex);
        float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Bundle params = new Bundle();
                params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, streamType);
                params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol);
                tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params, "ReminderAnnouncement");
            } else {
                java.util.HashMap<String, String> params = new java.util.HashMap<>();
                params.put(TextToSpeech.Engine.KEY_PARAM_STREAM, String.valueOf(streamType));
                params.put(TextToSpeech.Engine.KEY_PARAM_VOLUME, String.valueOf(vol));
                tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params);
            }
        } catch (Exception e) {
            Log.e(TAG, "TTS speak failed for reminder", e);
            ReminderReceiver.releaseWakeLock();
            TimeAnnouncementReceiver.releaseWakeLock();
        }

        if (handler != null) {
            handler.postDelayed(() -> {
                ReminderReceiver.releaseWakeLock();
                TimeAnnouncementReceiver.releaseWakeLock();
            }, 15000);
        }
    }

    private void speakTimeTts(int hour, int minute) {
        speakTimeTtsWithRetry(hour, minute, 0);
    }

    private void speakTimeTtsWithRetry(int hour, int minute, int retryCount) {
        if (!isTtsReady || tts == null) {
            if (retryCount < 10 && handler != null) {
                handler.postDelayed(() -> speakTimeTtsWithRetry(hour, minute, retryCount + 1), 250);
            } else {
                TimeAnnouncementReceiver.releaseWakeLock();
            }
            return;
        }

        applyTtsSettings();

        String speech = getTimeSpeechText(hour, minute);

        int streamType = MainActivity.getStreamTypeFromIndex(audioStreamIndex);
        float vol = Math.max(0.0f, Math.min(1.0f, speechVolume / 100.0f));

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Bundle params = new Bundle();
                params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, streamType);
                params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol);
                tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params, "TimeAnnouncement");
            } else {
                java.util.HashMap<String, String> params = new java.util.HashMap<>();
                params.put(TextToSpeech.Engine.KEY_PARAM_STREAM, String.valueOf(streamType));
                params.put(TextToSpeech.Engine.KEY_PARAM_VOLUME, String.valueOf(vol));
                tts.speak(speech, TextToSpeech.QUEUE_FLUSH, params);
            }
        } catch (Exception e) {
            Log.e(TAG, "TTS speak failed", e);
            TimeAnnouncementReceiver.releaseWakeLock();
        }

        // Safety timeout to guarantee wake lock release if callback is missed
        if (handler != null) {
            handler.postDelayed(TimeAnnouncementReceiver::releaseWakeLock, 15000);
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            new Thread(() -> {
                try {
                    tts.setLanguage(getTargetLocale());
                    isTtsReady = true;
                    applyTtsSettings();
                } catch (Exception e) {
                    Log.e(TAG, "Error initializing TTS language", e);
                }
            }).start();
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
        stopCurrentPlayer();
        try {
            Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null) {
                vibrator.cancel();
            }
        } catch (Exception ignored) {}
        if (handler != null && checkTimeRunnable != null) {
            handler.removeCallbacks(checkTimeRunnable);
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
