package com.smartthinh.timeannouncer;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.Cursor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.audiofx.LoudnessEnhancer;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Log;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String TAG = "MainActivity";
    public static final String PREFS_NAME = "TimeAnnouncerPrefs";
    private static final int REQUEST_CODE_PICK_AUDIO = 202;
    private static final int REQUEST_CODE_PICK_ALARM_AUDIO = 203;
    private static final int REQUEST_CODE_PICK_ZIP = 204;

    private CheckBox chkAutoSpeak;
    private Button btnInterval;
    private Button btnHours;
    private Button btnTtsSettings;

    // Checkbox and button for announcement sound and vibration
    private CheckBox chkPlaySound;
    private Button btnSelectSound;
    private CheckBox chkAnnounceVibrate;
    private boolean isAnnounceVibrate = false;

    // Custom voice announcement
    private CheckBox chkCustomVoice;
    private Button btnCustomVoice;
    private boolean isCustomVoiceEnabled = false;
    private String activeCustomVoiceId = "";
    private AlertDialog currentCustomVoiceDialog;
    private MediaPlayer previewVoicePlayer1;
    private MediaPlayer previewVoicePlayer2;

    // Shake to speak
    private CheckBox chkShakeToSpeak;
    private Button btnShakeSensitivity;
    private boolean isShakeToSpeakEnabled = false;
    private int selectedShakeSensitivity = 1; // Default: Medium (Trung bình)

    // Alarm button
    private Button btnAlarmList;
    private AlarmItem currentEditingAlarm;
    private Button currentAlarmRingtoneBtnRef;
    private MediaPlayer alarmPreviewPlayer;

    // Timer feature
    private static final int REQUEST_CODE_PICK_TIMER_AUDIO = 205;
    private Button btnTimerList;
    private Button btnReminderList;
    private TimerItem currentEditingTimer;
    private Button currentTimerSoundBtnRef;
    private AlertDialog currentTimerCtrlDialog;
    private AlertDialog currentTimerListDialog;
    private long currentCtrlTimerId = -1;
    private TextView txtCurrentTimerCountdown;
    private TextView txtCurrentTimerStatus;
    private Button btnCurrentTimerAction;
    private BroadcastReceiver timerTickReceiver;
    private Handler timerUiHandler;
    private Runnable timerUiRunnable;

    // Update button and download thread
    private Button btnCheckUpdate;
    private Thread downloadThread;
    private volatile boolean isDownloadCancelled = false;

    // Time format feature
    public static final String PREF_TIME_FORMAT = "time_format";
    public static final String TIME_FORMAT_SYSTEM = "system";
    public static final String TIME_FORMAT_12H = "12h";
    public static final String TIME_FORMAT_24H = "24h";

    private Button btnTimeFormat;
    private String selectedTimeFormat = TIME_FORMAT_SYSTEM;

    // Language and About buttons
    private Button btnLanguage;
    private Button btnAbout;

    private int selectedInterval = 60; // Default 60 minutes
    private boolean[] selectedHours = new boolean[24]; // 24 hours (0 -> 23)

    private final int[] intervals = {5, 10, 15, 20, 30, 60};

    private int selectedStreamIndex = 0; // Default: Media stream

    // TTS Configuration
    private String selectedEngine = "";
    private String selectedVoiceName = "";
    private float speechRate = 1.0f;
    private float speechPitch = 1.0f;
    private int speechVolume = 50; // Default 50%

    // Announcement Sound Configuration
    private boolean isPlaySoundEnabled = false;
    private boolean isCustomSound = false;
    private String selectedSoundPath = "sounds/bell.wav";
    private String selectedSoundName = "bell";

    // Current app language ("en" or "vi")
    private String currentLanguage = "en";

    private TextToSpeech previewTts;
    private boolean isPreviewTtsReady = false;
    private final TtsVolumeController previewTtsVolumeCtrl = new TtsVolumeController();
    private MediaPlayer previewPlayer;
    private LoudnessEnhancer previewPlayerEnhancer;
    private LoudnessEnhancer previewVoiceEnhancer1;
    private LoudnessEnhancer previewVoiceEnhancer2;
    private final ExecutorService bgExecutor = Executors.newSingleThreadExecutor();
    private volatile Set<Voice> cachedVoices = null;
    private boolean pendingExactAlarmPrompt = false;
    private boolean pendingFullScreenPrompt = false;

    public static Context updateLocaleContext(Context context, String langCode) {
        Locale locale = new Locale(langCode);
        Locale.setDefault(locale);
        Configuration config = new Configuration(context.getResources().getConfiguration());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocale(locale);
            return context.createConfigurationContext(config);
        } else {
            config.locale = locale;
            context.getResources().updateConfiguration(config, context.getResources().getDisplayMetrics());
            return context;
        }
    }

    private static volatile boolean sMigrated = false;

    public static SharedPreferences getSafeSharedPreferences(Context context) {
        Context storageContext = context;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            storageContext = context.createDeviceProtectedStorageContext();
            if (!sMigrated) {
                try {
                    storageContext.moveSharedPreferencesFrom(context, PREFS_NAME);
                } catch (Exception ignored) {}
                sMigrated = true;
            }
        }
        return storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        SharedPreferences prefs = getSafeSharedPreferences(newBase);
        String lang = prefs.getString("app_language", null);
        if (lang == null) {
            // First time opening the app: check system language
            Locale sysLocale;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                sysLocale = Resources.getSystem().getConfiguration().getLocales().get(0);
            } else {
                sysLocale = Resources.getSystem().getConfiguration().locale;
            }
            String sysLang = (sysLocale != null) ? sysLocale.getLanguage() : "en";
            if ("vi".equalsIgnoreCase(sysLang)) {
                lang = "vi";
            } else {
                lang = "en"; // English or other languages default to English
            }
            prefs.edit().putString("app_language", lang).apply();
        }
        super.attachBaseContext(updateLocaleContext(newBase, lang));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Apply saved locale to resources
        SharedPreferences prefs = getSafeSharedPreferences(this);
        currentLanguage = prefs.getString("app_language", "en");
        Locale locale = new Locale(currentLanguage);
        Locale.setDefault(locale);
        Configuration config = getResources().getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocale(locale);
        } else {
            config.locale = locale;
        }
        getResources().updateConfiguration(config, getResources().getDisplayMetrics());

        setContentView(R.layout.activity_main);

        chkAutoSpeak = findViewById(R.id.chkAutoSpeak);
        btnInterval = findViewById(R.id.btnInterval);
        btnHours = findViewById(R.id.btnHours);
        btnTtsSettings = findViewById(R.id.btnTtsSettings);
        chkPlaySound = findViewById(R.id.chkPlaySound);
        btnSelectSound = findViewById(R.id.btnSelectSound);
        chkAnnounceVibrate = findViewById(R.id.chkAnnounceVibrate);
        chkCustomVoice = findViewById(R.id.chkCustomVoice);
        btnCustomVoice = findViewById(R.id.btnCustomVoice);
        chkShakeToSpeak = findViewById(R.id.chkShakeToSpeak);
        btnShakeSensitivity = findViewById(R.id.btnShakeSensitivity);
        btnAlarmList = findViewById(R.id.btnAlarmList);
        btnTimerList = findViewById(R.id.btnTimerList);
        btnReminderList = findViewById(R.id.btnReminderList);
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate);
        btnTimeFormat = findViewById(R.id.btnTimeFormat);
        btnLanguage = findViewById(R.id.btnLanguage);
        btnAbout = findViewById(R.id.btnAbout);

        for (int i = 0; i < 24; i++) {
            selectedHours[i] = true;
        }

        loadPreferences();
        initPreviewTts(selectedEngine, null);
        updateUIState(chkAutoSpeak.isChecked());
        updateAlarmListButtonVisibility();
        checkAndRequestInitialPermissions();

        // Ensure service and alarm schedules are active if enabled
        if (chkAutoSpeak.isChecked() || isShakeToSpeakEnabled) {
            bgExecutor.execute(this::syncAnnouncerServiceState);
        }

        // Checkbox "Auto speak time"
        chkAutoSpeak.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateUIState(isChecked);
            savePreferences();

            if (isChecked) {
                requestNotificationPermission();
                requestBatteryOptimizationExemption();
            }
            bgExecutor.execute(this::syncAnnouncerServiceState);
        });

        // Checkbox "Shake to speak time"
        chkShakeToSpeak.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isShakeToSpeakEnabled = isChecked;
            btnShakeSensitivity.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            updateUIState(chkAutoSpeak.isChecked());
            savePreferences();

            if (isChecked) {
                requestNotificationPermission();
                requestBatteryOptimizationExemption();
            }
            bgExecutor.execute(this::syncAnnouncerServiceState);
        });

        btnShakeSensitivity.setOnClickListener(v -> showShakeSensitivityDialog());

        // Button "Announcement interval"
        btnInterval.setOnClickListener(v -> showIntervalDialog());

        // Button "Hours to announce"
        btnHours.setOnClickListener(v -> showHoursDialog());

        // Button "TTS engine settings"
        btnTtsSettings.setOnClickListener(v -> showTtsSettingsDialog());

        // Checkbox "Play sound with announcement"
        chkPlaySound.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isPlaySoundEnabled = isChecked;
            btnSelectSound.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            savePreferences();
        });

        // Button "Select sound"
        btnSelectSound.setOnClickListener(v -> showSoundSelectionDialog());

        // Checkbox "Vibrate with announcement"
        chkAnnounceVibrate.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isAnnounceVibrate = isChecked;
            savePreferences();
        });

        // Checkbox "Use custom voice announcement"
        chkCustomVoice.setOnCheckedChangeListener((buttonView, isChecked) -> {
            isCustomVoiceEnabled = isChecked;
            btnCustomVoice.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            savePreferences();
            bgExecutor.execute(() -> ReminderManagerHelper.scheduleNextReminder(MainActivity.this));
        });

        // Button "Custom voice announcement"
        btnCustomVoice.setOnClickListener(v -> showCustomVoiceDialog());

        // Button "Set alarm"
        btnAlarmList.setOnClickListener(v -> {
            checkExactAlarmPermission();
            showAlarmListDialog();
        });

        // Button "Timer"
        btnTimerList.setOnClickListener(v -> {
            checkExactAlarmPermission();
            TimerItem finishedTimer = TimerManagerHelper.getFinishedTimer(MainActivity.this);
            if (finishedTimer != null) {
                Intent alertIntent = new Intent(MainActivity.this, TimerAlertActivity.class);
                alertIntent.putExtra(TimerService.EXTRA_TIMER_ID, finishedTimer.getId());
                alertIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(alertIntent);
                return;
            }
            TimerItem runningTimer = TimerManagerHelper.getActiveRunningTimer(MainActivity.this);
            if (runningTimer != null) {
                showTimerControllerDialog(runningTimer);
            } else {
                showTimerListDialog();
            }
        });

        // Button "Hourly reminders"
        btnReminderList.setOnClickListener(v -> {
            checkExactAlarmPermission();
            showReminderListDialog();
        });

        // Receiver for timer countdown ticks and status updates
        timerTickReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (TimerService.ACTION_TIMER_TICK.equals(intent.getAction())) {
                    int state = intent.getIntExtra("state", -1);
                    long tId = intent.getLongExtra(TimerService.EXTRA_TIMER_ID, -1);
                    if (state == TimerItem.STATE_FINISHED && tId != -1) {
                        if (currentTimerCtrlDialog != null && currentTimerCtrlDialog.isShowing()) {
                            currentTimerCtrlDialog.dismiss();
                        }
                        if (currentTimerListDialog != null && currentTimerListDialog.isShowing()) {
                            currentTimerListDialog.dismiss();
                        }
                        Intent alertIntent = new Intent(MainActivity.this, TimerAlertActivity.class);
                        alertIntent.putExtra(TimerService.EXTRA_TIMER_ID, tId);
                        alertIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(alertIntent);
                        return;
                    }
                    updateTimerControllerDialogIfOpen();
                }
            }
        };
        IntentFilter timerFilter = new IntentFilter(TimerService.ACTION_TIMER_TICK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(timerTickReceiver, timerFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(timerTickReceiver, timerFilter);
        }

        // Button "Check for updates"
        btnCheckUpdate.setOnClickListener(v -> checkForUpdates(true));

        // Automatically check for updates in background on app launch
        checkForUpdates(false);

        // Button "Time format"
        btnTimeFormat.setOnClickListener(v -> showTimeFormatDialog());

        // Button "Language" (above About button)
        btnLanguage.setOnClickListener(v -> showLanguageDialog());

        // Button "About"
        btnAbout.setOnClickListener(v -> showAboutDialog());

        // Check if opened from timer status bar notification
        handleOpenTimerIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenTimerIntent(intent);
    }

    private void handleOpenTimerIntent(Intent intent) {
        if (intent != null && intent.hasExtra("open_timer_id")) {
            long timerId = intent.getLongExtra("open_timer_id", -1);
            if (timerId != -1) {
                TimerItem timer = TimerManagerHelper.getTimerById(this, timerId);
                if (timer != null) {
                    if (timer.getState() == TimerItem.STATE_FINISHED) {
                        Intent alertIntent = new Intent(this, TimerAlertActivity.class);
                        alertIntent.putExtra(TimerService.EXTRA_TIMER_ID, timerId);
                        alertIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(alertIntent);
                    } else {
                        showTimerControllerDialog(timer);
                    }
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAlarmListButtonVisibility();
        ReminderManagerHelper.scheduleNextReminder(this);
        if ((chkAutoSpeak != null && chkAutoSpeak.isChecked()) || isShakeToSpeakEnabled) {
            bgExecutor.execute(this::syncAnnouncerServiceState);
        }
        if (pendingExactAlarmPrompt) {
            pendingExactAlarmPrompt = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (am != null && !am.canScheduleExactAlarms()) {
                    checkExactAlarmPermission();
                    return;
                }
            }
        }
        if (pendingFullScreenPrompt) {
            pendingFullScreenPrompt = false;
            checkFullScreenIntentPermission();
        }
    }

    private void updateUIState(boolean isEnabled) {
        int autoSpeakVisibility = isEnabled ? View.VISIBLE : View.GONE;
        btnInterval.setVisibility(autoSpeakVisibility);
        btnHours.setVisibility(autoSpeakVisibility);

        chkPlaySound.setVisibility(View.VISIBLE);
        chkAnnounceVibrate.setVisibility(View.VISIBLE);
        chkCustomVoice.setVisibility(View.VISIBLE);
        btnTtsSettings.setVisibility(View.VISIBLE);
        btnReminderList.setVisibility(View.VISIBLE);

        btnInterval.setText(getString(R.string.btn_interval_prefix, selectedInterval));
        btnHours.setText(getString(R.string.btn_hours_prefix, countSelectedHours()));

        btnSelectSound.setVisibility(isPlaySoundEnabled ? View.VISIBLE : View.GONE);
        btnSelectSound.setText(getString(R.string.btn_select_sound_prefix, selectedSoundName));

        btnCustomVoice.setVisibility(isCustomVoiceEnabled ? View.VISIBLE : View.GONE);
        btnShakeSensitivity.setVisibility(isShakeToSpeakEnabled ? View.VISIBLE : View.GONE);

        updateTimeFormatButtonText();
    }

    private int countSelectedHours() {
        int count = 0;
        for (boolean b : selectedHours) {
            if (b) count++;
        }
        return count;
    }

    private void requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                } catch (Exception e) {
                    try {
                        Intent fallback = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                        startActivity(fallback);
                    } catch (Exception ignored) {}
                }
            }
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void checkAndRequestInitialPermissions() {
        SharedPreferences prefs = getSafeSharedPreferences(this);
        boolean requested = prefs.getBoolean("initial_permissions_requested", false);
        if (!requested) {
            prefs.edit().putBoolean("initial_permissions_requested", true).apply();
            requestRequiredPermissions();
        }
    }

    private void requestRequiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
                return;
            }
        }
        requestBatteryAndAlarmPermissions();
    }

    private void requestBatteryAndAlarmPermissions() {
        boolean batteryPrompted = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                batteryPrompted = true;
            }
        }
        if (batteryPrompted) {
            pendingExactAlarmPrompt = true;
            pendingFullScreenPrompt = true;
            requestBatteryOptimizationExemption();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                pendingFullScreenPrompt = true;
                checkExactAlarmPermission();
                return;
            }
        }
        checkFullScreenIntentPermission();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101) {
            requestBatteryAndAlarmPermissions();
        }
    }

    private void showIntervalDialog() {
        int currentIndex = 5;
        String[] intervalLabels = new String[intervals.length];
        for (int i = 0; i < intervals.length; i++) {
            if ("vi".equals(currentLanguage)) {
                intervalLabels[i] = intervals[i] + " phút";
            } else {
                intervalLabels[i] = intervals[i] + " minutes";
            }
            if (intervals[i] == selectedInterval) {
                currentIndex = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_interval_title))
                .setSingleChoiceItems(intervalLabels, currentIndex, (dialog, which) -> {
                    selectedInterval = intervals[which];
                    btnInterval.setText(getString(R.string.btn_interval_prefix, selectedInterval));
                    savePreferences();
                    restartServiceIfRunning();
                    dialog.dismiss();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void showHoursDialog() {
        String[] hoursArray = new String[24];
        for (int i = 0; i < 24; i++) {
            if ("vi".equals(currentLanguage)) {
                hoursArray[i] = String.format(Locale.US, "%02d:00 (%d giờ)", i, i);
            } else {
                hoursArray[i] = String.format(Locale.US, "%02d:00 (%d h)", i, i);
            }
        }

        boolean[] tempSelected = selectedHours.clone();

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_hours_title))
                .setMultiChoiceItems(hoursArray, tempSelected, (dialog, which, isChecked) -> {
                    tempSelected[which] = isChecked;
                })
                .setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
                    System.arraycopy(tempSelected, 0, selectedHours, 0, 24);
                    btnHours.setText(getString(R.string.btn_hours_prefix, countSelectedHours()));
                    savePreferences();
                    restartServiceIfRunning();
                    Toast.makeText(this, getString(R.string.toast_hours_saved), Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(getString(R.string.btn_select_all), (dialog, which) -> {
                    for (int i = 0; i < 24; i++) selectedHours[i] = true;
                    btnHours.setText(getString(R.string.btn_hours_prefix, 24));
                    savePreferences();
                    restartServiceIfRunning();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private List<SoundItem> getBuiltInSounds() {
        List<SoundItem> list = new ArrayList<>();
        try {
            String[] files = getAssets().list("sounds");
            if (files != null) {
                for (String f : files) {
                    String nameWithoutExt = f;
                    int dotIndex = f.lastIndexOf('.');
                    if (dotIndex > 0) {
                        nameWithoutExt = f.substring(0, dotIndex);
                    }
                    list.add(new SoundItem(nameWithoutExt, "sounds/" + f, true));
                }
            }
        } catch (Exception ignored) {}
        Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return list;
    }

    private void showSoundSelectionDialog() {
        List<SoundItem> soundList = getBuiltInSounds();

        if (isCustomSound && !selectedSoundPath.isEmpty()) {
            soundList.add(0, new SoundItem(selectedSoundName + " (" + getString(R.string.btn_select_sound_prefix, "").replace(": ", "").trim() + ")", selectedSoundPath, false));
        }

        String[] soundNames = new String[soundList.size()];
        int selectedIndex = 0;

        for (int i = 0; i < soundList.size(); i++) {
            soundNames[i] = soundList.get(i).name;
            if (soundList.get(i).path.equals(selectedSoundPath)) {
                selectedIndex = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_sound_title))
                .setSingleChoiceItems(soundNames, selectedIndex, (dialog, which) -> {
                    SoundItem item = soundList.get(which);
                    selectedSoundPath = item.path;
                    selectedSoundName = item.name.split(" \\(")[0];
                    isCustomSound = !item.isAsset;
                    playPreviewSound(item);
                })
                .setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
                    stopPreviewSound();
                    btnSelectSound.setText(getString(R.string.btn_select_sound_prefix, selectedSoundName));
                    savePreferences();
                })
                .setNeutralButton(getString(R.string.btn_select_storage), (dialog, which) -> {
                    stopPreviewSound();
                    openStorageFilePicker();
                })
                .setNegativeButton(getString(R.string.btn_cancel), (dialog, which) -> stopPreviewSound())
                .setOnDismissListener(dialog -> stopPreviewSound())
                .show();
    }

    private void openStorageFilePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");
            startActivityForResult(intent, REQUEST_CODE_PICK_AUDIO);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("audio/*");
                startActivityForResult(fallback, REQUEST_CODE_PICK_AUDIO);
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_PICK_AUDIO && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);
                } catch (Exception ignored) {}

                String fileName = getFileNameFromUri(uri);
                selectedSoundPath = uri.toString();
                selectedSoundName = fileName;
                isCustomSound = true;

                btnSelectSound.setText(getString(R.string.btn_select_sound_prefix, selectedSoundName));
                savePreferences();
                restartServiceIfRunning();

                playPreviewSound(new SoundItem(selectedSoundName, selectedSoundPath, false));
            }
        } else if (requestCode == REQUEST_CODE_PICK_ALARM_AUDIO && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);
                } catch (Exception ignored) {}

                String fileName = getFileNameFromUri(uri);
                if (fileName == null || fileName.isEmpty()) {
                    fileName = "Audio";
                }
                if (currentEditingAlarm != null) {
                    currentEditingAlarm.setRingtoneUri(uri.toString());
                    currentEditingAlarm.setRingtoneTitle(fileName);
                }
                if (currentAlarmRingtoneBtnRef != null) {
                    currentAlarmRingtoneBtnRef.setText(getString(R.string.alarm_btn_ringtone, fileName));
                }
            }
        } else if (requestCode == REQUEST_CODE_PICK_ZIP && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);
                } catch (Exception ignored) {}

                String fileName = getFileNameFromUri(uri);
                importVoicePackZip(uri, fileName);
            }
        } else if (requestCode == REQUEST_CODE_PICK_TIMER_AUDIO && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                try {
                    final int takeFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);
                } catch (Exception ignored) {}

                String fileName = getFileNameFromUri(uri);
                if (fileName == null || fileName.isEmpty()) {
                    fileName = "Audio";
                }
                if (currentEditingTimer != null) {
                    currentEditingTimer.setSoundPath(uri.toString());
                    currentEditingTimer.setSoundName(fileName);
                    currentEditingTimer.setCustomSound(true);
                }
                if (currentTimerSoundBtnRef != null) {
                    currentTimerSoundBtnRef.setText(getString(R.string.btn_timer_select_sound, fileName));
                }
                stopPreviewSound();
            }
        }
    }

    private String getFileNameFromUri(Uri uri) {
        String result = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) {
                        result = cursor.getString(nameIndex);
                    }
                }
            } catch (Exception ignored) {}
        }
        if (result == null) {
            result = uri.getLastPathSegment();
        }
        if (result != null) {
            int lastDot = result.lastIndexOf('.');
            if (lastDot > 0) {
                result = result.substring(0, lastDot);
            }
        } else {
            result = "External audio";
        }
        return result;
    }

    private void playPreviewSound(SoundItem item) {
        stopPreviewSound();
        try {
            previewPlayer = new MediaPlayer();
            applyAudioAttributesToPlayer(previewPlayer, selectedStreamIndex);

            if (item.isAsset) {
                AssetFileDescriptor afd = getAssets().openFd(item.path);
                previewPlayer.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } else {
                previewPlayer.setDataSource(this, Uri.parse(item.path));
            }
            previewPlayer.setOnPreparedListener(mp -> {
                previewPlayerEnhancer = applyVolumeToPlayer(mp, speechVolume);
                mp.start();
            });
            previewPlayer.prepareAsync();
        } catch (Exception ignored) {
            stopPreviewSound();
        }
    }

    private void stopPreviewSound() {
        releaseLoudnessEnhancer(previewPlayerEnhancer);
        previewPlayerEnhancer = null;
        if (previewPlayer != null) {
            try {
                previewPlayer.stop();
                previewPlayer.release();
            } catch (Exception ignored) {}
            previewPlayer = null;
        }
    }

    private void showCustomVoiceDialog() {
        stopVoicePreview();
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_custom_voice, null);
        Button btnImport = dialogView.findViewById(R.id.btnImportVoicePack);
        btnImport.setOnClickListener(v -> pickZipFile());

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_custom_voice_title))
                .setView(dialogView)
                .setPositiveButton(getString(R.string.btn_close), (dialog, which) -> stopVoicePreview());

        currentCustomVoiceDialog = builder.create();
        currentCustomVoiceDialog.setOnDismissListener(dialog -> stopVoicePreview());
        currentCustomVoiceDialog.show();

        populateVoicePackList(currentCustomVoiceDialog);
    }

    private void pickZipFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        String[] mimeTypes = {"application/zip", "application/x-zip-compressed", "application/octet-stream"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        try {
            startActivityForResult(intent, REQUEST_CODE_PICK_ZIP);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.setType("*/*");
            startActivityForResult(fallback, REQUEST_CODE_PICK_ZIP);
        }
    }

    private void importVoicePackZip(Uri uri, String fileName) {
        Toast.makeText(this, getString(R.string.toast_processing_voice_pack), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                CustomVoiceManager.VoicePack pack = CustomVoiceManager.importZip(MainActivity.this, uri, fileName);
                runOnUiThread(() -> {
                    activeCustomVoiceId = pack.id;
                    savePreferences();
                    restartServiceIfRunning();
                    Toast.makeText(MainActivity.this, getString(R.string.voice_pack_imported, pack.name), Toast.LENGTH_SHORT).show();
                    if (currentCustomVoiceDialog != null && currentCustomVoiceDialog.isShowing()) {
                        populateVoicePackList(currentCustomVoiceDialog);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error importing voice pack zip", e);
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, getString(R.string.voice_pack_invalid), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void populateVoicePackList(Dialog dialog) {
        if (dialog == null) return;
        LinearLayout llVoicePacks = dialog.findViewById(R.id.llVoicePacks);
        TextView tvEmpty = dialog.findViewById(R.id.tvEmptyPacks);
        if (llVoicePacks == null) return;

        llVoicePacks.removeAllViews();
        bgExecutor.execute(() -> {
            List<CustomVoiceManager.VoicePack> packs = CustomVoiceManager.getInstalledPacks(MainActivity.this);
            runOnUiThread(() -> {
                if (dialog == null || !dialog.isShowing()) return;

                if (packs.isEmpty()) {
                    if (tvEmpty != null) {
                        llVoicePacks.addView(tvEmpty);
                        tvEmpty.setVisibility(View.VISIBLE);
                    }
                    return;
                }

                boolean foundActive = false;
                for (CustomVoiceManager.VoicePack p : packs) {
                    if (p.id.equals(activeCustomVoiceId)) {
                        foundActive = true;
                        break;
                    }
                }
                if (!foundActive && !packs.isEmpty()) {
                    activeCustomVoiceId = packs.get(0).id;
                    savePreferences();
                    restartServiceIfRunning();
                }

                for (CustomVoiceManager.VoicePack pack : packs) {
                    View itemView = LayoutInflater.from(MainActivity.this).inflate(R.layout.dialog_custom_voice_item, llVoicePacks, false);
                    CheckBox chkItem = itemView.findViewById(R.id.chkVoicePack);
                    Button btnPreview = itemView.findViewById(R.id.btnPreviewVoice);
                    Button btnDelete = itemView.findViewById(R.id.btnDeleteVoice);

                    chkItem.setText(pack.name);
                    chkItem.setChecked(pack.id.equals(activeCustomVoiceId));

                    chkItem.setOnClickListener(v -> {
                        activeCustomVoiceId = pack.id;
                        savePreferences();
                        Toast.makeText(MainActivity.this, getString(R.string.voice_pack_selected, pack.name), Toast.LENGTH_SHORT).show();
                        for (int i = 0; i < llVoicePacks.getChildCount(); i++) {
                            View child = llVoicePacks.getChildAt(i);
                            CheckBox cb = child.findViewById(R.id.chkVoicePack);
                            if (cb != null) {
                                cb.setChecked(cb == chkItem);
                            }
                        }
                    });

                    btnPreview.setOnClickListener(v -> playCustomVoicePreview(pack));

                    btnDelete.setOnClickListener(v -> {
                        new AlertDialog.Builder(MainActivity.this)
                                .setMessage(getString(R.string.dialog_confirm_delete_voice))
                                .setPositiveButton(getString(R.string.btn_ok), (d, w) -> {
                                    stopVoicePreview();
                                    bgExecutor.execute(() -> {
                                        CustomVoiceManager.deletePack(MainActivity.this, pack.id);
                                        runOnUiThread(() -> {
                                            if (pack.id.equals(activeCustomVoiceId)) {
                                                activeCustomVoiceId = "";
                                                savePreferences();
                                                restartServiceIfRunning();
                                            }
                                            populateVoicePackList(dialog);
                                        });
                                    });
                                })
                                .setNegativeButton(getString(R.string.btn_cancel), null)
                                .show();
                    });

                    llVoicePacks.addView(itemView);
                }
            });
        });
    }

    private void playCustomVoicePreview(CustomVoiceManager.VoicePack pack) {
        stopVoicePreview();
        if (pack == null || pack.directory == null) return;

        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        final int currentVolume = speechVolume;

        bgExecutor.execute(() -> {
            try {
                if (minute == 0) {
                    File file = CustomVoiceManager.getHourlyAudioFile(pack.directory, hour);
                    if (file == null || !file.exists()) {
                        runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.toast_voice_hourly_missing), Toast.LENGTH_SHORT).show());
                        return;
                    }
                    previewVoicePlayer1 = new MediaPlayer();
                    applyAudioAttributesToPlayer(previewVoicePlayer1, selectedStreamIndex);
                    previewVoicePlayer1.setDataSource(file.getAbsolutePath());
                    previewVoicePlayer1.setOnCompletionListener(mp -> stopVoicePreview());
                    previewVoicePlayer1.prepare();
                    previewVoiceEnhancer1 = applyVolumeToPlayer(previewVoicePlayer1, currentVolume);
                    previewVoicePlayer1.start();
                } else {
                    File hourFile = CustomVoiceManager.getHourAudioFile(pack.directory, hour);
                    File minFile = CustomVoiceManager.getMinuteAudioFile(pack.directory, minute);
                    if (hourFile == null || !hourFile.exists() || minFile == null || !minFile.exists()) {
                        runOnUiThread(() -> Toast.makeText(MainActivity.this, getString(R.string.toast_voice_files_missing), Toast.LENGTH_SHORT).show());
                        return;
                    }

                    previewVoicePlayer1 = new MediaPlayer();
                    previewVoicePlayer2 = new MediaPlayer();

                    applyAudioAttributesToPlayer(previewVoicePlayer1, selectedStreamIndex);
                    applyAudioAttributesToPlayer(previewVoicePlayer2, selectedStreamIndex);

                    previewVoicePlayer1.setDataSource(hourFile.getAbsolutePath());
                    previewVoicePlayer2.setDataSource(minFile.getAbsolutePath());

                    previewVoicePlayer1.prepare();
                    previewVoicePlayer2.prepare();

                    previewVoiceEnhancer1 = applyVolumeToPlayer(previewVoicePlayer1, currentVolume);
                    previewVoiceEnhancer2 = applyVolumeToPlayer(previewVoicePlayer2, currentVolume);

                    try {
                        previewVoicePlayer1.setNextMediaPlayer(previewVoicePlayer2);
                        previewVoicePlayer1.setOnCompletionListener(mp -> {
                            releaseLoudnessEnhancer(previewVoiceEnhancer1);
                            previewVoiceEnhancer1 = null;
                            try { mp.release(); } catch (Exception ignored) {}
                            previewVoicePlayer1 = null;
                        });
                    } catch (Exception e) {
                        previewVoicePlayer1.setOnCompletionListener(mp -> {
                            releaseLoudnessEnhancer(previewVoiceEnhancer1);
                            previewVoiceEnhancer1 = null;
                            try { mp.release(); } catch (Exception ignored) {}
                            previewVoicePlayer1 = null;
                            if (previewVoicePlayer2 != null) {
                                try { previewVoicePlayer2.start(); } catch (Exception ignored) {}
                            }
                        });
                    }

                    previewVoicePlayer2.setOnCompletionListener(mp -> stopVoicePreview());
                    previewVoicePlayer1.start();
                }
            } catch (Exception e) {
                Log.e(TAG, "Error playing custom voice preview", e);
                stopVoicePreview();
            }
        });
    }

    private void stopVoicePreview() {
        releaseLoudnessEnhancer(previewVoiceEnhancer1);
        previewVoiceEnhancer1 = null;
        releaseLoudnessEnhancer(previewVoiceEnhancer2);
        previewVoiceEnhancer2 = null;
        if (previewVoicePlayer1 != null) {
            try {
                if (previewVoicePlayer1.isPlaying()) {
                    previewVoicePlayer1.stop();
                }
                previewVoicePlayer1.release();
            } catch (Exception ignored) {}
            previewVoicePlayer1 = null;
        }
        if (previewVoicePlayer2 != null) {
            try {
                if (previewVoicePlayer2.isPlaying()) {
                    previewVoicePlayer2.stop();
                }
                previewVoicePlayer2.release();
            } catch (Exception ignored) {}
            previewVoicePlayer2 = null;
        }
    }

    public static void applyAudioAttributesToPlayer(MediaPlayer mp, int streamIndex) {
        int streamType = getStreamTypeFromIndex(streamIndex);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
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
            mp.setAudioAttributes(aab.build());
        } else {
            mp.setAudioStreamType(streamType);
        }
    }

    private String getStreamName(int index) {
        switch (index) {
            case 1: return getString(R.string.stream_ring);
            case 2: return getString(R.string.stream_alarm);
            case 3: return getString(R.string.stream_accessibility);
            case 4: return getString(R.string.stream_notification);
            case 0:
            default:
                return getString(R.string.stream_media);
        }
    }

    private void showTtsSettingsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.dialog_tts_title));

        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_tts_settings, null);
        builder.setView(dialogView);

        Button btnSelectEngine = dialogView.findViewById(R.id.btnSelectEngine);
        Button btnSelectVoice = dialogView.findViewById(R.id.btnSelectVoice);
        TextView tvSpeedLabel = dialogView.findViewById(R.id.tvSpeedLabel);
        SeekBar sbSpeed = dialogView.findViewById(R.id.sbSpeed);
        TextView tvPitchLabel = dialogView.findViewById(R.id.tvPitchLabel);
        SeekBar sbPitch = dialogView.findViewById(R.id.sbPitch);
        TextView tvVolumeLabel = dialogView.findViewById(R.id.tvVolumeLabel);
        SeekBar sbVolume = dialogView.findViewById(R.id.sbVolume);
        Button btnAudioStream = dialogView.findViewById(R.id.btnAudioStream);
        Button btnTestVoice = dialogView.findViewById(R.id.btnTestVoice);

        updateEngineButtonText(btnSelectEngine);
        updateVoiceButtonText(btnSelectVoice);
        btnAudioStream.setText(getString(R.string.btn_select_stream_prefix, getStreamName(selectedStreamIndex)));

        btnSelectEngine.setOnClickListener(v -> showEngineSelectionDialog(btnSelectEngine, btnSelectVoice));
        btnSelectVoice.setOnClickListener(v -> showVoiceSelectionDialog(btnSelectVoice));

        int speedProgress = Math.max(0, Math.min(45, (int) Math.round((speechRate - 0.5f) * 10f)));
        sbSpeed.setMax(45);
        sbSpeed.setProgress(speedProgress);
        tvSpeedLabel.setText(getString(R.string.label_speed));
        sbSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speechRate = Math.round((0.5f + (progress * 0.1f)) * 10f) / 10f;
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        int pitchProgress = (int) Math.round((speechPitch - 0.5f) * 10);
        sbPitch.setMax(20);
        sbPitch.setProgress(Math.max(0, Math.min(20, pitchProgress)));
        tvPitchLabel.setText(getString(R.string.label_pitch));
        sbPitch.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speechPitch = 0.5f + (progress * 0.1f);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        sbVolume.setMax(100);
        sbVolume.setProgress(speechVolume);
        tvVolumeLabel.setText(getString(R.string.label_volume));
        sbVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speechVolume = progress;
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        btnAudioStream.setOnClickListener(v -> showAudioStreamDialog(btnAudioStream));
        btnTestVoice.setOnClickListener(v -> speakSample(getCurrentTimeSpeechText()));

        builder.setPositiveButton(getString(R.string.btn_save), (dialog, which) -> {
            savePreferences();
            restartServiceIfRunning();
            Toast.makeText(this, getString(R.string.toast_tts_saved), Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton(getString(R.string.btn_close), null);
        builder.show();
    }

    private void updateEngineButtonText(Button btn) {
        if (selectedEngine.isEmpty()) {
            btn.setText(getString(R.string.tts_engine_default));
        } else {
            btn.setText(getString(R.string.tts_engine_prefix, selectedEngine));
        }
    }

    private void updateVoiceButtonText(Button btn) {
        if (selectedVoiceName.isEmpty()) {
            btn.setText(getString(R.string.tts_voice_default));
        } else {
            btn.setText(getString(R.string.tts_voice_prefix, selectedVoiceName));
        }
    }

    private void showEngineSelectionDialog(Button btnEngine, Button btnVoice) {
        Toast.makeText(this, getString(R.string.toast_tts_loading), Toast.LENGTH_SHORT).show();
        bgExecutor.execute(() -> {
            PackageManager pm = getPackageManager();
            Intent ttsIntent = new Intent("android.intent.action.TTS_SERVICE");
            List<ResolveInfo> resolveInfos = pm.queryIntentServices(ttsIntent, PackageManager.MATCH_ALL);

            Map<String, String> engineMap = new HashMap<>();
            if (resolveInfos != null) {
                for (ResolveInfo ri : resolveInfos) {
                    if (ri.serviceInfo != null) {
                        String pkg = ri.serviceInfo.packageName;
                        String label = ri.loadLabel(pm).toString();
                        engineMap.put(pkg, label);
                    }
                }
            }

            if (previewTts != null) {
                try {
                    List<TextToSpeech.EngineInfo> sdkEngines = previewTts.getEngines();
                    if (sdkEngines != null) {
                        for (TextToSpeech.EngineInfo ei : sdkEngines) {
                            if (!engineMap.containsKey(ei.name)) {
                                engineMap.put(ei.name, ei.label);
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            runOnUiThread(() -> {
                if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
                    return;
                }
                if (engineMap.isEmpty()) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_no_engines), Toast.LENGTH_SHORT).show();
                    return;
                }

                List<String> pkgList = new ArrayList<>(engineMap.keySet());
                Collections.sort(pkgList);

                String[] displayItems = new String[pkgList.size()];
                int selectedIndex = 0;
                for (int i = 0; i < pkgList.size(); i++) {
                    String pkg = pkgList.get(i);
                    String label = engineMap.get(pkg);
                    displayItems[i] = label + " (" + pkg + ")";
                    if (pkg.equals(selectedEngine)) {
                        selectedIndex = i;
                    }
                }

                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(getString(R.string.dialog_engine_title))
                        .setSingleChoiceItems(displayItems, selectedIndex, (dialog, which) -> {
                            selectedEngine = pkgList.get(which);
                            selectedVoiceName = "";
                            cachedVoices = null;
                            updateEngineButtonText(btnEngine);
                            updateVoiceButtonText(btnVoice);
                            initPreviewTts(selectedEngine, () -> updateVoiceButtonText(btnVoice));
                            dialog.dismiss();
                        })
                        .setNegativeButton(getString(R.string.btn_cancel), null)
                        .show();
            });
        });
    }

    private Locale getCurrentSystemLocale() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return getResources().getConfiguration().getLocales().get(0);
        } else {
            return getResources().getConfiguration().locale;
        }
    }

    private void showVoiceSelectionDialog(Button btnVoice) {
        if (previewTts == null || !isPreviewTtsReady) {
            Toast.makeText(this, getString(R.string.toast_tts_loading), Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            Toast.makeText(this, getString(R.string.toast_requires_lollipop), Toast.LENGTH_SHORT).show();
            return;
        }

        Locale systemLocale = getCurrentSystemLocale();
        String systemLang = systemLocale.getLanguage();

        if (cachedVoices != null && !cachedVoices.isEmpty()) {
            displayVoiceSelectionDialog(btnVoice, cachedVoices, systemLocale, systemLang);
            return;
        }

        Toast.makeText(this, getString(R.string.toast_tts_loading), Toast.LENGTH_SHORT).show();
        bgExecutor.execute(() -> {
            Set<Voice> allVoices = null;
            try {
                if (previewTts != null) {
                    allVoices = previewTts.getVoices();
                    cachedVoices = allVoices;
                }
            } catch (Exception e) {
                Log.e(TAG, "Error querying voices", e);
            }
            final Set<Voice> finalVoices = allVoices;
            runOnUiThread(() -> {
                if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
                    return;
                }
                displayVoiceSelectionDialog(btnVoice, finalVoices, systemLocale, systemLang);
            });
        });
    }

    private void displayVoiceSelectionDialog(Button btnVoice, Set<Voice> allVoices, Locale systemLocale, String systemLang) {
        if (allVoices == null || allVoices.isEmpty()) {
            Toast.makeText(this, getString(R.string.toast_no_custom_voices), Toast.LENGTH_SHORT).show();
            return;
        }

        List<Voice> matchedVoices = new ArrayList<>();
        for (Voice v : allVoices) {
            if (v.getLocale() != null && v.getLocale().getLanguage().equalsIgnoreCase(systemLang)) {
                matchedVoices.add(v);
            }
        }

        if (matchedVoices.isEmpty()) {
            String msg = getString(R.string.toast_no_voices_for_lang, systemLocale.getDisplayLanguage());
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            return;
        }

        Collections.sort(matchedVoices, (v1, v2) -> v1.getName().compareToIgnoreCase(v2.getName()));

        String[] voiceItems = new String[matchedVoices.size() + 1];
        voiceItems[0] = getString(R.string.tts_voice_auto_label);
        int selectedIndex = 0;

        for (int i = 0; i < matchedVoices.size(); i++) {
            Voice v = matchedVoices.get(i);
            voiceItems[i + 1] = v.getName();
            if (v.getName().equals(selectedVoiceName)) {
                selectedIndex = i + 1;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_voice_title, systemLocale.getDisplayLanguage()))
                .setSingleChoiceItems(voiceItems, selectedIndex, (dialog, which) -> {
                    if (which == 0) {
                        selectedVoiceName = "";
                    } else {
                        selectedVoiceName = matchedVoices.get(which - 1).getName();
                    }
                    updateVoiceButtonText(btnVoice);
                    dialog.dismiss();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void showAudioStreamDialog(Button btnAudioStream) {
        String[] streamNames = {
                getString(R.string.stream_media),
                getString(R.string.stream_ring),
                getString(R.string.stream_alarm),
                getString(R.string.stream_accessibility),
                getString(R.string.stream_notification)
        };

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_stream_title))
                .setSingleChoiceItems(streamNames, selectedStreamIndex, (dialog, which) -> {
                    selectedStreamIndex = which;
                    btnAudioStream.setText(getString(R.string.btn_select_stream_prefix, streamNames[selectedStreamIndex]));
                    dialog.dismiss();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void speakSample(String text) {
        if (previewTts == null || !isPreviewTtsReady) {
            Toast.makeText(this, getString(R.string.toast_tts_loading), Toast.LENGTH_SHORT).show();
            return;
        }

        final float currentRate = speechRate;
        final float currentPitch = speechPitch;
        final int currentStreamIndex = selectedStreamIndex;
        final int currentVolume = speechVolume;
        final String voiceName = selectedVoiceName;
        final Locale systemLocale = getCurrentSystemLocale();

        bgExecutor.execute(() -> {
            try {
                if (previewTts == null || !isPreviewTtsReady) return;

                previewTts.setSpeechRate(currentRate);
                previewTts.setPitch(currentPitch);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    if (!voiceName.isEmpty()) {
                        Set<Voice> voices = cachedVoices;
                        if (voices == null) {
                            try {
                                voices = previewTts.getVoices();
                                cachedVoices = voices;
                            } catch (Exception ignored) {}
                        }
                        if (voices != null) {
                            for (Voice v : voices) {
                                if (v.getName().equals(voiceName)) {
                                    previewTts.setVoice(v);
                                    break;
                                }
                            }
                        }
                    } else {
                        previewTts.setLanguage(systemLocale);
                    }

                    int streamType = getStreamTypeFromIndex(currentStreamIndex);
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
                    previewTts.setAudioAttributes(aab.build());

                    Bundle params = new Bundle();
                    params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, streamType);
                    previewTtsVolumeCtrl.applyToBundle(MainActivity.this, params, currentVolume);

                    previewTts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "PreviewSample");
                } else {
                    previewTts.speak(text, TextToSpeech.QUEUE_FLUSH, null);
                }
            } catch (Exception e) {
                Log.e(TAG, "Error in speakSample", e);
            }
        });
    }

    /**
     * Maps slider progress (0..100, default 50) so that 50% equals 100% of the chosen audio stream
     * (1.0f), 0..49 scales linearly from 0.0f..1.0f, and 51..100 remains 1.0f with audio boost.
     */
    public static float getNormalizedVolume(int speechVolume) {
        if (speechVolume <= 50) {
            return Math.max(0.0f, Math.min(1.0f, speechVolume / 50.0f));
        }
        return 1.0f;
    }

    /**
     * Returns LoudnessEnhancer target gain in millibels when speechVolume > 50 (up to +1500 mB = +15 dB).
     */
    public static int getBoostGainMb(int speechVolume) {
        if (speechVolume <= 50) {
            return 0;
        }
        float boostRatio = Math.min(1.0f, (speechVolume - 50) / 50.0f);
        return Math.round(boostRatio * 1500f);
    }

    public static LoudnessEnhancer applyVolumeToPlayer(MediaPlayer player, int speechVolume) {
        if (player == null) return null;
        float vol = getNormalizedVolume(speechVolume);
        try {
            player.setVolume(vol, vol);
        } catch (Exception ignored) {}

        int boostGainMb = getBoostGainMb(speechVolume);
        if (boostGainMb > 0) {
            try {
                int sessionId = player.getAudioSessionId();
                if (sessionId > 0) {
                    LoudnessEnhancer enhancer = new LoudnessEnhancer(sessionId);
                    enhancer.setTargetGain(boostGainMb);
                    enhancer.setEnabled(true);
                    return enhancer;
                }
            } catch (Exception e) {
                Log.w(TAG, "LoudnessEnhancer not supported on MediaPlayer", e);
            }
        }
        return null;
    }

    public static void releaseLoudnessEnhancer(LoudnessEnhancer enhancer) {
        if (enhancer != null) {
            try {
                enhancer.setEnabled(false);
            } catch (Exception ignored) {}
            try {
                enhancer.release();
            } catch (Exception ignored) {}
        }
    }

    /**
     * Manages a dedicated audio session ID and LoudnessEnhancer for TextToSpeech amplification above 50%.
     */
    public static class TtsVolumeController {
        private int audioSessionId = 0;
        private LoudnessEnhancer loudnessEnhancer = null;

        public synchronized void applyToBundle(Context context, Bundle params, int speechVolume) {
            float vol = getNormalizedVolume(speechVolume);
            params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol);

            int boostGainMb = getBoostGainMb(speechVolume);
            if (boostGainMb > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                if (audioSessionId <= 0 && context != null) {
                    AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
                    if (am != null) {
                        int generated = am.generateAudioSessionId();
                        if (generated > 0) {
                            audioSessionId = generated;
                        }
                    }
                }
                if (audioSessionId > 0) {
                    params.putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, audioSessionId);
                    try {
                        if (loudnessEnhancer == null) {
                            loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
                        }
                        loudnessEnhancer.setTargetGain(boostGainMb);
                        loudnessEnhancer.setEnabled(true);
                    } catch (Exception e) {
                        Log.w(TAG, "LoudnessEnhancer not supported on TTS session", e);
                        releaseEnhancerOnly();
                    }
                }
            } else {
                releaseEnhancerOnly();
            }
        }

        private void releaseEnhancerOnly() {
            if (loudnessEnhancer != null) {
                releaseLoudnessEnhancer(loudnessEnhancer);
                loudnessEnhancer = null;
            }
        }

        public synchronized void release() {
            releaseEnhancerOnly();
            audioSessionId = 0;
        }
    }

    public static int getStreamTypeFromIndex(int index) {
        switch (index) {
            case 1:
                return AudioManager.STREAM_RING;
            case 2:
                return AudioManager.STREAM_ALARM;
            case 3:
                return (Build.VERSION.SDK_INT >= 26) ? AudioManager.STREAM_ACCESSIBILITY : AudioManager.STREAM_MUSIC;
            case 4:
                return AudioManager.STREAM_NOTIFICATION;
            case 0:
            default:
                return AudioManager.STREAM_MUSIC;
        }
    }

    private void initPreviewTts(String enginePackage, Runnable onReady) {
        isPreviewTtsReady = false;
        cachedVoices = null;

        bgExecutor.execute(() -> {
            if (previewTts != null) {
                try {
                    previewTts.stop();
                    previewTts.shutdown();
                } catch (Exception ignored) {}
                previewTts = null;
            }

            runOnUiThread(() -> {
                if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
                    return;
                }
                TextToSpeech.OnInitListener listener = status -> {
                    if (status == TextToSpeech.SUCCESS) {
                        try {
                            previewTts.setLanguage(getCurrentSystemLocale());
                        } catch (Exception ignored) {}
                        isPreviewTtsReady = true;

                        bgExecutor.execute(() -> {
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && previewTts != null) {
                                    cachedVoices = previewTts.getVoices();
                                }
                            } catch (Exception ignored) {}
                        });

                        if (onReady != null) {
                            runOnUiThread(onReady);
                        }
                    }
                };

                try {
                    if (enginePackage != null && !enginePackage.isEmpty()) {
                        previewTts = new TextToSpeech(MainActivity.this, listener, enginePackage);
                    } else {
                        previewTts = new TextToSpeech(MainActivity.this, listener);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Failed to instantiate preview TextToSpeech", e);
                }
            });
        });
    }

    public static boolean is24HourMode(Context context) {
        if (context instanceof MainActivity) {
            String fmt = ((MainActivity) context).selectedTimeFormat;
            if (TIME_FORMAT_12H.equals(fmt)) return false;
            if (TIME_FORMAT_24H.equals(fmt)) return true;
        }
        SharedPreferences prefs = getSafeSharedPreferences(context);
        String format = prefs.getString(PREF_TIME_FORMAT, TIME_FORMAT_SYSTEM);
        if (TIME_FORMAT_12H.equals(format)) {
            return false;
        } else if (TIME_FORMAT_24H.equals(format)) {
            return true;
        } else {
            return android.text.format.DateFormat.is24HourFormat(context);
        }
    }

    public static String formatTimeSpeech(Context context, int hour, int minute, String language) {
        boolean is24Hour = is24HourMode(context);
        if (!is24Hour) {
            int h = hour % 12;
            if (h == 0) h = 12;
            if ("vi".equalsIgnoreCase(language)) {
                String period;
                if (hour >= 0 && hour < 4) {
                    period = "đêm";
                } else if (hour < 11) {
                    period = "sáng";
                } else if (hour < 13) {
                    period = "trưa";
                } else if (hour < 18) {
                    period = "chiều";
                } else {
                    period = "tối";
                }
                if (minute == 0) {
                    return context.getString(R.string.speech_exact_hour_12h, h, period);
                } else {
                    return context.getString(R.string.speech_hour_minute_12h, h, minute, period);
                }
            } else {
                String period = (hour < 12) ? "AM" : "PM";
                if (minute == 0) {
                    return context.getString(R.string.speech_exact_hour_12h, h, period);
                } else {
                    return context.getString(R.string.speech_hour_minute_12h, h, minute, period);
                }
            }
        } else {
            if (minute == 0) {
                return context.getString(R.string.speech_exact_hour, hour);
            } else {
                return context.getString(R.string.speech_hour_minute, hour, minute);
            }
        }
    }

    public String getCurrentTimeSpeechText() {
        Calendar now = Calendar.getInstance();
        return formatTimeSpeech(this, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), currentLanguage);
    }

    private void updateTimeFormatButtonText() {
        if (btnTimeFormat == null) return;
        String label;
        if (TIME_FORMAT_12H.equals(selectedTimeFormat)) {
            label = getString(R.string.time_format_12h);
        } else if (TIME_FORMAT_24H.equals(selectedTimeFormat)) {
            label = getString(R.string.time_format_24h);
        } else {
            label = getString(R.string.time_format_system);
        }
        btnTimeFormat.setText(getString(R.string.btn_time_format_prefix, label));
    }

    private void showTimeFormatDialog() {
        String[] options = {
                getString(R.string.time_format_12h),
                getString(R.string.time_format_24h),
                getString(R.string.time_format_system)
        };

        int currentIndex;
        if (TIME_FORMAT_12H.equals(selectedTimeFormat)) {
            currentIndex = 0;
        } else if (TIME_FORMAT_24H.equals(selectedTimeFormat)) {
            currentIndex = 1;
        } else {
            currentIndex = 2; // Default is System default
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_time_format_title))
                .setSingleChoiceItems(options, currentIndex, (dialog, which) -> {
                    if (which == 0) {
                        selectedTimeFormat = TIME_FORMAT_12H;
                    } else if (which == 1) {
                        selectedTimeFormat = TIME_FORMAT_24H;
                    } else {
                        selectedTimeFormat = TIME_FORMAT_SYSTEM;
                    }
                    updateTimeFormatButtonText();
                    savePreferences();
                    dialog.dismiss();
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    /**
     * Language Selection Dialog (English and Tiếng Việt)
     */
    private void showLanguageDialog() {
        String[] languages = {"English", "Tiếng Việt"};
        int selectedIndex = "vi".equalsIgnoreCase(currentLanguage) ? 1 : 0;

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_language_title))
                .setSingleChoiceItems(languages, selectedIndex, (dialog, which) -> {
                    String newLang = (which == 1) ? "vi" : "en";
                    dialog.dismiss();
                    if (!newLang.equals(currentLanguage)) {
                        currentLanguage = newLang;
                        SharedPreferences.Editor editor = getSafeSharedPreferences(MainActivity.this).edit();
                        editor.putString("app_language", currentLanguage);
                        editor.apply();

                        // Recreate Activity to apply new language
                        recreate();
                    }
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void showAboutDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.dialog_about_title));

        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_about, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();

        Button btnDetailIntro = dialogView.findViewById(R.id.btnDetailIntro);
        Button btnGuide = dialogView.findViewById(R.id.btnGuide);
        Button btnLicense = dialogView.findViewById(R.id.btnLicense);
        Button btnSourceCode = dialogView.findViewById(R.id.btnSourceCode);
        Button btnCloseAbout = dialogView.findViewById(R.id.btnCloseAbout);

        btnDetailIntro.setOnClickListener(v -> showDetailIntroDialog());
        btnGuide.setOnClickListener(v -> showGuideDialog());
        btnLicense.setOnClickListener(v -> showLicenseDialog());

        // Updated GitHub repository link to time-announcer
        btnSourceCode.setOnClickListener(v -> {
            try {
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/smartthinh/time-announcer"));
                startActivity(browserIntent);
            } catch (Exception ignored) {}
        });

        btnCloseAbout.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private void showDetailIntroDialog() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_about_title))
                .setMessage(getString(R.string.about_detail_content))
                .setPositiveButton(getString(R.string.btn_ok), null)
                .show();
    }

    private void showGuideDialog() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.btn_guide))
                .setMessage(getString(R.string.about_guide_content))
                .setPositiveButton(getString(R.string.btn_ok), null)
                .show();
    }

    private void showLicenseDialog() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.btn_license))
                .setMessage(getString(R.string.about_license_content))
                .setPositiveButton(getString(R.string.btn_ok), null)
                .show();
    }

    private void startAnnouncerService() {
        syncAnnouncerServiceState();
    }

    private void stopAnnouncerService() {
        syncAnnouncerServiceState();
    }

    private void syncAnnouncerServiceState() {
        if (chkAutoSpeak.isChecked() || isShakeToSpeakEnabled) {
            TimeAnnouncementService.startAnnouncerService(this);
            TimeAnnouncementService.scheduleNextAnnouncement(this);
        } else {
            TimeAnnouncementService.stopAnnouncerService(this);
            TimeAnnouncementService.cancelAnnouncement(this);
        }
    }

    private void restartServiceIfRunning() {
        if (chkAutoSpeak.isChecked()) {
            new Thread(() -> {
                TimeAnnouncementService.scheduleNextAnnouncement(MainActivity.this);
            }).start();
        }
    }

    private void savePreferences() {
        SharedPreferences prefs = getSafeSharedPreferences(this);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("auto_speak", chkAutoSpeak.isChecked());
        editor.putInt("interval", selectedInterval);
        for (int i = 0; i < 24; i++) {
            editor.putBoolean("hour_" + i, selectedHours[i]);
        }
        editor.putString("tts_engine", selectedEngine);
        editor.putString("tts_voice", selectedVoiceName);
        editor.putFloat("speech_rate", speechRate);
        editor.putFloat("speech_pitch", speechPitch);
        editor.putInt("speech_volume", speechVolume);
        editor.putInt("audio_stream_index", selectedStreamIndex);

        editor.putBoolean("play_sound", isPlaySoundEnabled);
        editor.putBoolean("sound_is_custom", isCustomSound);
        editor.putString("sound_path", selectedSoundPath);
        editor.putString("sound_name", selectedSoundName);

        editor.putBoolean("announce_vibrate", isAnnounceVibrate);

        editor.putBoolean("custom_voice_enabled", isCustomVoiceEnabled);
        editor.putString("custom_voice_active_id", activeCustomVoiceId);

        editor.putBoolean("shake_to_speak", isShakeToSpeakEnabled);
        editor.putInt("shake_sensitivity", selectedShakeSensitivity);

        editor.putString(PREF_TIME_FORMAT, selectedTimeFormat);

        editor.putString("app_language", currentLanguage);

        editor.apply();
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSafeSharedPreferences(this);
        chkAutoSpeak.setChecked(prefs.getBoolean("auto_speak", false));
        selectedInterval = prefs.getInt("interval", 60);
        for (int i = 0; i < 24; i++) {
            selectedHours[i] = prefs.getBoolean("hour_" + i, true);
        }
        selectedEngine = prefs.getString("tts_engine", "");
        selectedVoiceName = prefs.getString("tts_voice", "");
        speechRate = prefs.getFloat("speech_rate", 1.0f);
        speechPitch = prefs.getFloat("speech_pitch", 1.0f);
        speechVolume = prefs.getInt("speech_volume", 50);
        selectedStreamIndex = prefs.getInt("audio_stream_index", 0);

        isPlaySoundEnabled = prefs.getBoolean("play_sound", false);
        chkPlaySound.setChecked(isPlaySoundEnabled);
        isCustomSound = prefs.getBoolean("sound_is_custom", false);
        selectedSoundPath = prefs.getString("sound_path", "sounds/bell.wav");
        selectedSoundName = prefs.getString("sound_name", "bell");

        isAnnounceVibrate = prefs.getBoolean("announce_vibrate", false);
        chkAnnounceVibrate.setChecked(isAnnounceVibrate);

        isCustomVoiceEnabled = prefs.getBoolean("custom_voice_enabled", false);
        chkCustomVoice.setChecked(isCustomVoiceEnabled);
        activeCustomVoiceId = prefs.getString("custom_voice_active_id", "");

        isShakeToSpeakEnabled = prefs.getBoolean("shake_to_speak", false);
        selectedShakeSensitivity = prefs.getInt("shake_sensitivity", 1);
        chkShakeToSpeak.setChecked(isShakeToSpeakEnabled);
        btnShakeSensitivity.setVisibility(isShakeToSpeakEnabled ? View.VISIBLE : View.GONE);
        updateShakeSensitivityButtonText();

        selectedTimeFormat = prefs.getString(PREF_TIME_FORMAT, TIME_FORMAT_SYSTEM);
        updateTimeFormatButtonText();

        currentLanguage = prefs.getString("app_language", "en");
    }

    private String getShakeSensitivityName(int sensitivity) {
        switch (sensitivity) {
            case 0:
                return getString(R.string.shake_sensitivity_low);
            case 2:
                return getString(R.string.shake_sensitivity_high);
            case 3:
                return getString(R.string.shake_sensitivity_very_high);
            case 1:
            default:
                return getString(R.string.shake_sensitivity_medium);
        }
    }

    private void updateShakeSensitivityButtonText() {
        if (btnShakeSensitivity != null) {
            btnShakeSensitivity.setText(getString(R.string.btn_shake_sensitivity_prefix, getShakeSensitivityName(selectedShakeSensitivity)));
        }
    }

    private void showShakeSensitivityDialog() {
        final String[] options = {
                getString(R.string.shake_sensitivity_low),
                getString(R.string.shake_sensitivity_medium),
                getString(R.string.shake_sensitivity_high),
                getString(R.string.shake_sensitivity_very_high)
        };

        final int[] tempSensitivity = {selectedShakeSensitivity};

        SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        Sensor acc = (sm != null) ? sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
        final SensorEventListener[] testListener = new SensorEventListener[1];

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.dialog_shake_sensitivity_title));
        builder.setSingleChoiceItems(options, selectedShakeSensitivity, (dialog, which) -> {
            tempSensitivity[0] = which;
        });

        builder.setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
            selectedShakeSensitivity = tempSensitivity[0];
            updateShakeSensitivityButtonText();
            savePreferences();
            dialog.dismiss();
        });

        builder.setNegativeButton(getString(R.string.btn_cancel), null);

        AlertDialog dialog = builder.create();

        if (sm != null && acc != null) {
            testListener[0] = new SensorEventListener() {
                private long lastTestShake = 0;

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

                    float threshold;
                    switch (tempSensitivity[0]) {
                        case 0: threshold = 3.3f; break;
                        case 2: threshold = 2.1f; break;
                        case 3: threshold = 1.7f; break;
                        case 1:
                        default: threshold = 2.6f; break;
                    }

                    if (gForce > threshold) {
                        long now = System.currentTimeMillis();
                        if (now - lastTestShake > 1500) {
                            lastTestShake = now;
                            try {
                                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                                if (v != null) {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        v.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE));
                                    } else {
                                        v.vibrate(100);
                                    }
                                }
                            } catch (Exception ignored) {}
                            Toast.makeText(MainActivity.this, getString(R.string.shake_detected_toast), Toast.LENGTH_SHORT).show();
                        }
                    }
                }

                @Override
                public void onAccuracyChanged(Sensor sensor, int accuracy) {}
            };

            dialog.setOnShowListener(d -> {
                try {
                    sm.registerListener(testListener[0], acc, SensorManager.SENSOR_DELAY_UI);
                } catch (Exception ignored) {}
                Toast.makeText(MainActivity.this, getString(R.string.shake_test_hint), Toast.LENGTH_SHORT).show();
            });

            dialog.setOnDismissListener(d -> {
                try {
                    sm.unregisterListener(testListener[0]);
                } catch (Exception ignored) {}
            });
        }

        dialog.show();
    }

    private void checkExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    startActivity(intent);
                } catch (Exception ignored) {}
            }
        }
    }

    private void checkFullScreenIntentPermission() {
        if (Build.VERSION.SDK_INT >= 34) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && !nm.canUseFullScreenIntent()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(intent);
                } catch (Exception ignored) {}
            }
        }
    }

    private void updateAlarmListButtonVisibility() {
        if (btnAlarmList != null) {
            btnAlarmList.setVisibility(View.VISIBLE);
        }
    }

    private void showAlarmEditDialog(final AlarmItem alarmToEdit, final boolean returnToList) {
        final boolean isEditMode = (alarmToEdit != null);
        final AlarmItem currentAlarm = isEditMode ? alarmToEdit : new AlarmItem();

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_alarm_edit, null);
        final EditText edtHour = dialogView.findViewById(R.id.edtAlarmHour);
        final EditText edtMinute = dialogView.findViewById(R.id.edtAlarmMinute);
        final EditText edtSnoozeCount = dialogView.findViewById(R.id.edtSnoozeCount);
        final EditText edtSnoozeInterval = dialogView.findViewById(R.id.edtSnoozeInterval);
        final EditText edtMessage = dialogView.findViewById(R.id.edtAlarmMessage);
        final Button btnDays = dialogView.findViewById(R.id.btnAlarmDays);
        final CheckBox chkSound = dialogView.findViewById(R.id.chkAlarmSound);
        final Button btnRingtone = dialogView.findViewById(R.id.btnAlarmRingtone);
        final CheckBox chkVibrate = dialogView.findViewById(R.id.chkAlarmVibrate);

        // Auto-fill current time or existing time
        if (isEditMode) {
            edtHour.setText(String.format(Locale.US, "%02d", currentAlarm.getHour()));
            edtMinute.setText(String.format(Locale.US, "%02d", currentAlarm.getMinute()));
        } else {
            Calendar now = Calendar.getInstance();
            edtHour.setText(String.format(Locale.US, "%02d", now.get(Calendar.HOUR_OF_DAY)));
            edtMinute.setText(String.format(Locale.US, "%02d", now.get(Calendar.MINUTE)));
        }

        // Limit hour 0-23: if entered > 23, clear input
        edtHour.addTextChangedListener(new TextWatcher() {
            private boolean isEditing = false;
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isEditing) return;
                if (s.length() > 0) {
                    try {
                        int val = Integer.parseInt(s.toString());
                        if (val > 23) {
                            isEditing = true;
                            s.clear();
                            isEditing = false;
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        });

        // Limit minute 0-59: if entered > 59, clear input
        edtMinute.addTextChangedListener(new TextWatcher() {
            private boolean isEditing = false;
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (isEditing) return;
                if (s.length() > 0) {
                    try {
                        int val = Integer.parseInt(s.toString());
                        if (val > 59) {
                            isEditing = true;
                            s.clear();
                            isEditing = false;
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        });

        edtSnoozeCount.setText(String.valueOf(currentAlarm.getSnoozeCount()));
        edtSnoozeInterval.setText(String.valueOf(currentAlarm.getSnoozeMinutes()));
        edtMessage.setText(currentAlarm.getMessage());

        btnDays.setText(getString(R.string.alarm_btn_days, currentAlarm.getFormattedDays(this)));
        btnDays.setOnClickListener(v -> showAlarmDaysDialog(currentAlarm, btnDays));

        chkSound.setChecked(currentAlarm.isSoundEnabled());
        btnRingtone.setVisibility(currentAlarm.isSoundEnabled() ? View.VISIBLE : View.GONE);
        chkSound.setOnCheckedChangeListener((btn, isChecked) -> {
            btnRingtone.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });

        chkVibrate.setChecked(currentAlarm.isVibrate());

        String rName = currentAlarm.getRingtoneTitle();
        if (rName == null || rName.isEmpty()) {
            rName = getString(R.string.alarm_ringtone_default);
        }
        btnRingtone.setText(getString(R.string.alarm_btn_ringtone, rName));
        btnRingtone.setOnClickListener(v -> showAlarmRingtoneDialog(currentAlarm, btnRingtone));

        String title = isEditMode ? getString(R.string.alarm_dialog_edit_title) : getString(R.string.alarm_dialog_set_title);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(dialogView)
                .setPositiveButton(getString(R.string.btn_ok), null)
                .setNegativeButton(getString(R.string.btn_cancel), (d, which) -> {
                    if (returnToList) {
                        showAlarmListDialog();
                    }
                })
                .setOnCancelListener(d -> {
                    if (returnToList) {
                        showAlarmListDialog();
                    }
                })
                .create();

        dialog.setOnShowListener(d -> {
            Button okButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            okButton.setOnClickListener(v -> {
                String hStr = edtHour.getText().toString().trim();
                if (hStr.isEmpty()) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_invalid_hour), Toast.LENGTH_SHORT).show();
                    return;
                }
                int hour = Integer.parseInt(hStr);
                if (hour < 0 || hour > 23) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_invalid_hour), Toast.LENGTH_SHORT).show();
                    return;
                }

                String mStr = edtMinute.getText().toString().trim();
                if (mStr.isEmpty()) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_invalid_minute), Toast.LENGTH_SHORT).show();
                    return;
                }
                int minute = Integer.parseInt(mStr);
                if (minute < 0 || minute > 59) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_invalid_minute), Toast.LENGTH_SHORT).show();
                    return;
                }

                int snoozeCount = 3;
                try {
                    String scStr = edtSnoozeCount.getText().toString().trim();
                    if (!scStr.isEmpty()) snoozeCount = Integer.parseInt(scStr);
                } catch (Exception ignored) {}

                int snoozeInterval = 5;
                try {
                    String siStr = edtSnoozeInterval.getText().toString().trim();
                    if (!siStr.isEmpty()) snoozeInterval = Integer.parseInt(siStr);
                } catch (Exception ignored) {}

                String message = edtMessage.getText().toString().trim();

                currentAlarm.setHour(hour);
                currentAlarm.setMinute(minute);
                currentAlarm.setSnoozeCount(snoozeCount);
                currentAlarm.setRemainingSnoozeCount(snoozeCount);
                currentAlarm.setSnoozeMinutes(snoozeInterval);
                currentAlarm.setMessage(message);
                currentAlarm.setSoundEnabled(chkSound.isChecked());
                currentAlarm.setVibrate(chkVibrate.isChecked());
                currentAlarm.setEnabled(true);

                AlarmManagerHelper.saveOrUpdateAlarm(MainActivity.this, currentAlarm);
                updateAlarmListButtonVisibility();

                if (isEditMode) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_updated), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_saved, currentAlarm.getFormattedTime(MainActivity.this)), Toast.LENGTH_SHORT).show();
                }

                dialog.dismiss();
                if (returnToList) {
                    showAlarmListDialog();
                }
            });
        });

        dialog.show();
    }

    private void showAlarmDaysDialog(final AlarmItem alarm, final Button btnDaysRef) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_alarm_days, null);
        CheckBox[] chkDays = {
                dialogView.findViewById(R.id.chkDayMon),
                dialogView.findViewById(R.id.chkDayTue),
                dialogView.findViewById(R.id.chkDayWed),
                dialogView.findViewById(R.id.chkDayThu),
                dialogView.findViewById(R.id.chkDayFri),
                dialogView.findViewById(R.id.chkDaySat),
                dialogView.findViewById(R.id.chkDaySun)
        };

        final boolean[] tempDays = new boolean[7];
        System.arraycopy(alarm.getDaysOfWeek(), 0, tempDays, 0, 7);

        for (int i = 0; i < 7; i++) {
            chkDays[i].setChecked(tempDays[i]);
        }

        for (int i = 0; i < 7; i++) {
            final int dayIdx = i;
            chkDays[i].setOnCheckedChangeListener((buttonView, isChecked) -> {
                tempDays[dayIdx] = isChecked;
            });
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.alarm_days_title))
                .setView(dialogView)
                .setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
                    alarm.setDaysOfWeek(tempDays);
                    btnDaysRef.setText(getString(R.string.alarm_btn_days, alarm.getFormattedDays(MainActivity.this)));
                })
                .setNegativeButton(getString(R.string.btn_cancel), null)
                .show();
    }

    private void showAlarmRingtoneDialog(final AlarmItem alarm, final Button btnRingtoneRef) {
        RingtoneManager rm = new RingtoneManager(this);
        rm.setType(RingtoneManager.TYPE_ALARM);
        Cursor cursor = null;
        try {
            cursor = rm.getCursor();
        } catch (Exception ignored) {}

        final List<String> titles = new ArrayList<>();
        final List<String> uriStrings = new ArrayList<>();

        titles.add(getString(R.string.alarm_ringtone_default));
        uriStrings.add("");

        if (cursor != null) {
            try {
                while (cursor.moveToNext()) {
                    String title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX);
                    Uri uri = rm.getRingtoneUri(cursor.getPosition());
                    titles.add(title);
                    uriStrings.add(uri != null ? uri.toString() : "");
                }
            } catch (Exception ignored) {}
        }

        int checkedIndex = 0;
        String currentUri = alarm.getRingtoneUri();
        if (currentUri != null && !currentUri.isEmpty()) {
            for (int i = 0; i < uriStrings.size(); i++) {
                if (currentUri.equals(uriStrings.get(i))) {
                    checkedIndex = i;
                    break;
                }
            }
        }

        final int[] selectedIndex = {checkedIndex};
        String[] items = titles.toArray(new String[0]);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.alarm_ringtone_title));
        builder.setSingleChoiceItems(items, checkedIndex, (dialog, which) -> {
            selectedIndex[0] = which;
            playAlarmPreview(uriStrings.get(which));
        });

        builder.setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
            stopAlarmPreview();
            int idx = selectedIndex[0];
            alarm.setRingtoneUri(uriStrings.get(idx));
            alarm.setRingtoneTitle(titles.get(idx));
            btnRingtoneRef.setText(getString(R.string.alarm_btn_ringtone, titles.get(idx)));
        });

        builder.setNeutralButton(getString(R.string.btn_select_storage), (dialog, which) -> {
            stopAlarmPreview();
            openAlarmStorageFilePicker(alarm, btnRingtoneRef);
        });

        builder.setNegativeButton(getString(R.string.btn_cancel), (dialog, which) -> stopAlarmPreview());
        builder.setOnCancelListener(dialog -> stopAlarmPreview());
        builder.show();
    }

    private void openAlarmStorageFilePicker(AlarmItem alarm, Button btnRingtone) {
        currentEditingAlarm = alarm;
        currentAlarmRingtoneBtnRef = btnRingtone;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");
            startActivityForResult(intent, REQUEST_CODE_PICK_ALARM_AUDIO);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("audio/*");
                startActivityForResult(fallback, REQUEST_CODE_PICK_ALARM_AUDIO);
            } catch (Exception ignored) {}
        }
    }

    private void playAlarmPreview(String uriStr) {
        stopAlarmPreview();
        try {
            alarmPreviewPlayer = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                alarmPreviewPlayer.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
            } else {
                alarmPreviewPlayer.setAudioStreamType(AudioManager.STREAM_ALARM);
            }

            Uri uri = (uriStr == null || uriStr.isEmpty()) ?
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) :
                    Uri.parse(uriStr);

            if (uri != null) {
                alarmPreviewPlayer.setDataSource(this, uri);
                alarmPreviewPlayer.setOnPreparedListener(MediaPlayer::start);
                alarmPreviewPlayer.prepareAsync();
            }
        } catch (Exception e) {
            stopAlarmPreview();
        }
    }

    private void stopAlarmPreview() {
        try {
            if (alarmPreviewPlayer != null) {
                if (alarmPreviewPlayer.isPlaying()) {
                    alarmPreviewPlayer.stop();
                }
                alarmPreviewPlayer.release();
                alarmPreviewPlayer = null;
            }
        } catch (Exception ignored) {}
    }

    private void showAlarmListDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_alarm_list, null);
        final LinearLayout llMultiSelectActions = dialogView.findViewById(R.id.llMultiSelectActions);
        final Button btnSelectAll = dialogView.findViewById(R.id.btnSelectAll);
        final Button btnDeleteSelected = dialogView.findViewById(R.id.btnDeleteSelected);
        final Button btnCancelMultiSelect = dialogView.findViewById(R.id.btnCancelMultiSelect);
        final TextView txtEmptyAlarms = dialogView.findViewById(R.id.txtEmptyAlarms);
        final LinearLayout llContainer = dialogView.findViewById(R.id.llAlarmListContainer);
        final LinearLayout llNormalActions = dialogView.findViewById(R.id.llNormalActions);
        final Button btnAddAlarm = dialogView.findViewById(R.id.btnAddAlarmFromList);
        final Button btnClose = dialogView.findViewById(R.id.btnCloseAlarmList);

        final boolean[] isMultiSelectMode = {false};
        final Set<Long> selectedIds = new HashSet<>();

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.alarm_list_title))
                .setView(dialogView)
                .create();

        final Runnable renderList = new Runnable() {
            @Override
            public void run() {
                llContainer.removeAllViews();
                List<AlarmItem> alarms = AlarmManagerHelper.loadAlarms(MainActivity.this);

                if (alarms.isEmpty()) {
                    txtEmptyAlarms.setVisibility(View.VISIBLE);
                    llMultiSelectActions.setVisibility(View.GONE);
                    llNormalActions.setVisibility(View.VISIBLE);
                    return;
                } else {
                    txtEmptyAlarms.setVisibility(View.GONE);
                }

                if (isMultiSelectMode[0]) {
                    llMultiSelectActions.setVisibility(View.VISIBLE);
                    llNormalActions.setVisibility(View.GONE);
                } else {
                    llMultiSelectActions.setVisibility(View.GONE);
                    llNormalActions.setVisibility(View.VISIBLE);
                }

                LayoutInflater inflater = LayoutInflater.from(MainActivity.this);
                for (final AlarmItem alarm : alarms) {
                    View itemView = inflater.inflate(R.layout.item_alarm, llContainer, false);
                    LinearLayout llNormal = itemView.findViewById(R.id.llNormalMode);
                    Button btnAlarm = itemView.findViewById(R.id.btnAlarmItem);
                    Switch switchAlarm = itemView.findViewById(R.id.switchAlarm);
                    CheckBox chkAlarm = itemView.findViewById(R.id.chkAlarmItem);

                    StringBuilder label = new StringBuilder();
                    label.append(alarm.getFormattedTime(MainActivity.this)).append("  (").append(alarm.getFormattedDays(MainActivity.this)).append(")");
                    if (!alarm.getMessage().isEmpty()) {
                        label.append("\n").append(alarm.getMessage());
                    }

                    if (!isMultiSelectMode[0]) {
                        llNormal.setVisibility(View.VISIBLE);
                        chkAlarm.setVisibility(View.GONE);
                        btnAlarm.setText(label.toString());
                        switchAlarm.setChecked(alarm.isEnabled());

                        // Click to edit alarm
                        btnAlarm.setOnClickListener(v -> {
                            dialog.dismiss();
                            showAlarmEditDialog(alarm, true);
                        });

                        // Long click to switch into multi-select mode
                        btnAlarm.setOnLongClickListener(v -> {
                            isMultiSelectMode[0] = true;
                            selectedIds.clear();
                            selectedIds.add(alarm.getId());
                            run();
                            return true;
                        });

                        // Toggle switch
                        switchAlarm.setOnCheckedChangeListener((btn, isChecked) -> {
                            alarm.setEnabled(isChecked);
                            bgExecutor.execute(() -> AlarmManagerHelper.saveOrUpdateAlarm(MainActivity.this, alarm));
                            String msg = isChecked ?
                                    getString(R.string.toast_alarm_saved, alarm.getFormattedTime(MainActivity.this)) :
                                    getString(R.string.toast_alarm_dismissed);
                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                        });
                    } else {
                        llNormal.setVisibility(View.GONE);
                        chkAlarm.setVisibility(View.VISIBLE);
                        chkAlarm.setText(label.toString());
                        chkAlarm.setChecked(selectedIds.contains(alarm.getId()));

                        chkAlarm.setOnCheckedChangeListener((btn, isChecked) -> {
                            if (isChecked) {
                                selectedIds.add(alarm.getId());
                            } else {
                                selectedIds.remove(alarm.getId());
                            }
                        });
                    }

                    llContainer.addView(itemView);
                }
            }
        };

        btnSelectAll.setOnClickListener(v -> {
            List<AlarmItem> alarms = AlarmManagerHelper.loadAlarms(MainActivity.this);
            if (selectedIds.size() == alarms.size()) {
                selectedIds.clear();
            } else {
                for (AlarmItem a : alarms) {
                    selectedIds.add(a.getId());
                }
            }
            renderList.run();
        });

        btnDeleteSelected.setOnClickListener(v -> {
            if (selectedIds.isEmpty()) return;
            int count = selectedIds.size();
            AlarmManagerHelper.deleteAlarms(MainActivity.this, new ArrayList<>(selectedIds));
            selectedIds.clear();
            isMultiSelectMode[0] = false;
            updateAlarmListButtonVisibility();
            renderList.run();
            Toast.makeText(MainActivity.this, getString(R.string.toast_alarm_deleted, count), Toast.LENGTH_SHORT).show();
        });

        btnCancelMultiSelect.setOnClickListener(v -> {
            isMultiSelectMode[0] = false;
            selectedIds.clear();
            renderList.run();
        });

        btnAddAlarm.setOnClickListener(v -> {
            dialog.dismiss();
            showAlarmEditDialog(null, true);
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());

        renderList.run();
        dialog.show();
    }

    // ==================== TIMER IMPLEMENTATION ====================

    private void showTimerListDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_timer_list, null);
        final LinearLayout llMultiSelectActions = dialogView.findViewById(R.id.llTimerMultiSelectActions);
        final Button btnSelectAll = dialogView.findViewById(R.id.btnSelectAllTimers);
        final Button btnEditSelected = dialogView.findViewById(R.id.btnEditSelectedTimer);
        final Button btnDeleteSelected = dialogView.findViewById(R.id.btnDeleteSelectedTimers);
        final Button btnCancelMultiSelect = dialogView.findViewById(R.id.btnCancelMultiSelectTimers);
        final Button btnCreateTimer = dialogView.findViewById(R.id.btnCreateTimer);
        final TextView txtEmptyTimers = dialogView.findViewById(R.id.txtEmptyTimers);
        final LinearLayout llContainer = dialogView.findViewById(R.id.llTimerListContainer);
        final Button btnClose = dialogView.findViewById(R.id.btnCloseTimerList);

        final boolean[] isMultiSelectMode = {false};
        final Set<Long> selectedIds = new HashSet<>();

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.timer_list_title))
                .setView(dialogView)
                .create();

        final Runnable renderList = new Runnable() {
            @Override
            public void run() {
                llContainer.removeAllViews();
                List<TimerItem> timers = TimerManagerHelper.loadTimers(MainActivity.this);

                if (timers.isEmpty()) {
                    txtEmptyTimers.setVisibility(View.VISIBLE);
                    llMultiSelectActions.setVisibility(View.GONE);
                    btnCreateTimer.setVisibility(View.VISIBLE);
                    return;
                } else {
                    txtEmptyTimers.setVisibility(View.GONE);
                }

                if (isMultiSelectMode[0]) {
                    llMultiSelectActions.setVisibility(View.VISIBLE);
                    btnCreateTimer.setVisibility(View.GONE);
                    btnEditSelected.setVisibility(selectedIds.size() == 1 ? View.VISIBLE : View.GONE);
                } else {
                    llMultiSelectActions.setVisibility(View.GONE);
                    btnCreateTimer.setVisibility(View.VISIBLE);
                }

                LayoutInflater inflater = LayoutInflater.from(MainActivity.this);
                for (final TimerItem timer : timers) {
                    View itemView = inflater.inflate(R.layout.item_timer, llContainer, false);
                    Button btnTimerItem = itemView.findViewById(R.id.btnTimerItem);
                    CheckBox chkTimerItem = itemView.findViewById(R.id.chkTimerItem);

                    String name = (timer.getName() == null || timer.getName().isEmpty()) ?
                            getString(R.string.btn_timer) : timer.getName();
                    StringBuilder label = new StringBuilder();
                    label.append(name).append(" (").append(timer.getMinutes())
                            .append(" ").append(getString(R.string.hint_timer_minutes).toLowerCase()).append(")");

                    if (timer.getState() == TimerItem.STATE_RUNNING) {
                        label.append("\n").append(getString(R.string.timer_status_running))
                                .append(" [").append(timer.getFormattedRemainingTime()).append("]");
                    } else if (timer.getState() == TimerItem.STATE_PAUSED) {
                        label.append("\n").append(getString(R.string.timer_status_paused))
                                .append(" [").append(timer.getFormattedRemainingTime()).append("]");
                    } else if (timer.getState() == TimerItem.STATE_FINISHED) {
                        label.append("\n").append(getString(R.string.timer_status_finished));
                    }

                    if (!timer.getMessage().isEmpty()) {
                        label.append("\n").append(timer.getMessage());
                    }

                    if (!isMultiSelectMode[0]) {
                        btnTimerItem.setVisibility(View.VISIBLE);
                        chkTimerItem.setVisibility(View.GONE);
                        btnTimerItem.setText(label.toString());

                        btnTimerItem.setOnClickListener(v -> {
                            dialog.dismiss();
                            if (timer.getState() == TimerItem.STATE_FINISHED) {
                                Intent alertIntent = new Intent(MainActivity.this, TimerAlertActivity.class);
                                alertIntent.putExtra(TimerService.EXTRA_TIMER_ID, timer.getId());
                                alertIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                                startActivity(alertIntent);
                            } else {
                                showTimerControllerDialog(timer);
                            }
                        });

                        btnTimerItem.setOnLongClickListener(v -> {
                            isMultiSelectMode[0] = true;
                            selectedIds.clear();
                            selectedIds.add(timer.getId());
                            run();
                            return true;
                        });
                    } else {
                        btnTimerItem.setVisibility(View.GONE);
                        chkTimerItem.setVisibility(View.VISIBLE);
                        chkTimerItem.setText(label.toString());
                        chkTimerItem.setChecked(selectedIds.contains(timer.getId()));

                        chkTimerItem.setOnCheckedChangeListener((btn, isChecked) -> {
                            if (isChecked) {
                                selectedIds.add(timer.getId());
                            } else {
                                selectedIds.remove(timer.getId());
                            }
                            btnEditSelected.setVisibility(selectedIds.size() == 1 ? View.VISIBLE : View.GONE);
                        });
                    }

                    llContainer.addView(itemView);
                }
            }
        };

        btnSelectAll.setOnClickListener(v -> {
            List<TimerItem> timers = TimerManagerHelper.loadTimers(MainActivity.this);
            if (selectedIds.size() == timers.size()) {
                selectedIds.clear();
            } else {
                for (TimerItem t : timers) {
                    selectedIds.add(t.getId());
                }
            }
            renderList.run();
        });

        btnEditSelected.setOnClickListener(v -> {
            if (selectedIds.size() == 1) {
                long id = selectedIds.iterator().next();
                TimerItem timer = TimerManagerHelper.getTimerById(MainActivity.this, id);
                if (timer != null) {
                    dialog.dismiss();
                    showTimerEditDialog(timer, true);
                }
            }
        });

        btnDeleteSelected.setOnClickListener(v -> {
            if (selectedIds.isEmpty()) return;
            int count = selectedIds.size();
            for (Long id : selectedIds) {
                TimerService.stopTimer(MainActivity.this, id);
            }
            TimerManagerHelper.deleteTimers(MainActivity.this, new ArrayList<>(selectedIds));
            selectedIds.clear();
            isMultiSelectMode[0] = false;
            renderList.run();
            Toast.makeText(MainActivity.this, getString(R.string.toast_timer_deleted, count), Toast.LENGTH_SHORT).show();
        });

        btnCancelMultiSelect.setOnClickListener(v -> {
            isMultiSelectMode[0] = false;
            selectedIds.clear();
            renderList.run();
        });

        btnCreateTimer.setOnClickListener(v -> {
            dialog.dismiss();
            showTimerEditDialog(null, true);
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());

        renderList.run();

        final Handler listRefreshHandler = new Handler(Looper.getMainLooper());
        final Runnable listRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                if (dialog.isShowing()) {
                    if (!isMultiSelectMode[0]) {
                        List<TimerItem> currentList = TimerManagerHelper.loadTimers(MainActivity.this);
                        boolean hasRunning = false;
                        for (TimerItem ti : currentList) {
                            if (ti.getState() == TimerItem.STATE_RUNNING) {
                                hasRunning = true;
                                break;
                            }
                        }
                        if (hasRunning) {
                            renderList.run();
                        }
                    }
                    listRefreshHandler.postDelayed(this, 1000);
                }
            }
        };
        listRefreshHandler.postDelayed(listRefreshRunnable, 1000);
        currentTimerListDialog = dialog;
        dialog.setOnDismissListener(d -> {
            listRefreshHandler.removeCallbacks(listRefreshRunnable);
            if (currentTimerListDialog == dialog) {
                currentTimerListDialog = null;
            }
        });

        dialog.show();
    }

    private void showTimerEditDialog(final TimerItem timerToEdit, final boolean returnToList) {
        final boolean isEditMode = (timerToEdit != null);
        final TimerItem currentTimer = isEditMode ? timerToEdit : new TimerItem();
        currentEditingTimer = currentTimer;

        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_timer_edit, null);
        final EditText edtName = dialogView.findViewById(R.id.edtTimerName);
        final EditText edtMinutes = dialogView.findViewById(R.id.edtTimerMinutes);
        final EditText edtMessage = dialogView.findViewById(R.id.edtTimerMessage);
        final CheckBox chkSound = dialogView.findViewById(R.id.chkTimerSound);
        final Button btnSelectSound = dialogView.findViewById(R.id.btnTimerSelectSound);
        final CheckBox chkVibrate = dialogView.findViewById(R.id.chkTimerVibrate);

        if (isEditMode) {
            edtName.setText(currentTimer.getName());
            edtMinutes.setText(String.valueOf(currentTimer.getMinutes()));
            edtMessage.setText(currentTimer.getMessage());
            chkSound.setChecked(currentTimer.isSoundEnabled());
            chkVibrate.setChecked(currentTimer.isVibrate());
        } else {
            edtName.setText("");
            edtMinutes.setText("5");
            edtMessage.setText("");
            chkSound.setChecked(true);
            chkVibrate.setChecked(true);
        }

        btnSelectSound.setText(getString(R.string.btn_timer_select_sound, currentTimer.getSoundName()));
        btnSelectSound.setVisibility(chkSound.isChecked() ? View.VISIBLE : View.GONE);

        chkSound.setOnCheckedChangeListener((btn, isChecked) -> {
            btnSelectSound.setVisibility(isChecked ? View.VISIBLE : View.GONE);
        });

        btnSelectSound.setOnClickListener(v -> showTimerSoundSelectionDialog(currentTimer, btnSelectSound));

        final AlertDialog editDialog = new AlertDialog.Builder(this)
                .setTitle(isEditMode ? getString(R.string.dialog_timer_edit_title) : getString(R.string.dialog_timer_create_title))
                .setView(dialogView)
                .setPositiveButton(getString(R.string.btn_ok), null)
                .setNegativeButton(getString(R.string.btn_cancel), (d, which) -> {
                    if (returnToList) {
                        showTimerListDialog();
                    }
                })
                .create();

        editDialog.setOnShowListener(d -> {
            Button btnOk = editDialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnOk.setOnClickListener(v -> {
                String minText = edtMinutes.getText().toString().trim();
                int minutes = 0;
                try {
                    minutes = Integer.parseInt(minText);
                } catch (Exception ignored) {}

                if (minutes <= 0) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_invalid_minutes), Toast.LENGTH_SHORT).show();
                    return;
                }

                String name = edtName.getText().toString().trim();
                if (name.isEmpty()) {
                    name = getString(R.string.btn_timer) + " " + minutes + "m";
                }

                currentTimer.setName(name);
                currentTimer.setMinutes(minutes);
                currentTimer.setMessage(edtMessage.getText().toString().trim());
                currentTimer.setSoundEnabled(chkSound.isChecked());
                currentTimer.setVibrate(chkVibrate.isChecked());

                if (currentTimer.getState() == TimerItem.STATE_IDLE) {
                    currentTimer.setRemainingMillis(minutes * 60 * 1000L);
                }

                TimerManagerHelper.saveOrUpdateTimer(MainActivity.this, currentTimer);
                Toast.makeText(MainActivity.this, getString(R.string.toast_timer_saved), Toast.LENGTH_SHORT).show();
                editDialog.dismiss();

                if (returnToList) {
                    showTimerListDialog();
                }
            });
        });

        editDialog.show();
    }

    private void showTimerSoundSelectionDialog(final TimerItem timer, final Button btnSoundRef) {
        currentEditingTimer = timer;
        currentTimerSoundBtnRef = btnSoundRef;

        List<SoundItem> soundList = getBuiltInSounds();
        if (timer.isCustomSound() && !timer.getSoundPath().isEmpty()) {
            soundList.add(0, new SoundItem(timer.getSoundName() + " (" + getString(R.string.btn_select_sound_prefix, "").replace(": ", "").trim() + ")", timer.getSoundPath(), false));
        }

        String[] soundNames = new String[soundList.size()];
        int selectedIndex = 0;
        for (int i = 0; i < soundList.size(); i++) {
            soundNames[i] = soundList.get(i).name;
            if (soundList.get(i).path.equals(timer.getSoundPath())) {
                selectedIndex = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.dialog_timer_sound_title))
                .setSingleChoiceItems(soundNames, selectedIndex, (dialog, which) -> {
                    SoundItem item = soundList.get(which);
                    timer.setSoundPath(item.path);
                    timer.setSoundName(item.name.split(" \\(")[0]);
                    timer.setCustomSound(!item.isAsset);
                    playPreviewSound(item);
                })
                .setPositiveButton(getString(R.string.btn_ok), (dialog, which) -> {
                    stopPreviewSound();
                    if (btnSoundRef != null) {
                        btnSoundRef.setText(getString(R.string.btn_timer_select_sound, timer.getSoundName()));
                    }
                })
                .setNeutralButton(getString(R.string.btn_select_storage), (dialog, which) -> {
                    stopPreviewSound();
                    openTimerStorageFilePicker();
                })
                .setNegativeButton(getString(R.string.btn_cancel), (dialog, which) -> stopPreviewSound())
                .setOnDismissListener(dialog -> stopPreviewSound())
                .show();
    }

    private void openTimerStorageFilePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("audio/*");
            startActivityForResult(intent, REQUEST_CODE_PICK_TIMER_AUDIO);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.setType("audio/*");
                startActivityForResult(fallback, REQUEST_CODE_PICK_TIMER_AUDIO);
            } catch (Exception ignored) {}
        }
    }

    private void startDialogCountdown(final TimerItem timer) {
        stopDialogCountdown();
        if (timerUiHandler == null) {
            timerUiHandler = new Handler(Looper.getMainLooper());
        }
        timerUiRunnable = new Runnable() {
            @Override
            public void run() {
                if (currentTimerCtrlDialog != null && currentTimerCtrlDialog.isShowing() && currentCtrlTimerId == timer.getId()) {
                    TimerItem current = TimerManagerHelper.getTimerById(MainActivity.this, timer.getId());
                    if (current == null) current = timer;

                    if (current.getState() == TimerItem.STATE_RUNNING) {
                        long rem = current.getEndTimestamp() - System.currentTimeMillis();
                        if (rem <= 0) {
                            current.setState(TimerItem.STATE_FINISHED);
                            current.setRemainingMillis(0);
                            updateControllerViews(current);
                            stopDialogCountdown();
                            return;
                        }
                    }
                    updateControllerViews(current);
                    timerUiHandler.postDelayed(this, 500);
                }
            }
        };
        timerUiHandler.post(timerUiRunnable);
    }

    private void stopDialogCountdown() {
        if (timerUiHandler != null && timerUiRunnable != null) {
            timerUiHandler.removeCallbacks(timerUiRunnable);
            timerUiRunnable = null;
        }
    }

    private void showTimerControllerDialog(final TimerItem timer) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_timer_controller, null);
        final TextView txtName = dialogView.findViewById(R.id.txtTimerCtrlName);
        final TextView txtStatus = dialogView.findViewById(R.id.txtTimerCtrlStatus);
        final TextView txtCountdown = dialogView.findViewById(R.id.txtTimerCtrlCountdown);
        final Button btnAction = dialogView.findViewById(R.id.btnTimerCtrlAction);
        final Button btnStop = dialogView.findViewById(R.id.btnTimerCtrlStop);
        final Button btnClose = dialogView.findViewById(R.id.btnTimerCtrlClose);

        String name = (timer.getName() == null || timer.getName().isEmpty()) ?
                getString(R.string.btn_timer) : timer.getName();
        txtName.setText(name);

        currentCtrlTimerId = timer.getId();
        txtCurrentTimerCountdown = txtCountdown;
        txtCurrentTimerStatus = txtStatus;
        btnCurrentTimerAction = btnAction;

        updateControllerViews(timer);

        if (timer.getState() == TimerItem.STATE_RUNNING) {
            startDialogCountdown(timer);
        }

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .create();

        currentTimerCtrlDialog = dialog;

        btnAction.setOnClickListener(v -> {
            TimerItem latest = TimerManagerHelper.getTimerById(MainActivity.this, timer.getId());
            if (latest == null) latest = timer;

            int state = latest.getState();
            if (state == TimerItem.STATE_IDLE || state == TimerItem.STATE_FINISHED) {
                checkExactAlarmPermission();
                long duration = latest.getMinutes() * 60 * 1000L;
                latest.setRemainingMillis(duration);
                latest.setEndTimestamp(System.currentTimeMillis() + duration);
                latest.setState(TimerItem.STATE_RUNNING);
                TimerManagerHelper.saveOrUpdateTimer(MainActivity.this, latest);

                TimerService.startTimer(MainActivity.this, latest.getId());
                startDialogCountdown(latest);
            } else if (state == TimerItem.STATE_RUNNING) {
                long rem = Math.max(0, latest.getEndTimestamp() - System.currentTimeMillis());
                latest.setRemainingMillis(rem);
                latest.setState(TimerItem.STATE_PAUSED);
                TimerManagerHelper.saveOrUpdateTimer(MainActivity.this, latest);

                TimerService.pauseTimer(MainActivity.this, latest.getId());
                stopDialogCountdown();
            } else if (state == TimerItem.STATE_PAUSED) {
                long rem = latest.getRemainingMillis();
                if (rem <= 0) rem = latest.getMinutes() * 60 * 1000L;
                latest.setRemainingMillis(rem);
                latest.setEndTimestamp(System.currentTimeMillis() + rem);
                latest.setState(TimerItem.STATE_RUNNING);
                TimerManagerHelper.saveOrUpdateTimer(MainActivity.this, latest);

                TimerService.resumeTimer(MainActivity.this, latest.getId());
                startDialogCountdown(latest);
            }
            updateControllerViews(latest);
        });

        btnStop.setOnClickListener(v -> {
            TimerService.stopTimer(MainActivity.this, timer.getId());
            stopDialogCountdown();
            TimerItem latest = TimerManagerHelper.getTimerById(MainActivity.this, timer.getId());
            if (latest != null) {
                latest.setState(TimerItem.STATE_IDLE);
                latest.setRemainingMillis(latest.getMinutes() * 60 * 1000L);
                TimerManagerHelper.saveOrUpdateTimer(MainActivity.this, latest);
                updateControllerViews(latest);
            } else {
                timer.setState(TimerItem.STATE_IDLE);
                timer.setRemainingMillis(timer.getMinutes() * 60 * 1000L);
                updateControllerViews(timer);
            }
            Toast.makeText(MainActivity.this, getString(R.string.timer_status_idle), Toast.LENGTH_SHORT).show();
        });

        Button btnList = dialogView.findViewById(R.id.btnTimerCtrlList);
        if (btnList != null) {
            btnList.setOnClickListener(v -> {
                dialog.dismiss();
                showTimerListDialog();
            });
        }

        btnClose.setOnClickListener(v -> dialog.dismiss());

        dialog.setOnDismissListener(d -> {
            stopDialogCountdown();
            currentTimerCtrlDialog = null;
            currentCtrlTimerId = -1;
            txtCurrentTimerCountdown = null;
            txtCurrentTimerStatus = null;
            btnCurrentTimerAction = null;
        });

        dialog.show();
    }

    private void updateControllerViews(TimerItem t) {
        if (txtCurrentTimerCountdown != null) {
            txtCurrentTimerCountdown.setText(t.getFormattedRemainingTime());
        }

        if (txtCurrentTimerStatus == null || btnCurrentTimerAction == null) {
            return;
        }

        switch (t.getState()) {
            case TimerItem.STATE_RUNNING:
                txtCurrentTimerStatus.setText(getString(R.string.timer_status_running));
                btnCurrentTimerAction.setText(getString(R.string.btn_timer_pause));
                break;
            case TimerItem.STATE_PAUSED:
                txtCurrentTimerStatus.setText(getString(R.string.timer_status_paused));
                btnCurrentTimerAction.setText(getString(R.string.btn_timer_resume));
                break;
            case TimerItem.STATE_FINISHED:
                txtCurrentTimerStatus.setText(getString(R.string.timer_status_finished));
                btnCurrentTimerAction.setText(getString(R.string.btn_timer_start));
                break;
            case TimerItem.STATE_IDLE:
            default:
                txtCurrentTimerStatus.setText(getString(R.string.timer_status_idle));
                btnCurrentTimerAction.setText(getString(R.string.btn_timer_start));
                break;
        }
    }

    private void updateTimerControllerDialogIfOpen() {
        if (currentTimerCtrlDialog != null && currentTimerCtrlDialog.isShowing() && currentCtrlTimerId != -1) {
            TimerItem t = TimerManagerHelper.getTimerById(this, currentCtrlTimerId);
            if (t != null) {
                runOnUiThread(() -> {
                    updateControllerViews(t);
                });
            }
        }
    }

    // ==================== HOURLY REMINDER IMPLEMENTATION ====================

    private void showReminderListDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reminder_list, null);
        final LinearLayout llMultiSelectActions = dialogView.findViewById(R.id.llMultiSelectActions);
        final Button btnSelectAll = dialogView.findViewById(R.id.btnSelectAll);
        final Button btnDeleteSelected = dialogView.findViewById(R.id.btnDeleteSelected);
        final Button btnCancelMultiSelect = dialogView.findViewById(R.id.btnCancelMultiSelect);
        final Button btnAddReminder = dialogView.findViewById(R.id.btnAddReminderFromList);
        final TextView txtEmptyReminders = dialogView.findViewById(R.id.txtEmptyReminders);
        final TextView txtNotice = dialogView.findViewById(R.id.txtReminderCustomVoiceNotice);
        final LinearLayout llContainer = dialogView.findViewById(R.id.llReminderListContainer);
        final Button btnClose = dialogView.findViewById(R.id.btnCloseReminderList);

        if (txtNotice != null) {
            txtNotice.setVisibility(isCustomVoiceEnabled ? View.VISIBLE : View.GONE);
        }

        final boolean[] isMultiSelectMode = {false};
        final Set<Long> selectedIds = new HashSet<>();

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.reminder_list_title))
                .setView(dialogView)
                .create();

        final Runnable renderList = new Runnable() {
            @Override
            public void run() {
                llContainer.removeAllViews();
                List<ReminderItem> reminders = ReminderManagerHelper.loadReminders(MainActivity.this);

                if (reminders.isEmpty()) {
                    txtEmptyReminders.setVisibility(View.VISIBLE);
                    llMultiSelectActions.setVisibility(View.GONE);
                    dialogView.findViewById(R.id.llNormalActions).setVisibility(View.VISIBLE);
                    return;
                } else {
                    txtEmptyReminders.setVisibility(View.GONE);
                }

                if (isMultiSelectMode[0]) {
                    llMultiSelectActions.setVisibility(View.VISIBLE);
                    dialogView.findViewById(R.id.llNormalActions).setVisibility(View.GONE);
                } else {
                    llMultiSelectActions.setVisibility(View.GONE);
                    dialogView.findViewById(R.id.llNormalActions).setVisibility(View.VISIBLE);
                }

                LayoutInflater inflater = LayoutInflater.from(MainActivity.this);
                for (final ReminderItem reminder : reminders) {
                    View itemView = inflater.inflate(R.layout.item_reminder, llContainer, false);
                    LinearLayout llNormal = itemView.findViewById(R.id.llNormalMode);
                    Button btnReminder = itemView.findViewById(R.id.btnReminderItem);
                    Switch switchReminder = itemView.findViewById(R.id.switchReminder);
                    CheckBox chkReminder = itemView.findViewById(R.id.chkReminderItem);

                    StringBuilder label = new StringBuilder();
                    label.append(reminder.getFormattedTime(MainActivity.this));
                    if (!reminder.getPrefixMessage().isEmpty()) {
                        label.append("\n").append(getString(R.string.reminder_prefix_label, reminder.getPrefixMessage()));
                    }
                    if (!reminder.getSuffixMessage().isEmpty()) {
                        label.append("\n").append(getString(R.string.reminder_suffix_label, reminder.getSuffixMessage()));
                    }

                    if (!isMultiSelectMode[0]) {
                        llNormal.setVisibility(View.VISIBLE);
                        chkReminder.setVisibility(View.GONE);
                        btnReminder.setText(label.toString());
                        switchReminder.setChecked(reminder.isEnabled());

                        // Click to edit reminder
                        btnReminder.setOnClickListener(v -> {
                            dialog.dismiss();
                            showReminderEditDialog(reminder, true);
                        });

                        // Long click to switch into multi-select mode
                        btnReminder.setOnLongClickListener(v -> {
                            isMultiSelectMode[0] = true;
                            selectedIds.clear();
                            selectedIds.add(reminder.getId());
                            run();
                            return true;
                        });

                        // Toggle switch
                        switchReminder.setOnCheckedChangeListener((btn, isChecked) -> {
                            reminder.setEnabled(isChecked);
                            bgExecutor.execute(() -> ReminderManagerHelper.saveOrUpdateReminder(MainActivity.this, reminder));
                            String msg = isChecked ?
                                    getString(R.string.toast_reminder_saved, reminder.getFormattedTime(MainActivity.this)) :
                                    getString(R.string.toast_alarm_dismissed);
                            Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                        });
                    } else {
                        llNormal.setVisibility(View.GONE);
                        chkReminder.setVisibility(View.VISIBLE);
                        chkReminder.setText(label.toString());
                        chkReminder.setChecked(selectedIds.contains(reminder.getId()));

                        chkReminder.setOnCheckedChangeListener((btn, isChecked) -> {
                            if (isChecked) {
                                selectedIds.add(reminder.getId());
                            } else {
                                selectedIds.remove(reminder.getId());
                            }
                        });
                    }

                    llContainer.addView(itemView);
                }
            }
        };

        btnSelectAll.setOnClickListener(v -> {
            List<ReminderItem> reminders = ReminderManagerHelper.loadReminders(MainActivity.this);
            if (selectedIds.size() == reminders.size()) {
                selectedIds.clear();
            } else {
                for (ReminderItem r : reminders) {
                    selectedIds.add(r.getId());
                }
            }
            renderList.run();
        });

        btnDeleteSelected.setOnClickListener(v -> {
            if (selectedIds.isEmpty()) return;
            int count = selectedIds.size();
            ReminderManagerHelper.deleteReminders(MainActivity.this, new ArrayList<>(selectedIds));
            selectedIds.clear();
            isMultiSelectMode[0] = false;
            renderList.run();
            Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_deleted, count), Toast.LENGTH_SHORT).show();
        });

        btnCancelMultiSelect.setOnClickListener(v -> {
            isMultiSelectMode[0] = false;
            selectedIds.clear();
            renderList.run();
        });

        btnAddReminder.setOnClickListener(v -> {
            dialog.dismiss();
            showReminderEditDialog(null, false);
        });

        btnClose.setOnClickListener(v -> dialog.dismiss());

        renderList.run();
        dialog.show();
    }

    private void showReminderEditDialog(final ReminderItem currentReminder, final boolean isEditMode) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reminder_edit, null);
        final EditText edtPrefix = dialogView.findViewById(R.id.edtReminderPrefix);
        final EditText edtHour = dialogView.findViewById(R.id.edtReminderHour);
        final EditText edtMinute = dialogView.findViewById(R.id.edtReminderMinute);
        final LinearLayout llAmPmContainer = dialogView.findViewById(R.id.llReminderAmPmContainer);
        final Spinner spnAmPm = dialogView.findViewById(R.id.spnReminderAmPm);
        final EditText edtSuffix = dialogView.findViewById(R.id.edtReminderSuffix);
        final Button btnCancel = dialogView.findViewById(R.id.btnCancelReminderEdit);
        final Button btnSave = dialogView.findViewById(R.id.btnSaveReminderEdit);

        final boolean is24Hour = is24HourMode(this);

        String[] amPmOptions = {
                getString(R.string.reminder_ampm_am),
                getString(R.string.reminder_ampm_pm)
        };
        ArrayAdapter<String> amPmAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, amPmOptions);
        amPmAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spnAmPm.setAdapter(amPmAdapter);

        if (is24Hour) {
            edtHour.setHint(getString(R.string.hint_hour) + " (0-23)");
            if (llAmPmContainer != null) llAmPmContainer.setVisibility(View.GONE);
            spnAmPm.setVisibility(View.GONE);
        } else {
            edtHour.setHint(getString(R.string.hint_hour) + " (1-12)");
            if (llAmPmContainer != null) llAmPmContainer.setVisibility(View.VISIBLE);
            spnAmPm.setVisibility(View.VISIBLE);
        }

        if (isEditMode && currentReminder != null) {
            edtPrefix.setText(currentReminder.getPrefixMessage());
            edtSuffix.setText(currentReminder.getSuffixMessage());
            int h = currentReminder.getHour();
            if (is24Hour) {
                edtHour.setText(String.format(Locale.US, "%02d", h));
            } else {
                int h12 = h % 12;
                if (h12 == 0) h12 = 12;
                edtHour.setText(String.format(Locale.US, "%02d", h12));
                spnAmPm.setSelection(h < 12 ? 0 : 1);
            }
            edtMinute.setText(String.format(Locale.US, "%02d", currentReminder.getMinute()));
        } else {
            Calendar now = Calendar.getInstance();
            int h = now.get(Calendar.HOUR_OF_DAY);
            int m = now.get(Calendar.MINUTE);
            if (is24Hour) {
                edtHour.setText(String.format(Locale.US, "%02d", h));
            } else {
                int h12 = h % 12;
                if (h12 == 0) h12 = 12;
                edtHour.setText(String.format(Locale.US, "%02d", h12));
                spnAmPm.setSelection(h < 12 ? 0 : 1);
            }
            edtMinute.setText(String.format(Locale.US, "%02d", m));
        }

        final AlertDialog editDialog = new AlertDialog.Builder(this)
                .setTitle(isEditMode ? getString(R.string.dialog_reminder_edit_title) : getString(R.string.dialog_reminder_create_title))
                .setView(dialogView)
                .setCancelable(false)
                .create();

        btnCancel.setOnClickListener(v -> {
            editDialog.dismiss();
            showReminderListDialog();
        });

        btnSave.setOnClickListener(v -> {
            String prefix = edtPrefix.getText() != null ? edtPrefix.getText().toString().trim() : "";
            String suffix = edtSuffix.getText() != null ? edtSuffix.getText().toString().trim() : "";

            // 1. Validation: both prefix and suffix cannot be empty
            if (prefix.isEmpty() && suffix.isEmpty()) {
                Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_empty_messages), Toast.LENGTH_SHORT).show();
                return;
            }

            // 2. Hour validation
            String hourStr = edtHour.getText() != null ? edtHour.getText().toString().trim() : "";
            if (hourStr.isEmpty()) {
                String msg = is24Hour ? getString(R.string.toast_reminder_invalid_hour_24) : getString(R.string.toast_reminder_invalid_hour_12);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                return;
            }

            int rawHour;
            try {
                rawHour = Integer.parseInt(hourStr);
            } catch (NumberFormatException e) {
                String msg = is24Hour ? getString(R.string.toast_reminder_invalid_hour_24) : getString(R.string.toast_reminder_invalid_hour_12);
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                return;
            }

            int finalHour;
            if (is24Hour) {
                if (rawHour < 0 || rawHour > 23) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_invalid_hour_24), Toast.LENGTH_SHORT).show();
                    return;
                }
                finalHour = rawHour;
            } else {
                if (rawHour < 1 || rawHour > 12) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_invalid_hour_12), Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean isPm = spnAmPm.getSelectedItemPosition() == 1;
                if (!isPm) { // AM
                    finalHour = (rawHour == 12) ? 0 : rawHour;
                } else { // PM
                    finalHour = (rawHour == 12) ? 12 : rawHour + 12;
                }
            }

            // 3. Minute validation: multiple of 5 required
            String minStr = edtMinute.getText() != null ? edtMinute.getText().toString().trim() : "";
            if (minStr.isEmpty()) {
                Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_invalid_minute), Toast.LENGTH_SHORT).show();
                return;
            }

            int finalMinute;
            try {
                finalMinute = Integer.parseInt(minStr);
            } catch (NumberFormatException e) {
                Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_invalid_minute), Toast.LENGTH_SHORT).show();
                return;
            }

            if (finalMinute < 0 || finalMinute > 59) {
                Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_invalid_minute), Toast.LENGTH_SHORT).show();
                return;
            }

            // 4. Duplicate time check
            List<ReminderItem> allReminders = ReminderManagerHelper.loadReminders(MainActivity.this);
            for (ReminderItem r : allReminders) {
                if (isEditMode && currentReminder != null && r.getId() == currentReminder.getId()) {
                    continue;
                }
                if (r.getHour() == finalHour && r.getMinute() == finalMinute) {
                    Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_duplicate_time), Toast.LENGTH_LONG).show();
                    return;
                }
            }

            // 5. Save or update
            ReminderItem itemToSave = (isEditMode && currentReminder != null) ? currentReminder : new ReminderItem();
            itemToSave.setHour(finalHour);
            itemToSave.setMinute(finalMinute);
            itemToSave.setPrefixMessage(prefix);
            itemToSave.setSuffixMessage(suffix);
            itemToSave.setEnabled(true);

            ReminderManagerHelper.saveOrUpdateReminder(MainActivity.this, itemToSave);

            Toast.makeText(MainActivity.this, getString(R.string.toast_reminder_saved, itemToSave.getFormattedTime(MainActivity.this)), Toast.LENGTH_SHORT).show();
            editDialog.dismiss();
            showReminderListDialog();
        });

        editDialog.show();
    }

    // ==================== AUTO UPDATE IMPLEMENTATION ====================

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String formatFileSize(long bytes) {
        if (bytes <= 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = ("KMGTPE").charAt(exp - 1) + "";
        return String.format(Locale.US, "%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }

    private boolean isNewerVersion(String latestVersion, String currentVersion) {
        if (latestVersion == null || latestVersion.isEmpty()) return false;
        if (currentVersion == null || currentVersion.isEmpty()) return true;

        String cleanLatest = latestVersion.replaceAll("^[vV]", "").trim();
        String cleanCurrent = currentVersion.replaceAll("^[vV]", "").trim();

        String[] latestParts = cleanLatest.split("[.\\-_]");
        String[] currentParts = cleanCurrent.split("[.\\-_]");
        int length = Math.max(latestParts.length, currentParts.length);

        for (int i = 0; i < length; i++) {
            int vLatest = 0;
            int vCurrent = 0;
            if (i < latestParts.length) {
                try {
                    String num = latestParts[i].replaceAll("[^0-9].*", "");
                    if (!num.isEmpty()) vLatest = Integer.parseInt(num);
                } catch (Exception ignored) {}
            }
            if (i < currentParts.length) {
                try {
                    String num = currentParts[i].replaceAll("[^0-9].*", "");
                    if (!num.isEmpty()) vCurrent = Integer.parseInt(num);
                } catch (Exception ignored) {}
            }
            if (vLatest > vCurrent) return true;
            if (vLatest < vCurrent) return false;
        }
        return false;
    }

    private void checkForUpdates(boolean isManual) {
        if (isManual) {
            Toast.makeText(this, getString(R.string.toast_checking_update), Toast.LENGTH_SHORT).show();
        }
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.github.com/repos/smartthinh/time-announcer/releases/latest");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "TimeAnnouncer-App");
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);

                int responseCode = conn.getResponseCode();
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    InputStream is = conn.getInputStream();
                    StringBuilder sb = new StringBuilder();
                    byte[] buffer = new byte[2048];
                    int read;
                    while ((read = is.read(buffer)) != -1) {
                        sb.append(new String(buffer, 0, read));
                    }
                    is.close();

                    JSONObject releaseJson = new JSONObject(sb.toString());
                    String tagName = releaseJson.optString("tag_name", "");
                    String releaseName = releaseJson.optString("name", tagName);
                    String body = releaseJson.optString("body", "");

                    // Find APK asset
                    String apkUrl = "";
                    long apkSize = 0;
                    JSONArray assets = releaseJson.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject asset = assets.getJSONObject(i);
                            String assetName = asset.optString("name", "");
                            if (assetName.toLowerCase().endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url", "");
                                apkSize = asset.optLong("size", 0);
                                break;
                            }
                        }
                    }

                    String currentVersion = "";
                    try {
                        currentVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                    } catch (Exception ignored) {}

                    final String finalApkUrl = apkUrl;
                    final long finalApkSize = apkSize;
                    final String finalTagName = tagName;
                    final String finalReleaseName = releaseName;
                    final String finalBody = body;
                    final String finalCurrentVersion = currentVersion;

                    runOnUiThread(() -> {
                        if (isDestroyed() || isFinishing()) return;
                        if (isNewerVersion(finalTagName, finalCurrentVersion)) {
                            showUpdateDialog(finalTagName, finalReleaseName, finalBody, finalApkUrl, finalApkSize);
                        } else if (isManual) {
                            Toast.makeText(MainActivity.this, getString(R.string.toast_no_update), Toast.LENGTH_SHORT).show();
                        }
                    });
                } else if (isManual) {
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !isFinishing()) {
                            Toast.makeText(MainActivity.this, getString(R.string.toast_update_check_failed), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } catch (Exception e) {
                e.printStackTrace();
                if (isManual) {
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !isFinishing()) {
                            Toast.makeText(MainActivity.this, getString(R.string.toast_update_check_failed), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }

    private String extractLocalizedChangelog(String fullBody, String targetLang) {
        if (fullBody == null || fullBody.trim().isEmpty()) {
            return "";
        }

        String lowerTarget = (targetLang != null) ? targetLang.toLowerCase(Locale.US) : "en";
        Map<String, StringBuilder> sections = new HashMap<>();
        String currentSection = null;

        String[] lines = fullBody.split("\r?\n");
        for (String line : lines) {
            String trimmed = line.trim();
            // Match language code tags like "## [vi]", "[vi]", "### [en] English", etc.
            if (trimmed.matches("(?i)^#{0,4}\\s*\\[[a-z]{2,3}\\].*")) {
                int start = trimmed.indexOf('[');
                int end = trimmed.indexOf(']');
                if (start != -1 && end > start) {
                    currentSection = trimmed.substring(start + 1, end).toLowerCase(Locale.US);
                    if (!sections.containsKey(currentSection)) {
                        sections.put(currentSection, new StringBuilder());
                    }
                    continue; // Skip the tag header line itself
                }
            }

            if (currentSection != null) {
                StringBuilder sb = sections.get(currentSection);
                if (sb != null) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(line);
                }
            }
        }

        // If no language tags were found at all, return the raw body as-is
        if (sections.isEmpty()) {
            return fullBody;
        }

        // 1. Check if the user's current language section exists and is not empty
        if (sections.containsKey(lowerTarget)) {
            String content = sections.get(lowerTarget).toString().trim();
            if (!content.isEmpty()) {
                return content;
            }
        }

        // 2. If app is using another language or if current language section is missing, fallback to English ("en")
        if (sections.containsKey("en")) {
            String content = sections.get("en").toString().trim();
            if (!content.isEmpty()) {
                return content;
            }
        }

        // 3. Fallback to the first available section if "en" is not present
        for (StringBuilder sb : sections.values()) {
            String content = sb.toString().trim();
            if (!content.isEmpty()) {
                return content;
            }
        }

        return fullBody;
    }

    private void showUpdateDialog(String tagName, String releaseName, String body, String apkUrl, long apkSize) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_update, null);
        builder.setView(dialogView);
        builder.setCancelable(false);
        AlertDialog dialog = builder.create();

        TextView tvUpdateTitle = dialogView.findViewById(R.id.tvUpdateTitle);
        LinearLayout llChangelogItems = dialogView.findViewById(R.id.llChangelogItems);
        LinearLayout llDownloadProgress = dialogView.findViewById(R.id.llDownloadProgress);
        ProgressBar pbDownloadProgress = dialogView.findViewById(R.id.pbDownloadProgress);
        TextView tvDownloadPercent = dialogView.findViewById(R.id.tvDownloadPercent);
        TextView tvDownloadBytes = dialogView.findViewById(R.id.tvDownloadBytes);
        Button btnDownloadUpdate = dialogView.findViewById(R.id.btnDownloadUpdate);
        Button btnCancelUpdate = dialogView.findViewById(R.id.btnCancelUpdate);

        String titleText = getString(R.string.dialog_update_title, (releaseName != null && !releaseName.isEmpty()) ? releaseName : tagName);
        tvUpdateTitle.setText(titleText);

        // Extract localized changelog according to current app language
        String changelog = extractLocalizedChangelog(body, currentLanguage);

        // Split changelog by newline: each line is an individual element
        llChangelogItems.removeAllViews();
        if (changelog != null && !changelog.trim().isEmpty()) {
            String[] lines = changelog.split("\r?\n");
            for (String line : lines) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    View spacer = new View(this);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(6)));
                    llChangelogItems.addView(spacer);
                    continue;
                }
                TextView itemTv = new TextView(this);
                itemTv.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                itemTv.setTextSize(14f);
                itemTv.setTextColor(0xFF333333);
                itemTv.setPadding(0, dpToPx(2), 0, dpToPx(2));

                if (trimmed.startsWith("#")) {
                    itemTv.setText(trimmed.replaceAll("^#+\\s*", ""));
                    itemTv.setTypeface(Typeface.DEFAULT_BOLD);
                    itemTv.setTextSize(15f);
                    itemTv.setTextColor(0xFF1976D2);
                    itemTv.setPadding(0, dpToPx(8), 0, dpToPx(4));
                } else {
                    itemTv.setText(trimmed);
                }
                llChangelogItems.addView(itemTv);
            }
        }

        if (apkUrl == null || apkUrl.isEmpty()) {
            btnDownloadUpdate.setEnabled(false);
        }

        btnDownloadUpdate.setOnClickListener(v -> {
            if (apkUrl == null || apkUrl.isEmpty()) {
                Toast.makeText(this, getString(R.string.toast_download_failed), Toast.LENGTH_SHORT).show();
                return;
            }
            btnDownloadUpdate.setVisibility(View.GONE);
            llDownloadProgress.setVisibility(View.VISIBLE);
            pbDownloadProgress.setProgress(0);
            tvDownloadPercent.setText("0%");
            if (apkSize > 0) {
                tvDownloadBytes.setText("0 B / " + formatFileSize(apkSize));
            }

            startDownloadApk(apkUrl, apkSize, pbDownloadProgress, tvDownloadPercent, tvDownloadBytes, dialog);
        });

        btnCancelUpdate.setOnClickListener(v -> {
            isDownloadCancelled = true;
            if (downloadThread != null && downloadThread.isAlive()) {
                downloadThread.interrupt();
            }
            dialog.dismiss();
        });

        dialog.show();
    }

    private void startDownloadApk(String downloadUrl, long expectedSize,
                                  ProgressBar pb, TextView tvPercent, TextView tvBytes,
                                  AlertDialog dialog) {
        isDownloadCancelled = false;
        downloadThread = new Thread(() -> {
            File cacheDir = getCacheDir();
            File apkFile = new File(cacheDir, "update.apk");
            if (apkFile.exists()) {
                apkFile.delete();
            }

            InputStream input = null;
            FileOutputStream output = null;
            HttpURLConnection conn = null;

            try {
                String currentUrl = downloadUrl;
                int redirects = 0;
                while (redirects < 8) {
                    URL url = new URL(currentUrl);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "TimeAnnouncer-App");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.connect();

                    int code = conn.getResponseCode();
                    if (code == HttpURLConnection.HTTP_MOVED_PERM || code == HttpURLConnection.HTTP_MOVED_TEMP
                            || code == 307 || code == 308) {
                        String newUrl = conn.getHeaderField("Location");
                        if (newUrl != null) {
                            currentUrl = newUrl;
                            redirects++;
                            conn.disconnect();
                            continue;
                        }
                    }
                    break;
                }

                long totalBytes = conn.getContentLength();
                if (totalBytes <= 0) {
                    totalBytes = expectedSize;
                }
                final long finalTotal = totalBytes;

                input = conn.getInputStream();
                output = new FileOutputStream(apkFile);

                byte[] data = new byte[8192];
                long downloadedBytes = 0;
                int count;
                long lastUpdateTime = 0;

                while ((count = input.read(data)) != -1) {
                    if (isDownloadCancelled || Thread.currentThread().isInterrupted()) {
                        apkFile.delete();
                        return;
                    }
                    output.write(data, 0, count);
                    downloadedBytes += count;

                    long now = System.currentTimeMillis();
                    if (now - lastUpdateTime > 50 || downloadedBytes == finalTotal) {
                        lastUpdateTime = now;
                        final long curDownloaded = downloadedBytes;
                        final int percent = (finalTotal > 0) ? (int) ((curDownloaded * 100) / finalTotal) : 0;
                        runOnUiThread(() -> {
                            if (!isDestroyed() && !isFinishing() && dialog.isShowing()) {
                                pb.setProgress(percent);
                                tvPercent.setText(percent + "%");
                                if (finalTotal > 0) {
                                    tvBytes.setText(formatFileSize(curDownloaded) + " / " + formatFileSize(finalTotal));
                                } else {
                                    tvBytes.setText(formatFileSize(curDownloaded));
                                }
                            }
                        });
                    }
                }

                output.flush();

                runOnUiThread(() -> {
                    if (!isDestroyed() && !isFinishing()) {
                        pb.setProgress(100);
                        tvPercent.setText("100%");
                        if (dialog.isShowing()) {
                            dialog.dismiss();
                        }
                        installApk(apkFile);
                    }
                });

            } catch (Exception e) {
                e.printStackTrace();
                if (!isDownloadCancelled) {
                    runOnUiThread(() -> {
                        if (!isDestroyed() && !isFinishing()) {
                            Toast.makeText(MainActivity.this, getString(R.string.toast_download_failed), Toast.LENGTH_SHORT).show();
                            if (dialog.isShowing()) {
                                dialog.dismiss();
                            }
                        }
                    });
                }
            } finally {
                try {
                    if (output != null) output.close();
                    if (input != null) input.close();
                } catch (Exception ignored) {}
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
        downloadThread.start();
    }

    private void installApk(File apkFile) {
        if (apkFile == null || !apkFile.exists()) {
            Toast.makeText(this, getString(R.string.toast_download_failed), Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(this, getString(R.string.toast_permission_install_required), Toast.LENGTH_LONG).show();
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                startActivity(permIntent);
                return;
            }
        }

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Uri apkUri = GenericFileProvider.getUriForFile(apkFile);
            intent.setDataAndType(apkUri, "application/vnd.android.package-archive");
        } else {
            intent.setDataAndType(Uri.fromFile(apkFile), "application/vnd.android.package-archive");
        }

        try {
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, getString(R.string.toast_download_failed), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopDialogCountdown();
        stopPreviewSound();
        stopAlarmPreview();
        stopVoicePreview();
        previewTtsVolumeCtrl.release();
        if (timerTickReceiver != null) {
            try {
                unregisterReceiver(timerTickReceiver);
            } catch (Exception ignored) {}
            timerTickReceiver = null;
        }
        if (previewTts != null) {
            final TextToSpeech ttsToShutdown = previewTts;
            previewTts = null;
            new Thread(() -> {
                try {
                    ttsToShutdown.stop();
                    ttsToShutdown.shutdown();
                } catch (Exception ignored) {}
            }).start();
        }
        bgExecutor.shutdown();
        isDownloadCancelled = true;
        if (downloadThread != null && downloadThread.isAlive()) {
            downloadThread.interrupt();
        }
    }

    static class SoundItem {
        String name;
        String path;
        boolean isAsset;

        SoundItem(String name, String path, boolean isAsset) {
            this.name = name;
            this.path = path;
            this.isAsset = isAsset;
        }
    }
}
