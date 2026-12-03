# Time Announcer

An open-source Android application that speaks the current time out loud automatically or with a gentle shake, reminds you of daily tasks, and provides an easy-to-use alarm clock and countdown timer.

## Overview

Time Announcer is built for anyone who wants to keep track of time without having to pick up or look at their phone screen. Whether you are working, studying, cooking, exercising, or resting, the app lets you hear the exact time on schedule, whenever you shake your phone, or together with personalized voice reminders.

In addition, Time Announcer includes a complete Alarm Clock and Countdown Timer with spoken announcements, flexible repeat schedules, custom sounds, and vibration—all designed to keep running reliably even when your screen is off or after you restart your phone.

## Key Features

- **Auto Speak Time:** Automatically announces the current time in the background at your chosen schedule.
- **Configurable Intervals:** Choose how often the time is spoken within each hour: every **5, 10, 15, 20, 30, or 60 minutes**.
- **Selective Announcement Hours:** Pick the exact hours of the day (0 to 23) when announcements are active so your sleeping or quiet hours stay undisturbed.
- **Shake to Speak Time:** Gently shake your phone anytime—even without looking at the screen—to hear the current time read aloud. Includes 4 simple sensitivity levels (**Low**, **Medium**, **High**, **Very High**) with live shake testing inside the settings dialog, plus optional chime sound and vibration.
- **Custom Hourly Reminders:** Schedule personalized voice reminders for any hour and minute (0–59) with custom messages spoken before and/or after the time. Supports 12-hour (AM/PM) and 24-hour formats, ON/OFF switches, tap-to-edit, and long-press multi-select deletion. When a reminder shares the same time as a regular announcement or when you shake your phone at that minute, your reminder automatically takes priority.
- **Time Format Selection:** Switch easily between **12-hour**, **24-hour**, or **System default** from the main screen. Spoken announcements, alarms, and reminders automatically adapt to your choice.
- **Voice & Sound Customization:**
  - Choose from any speech engine installed on your phone and voices matching your system language.
  - Adjust reading speed (0.5x up to 5.0x), voice pitch, and speech volume.
  - **Smart Volume Amplification:** The default **50%** slider position matches **100%** of your selected audio channel volume; sliding above 50% amplifies both the voice and chime sound even louder.
  - Route audio through 5 independent channels: **Media**, **Ring**, **Alarm**, **Accessibility**, or **Notification**.
  - **Simultaneous Sound & Voice:** Enable chime playback to play one of 18 built-in chimes (or your own audio file from device storage) starting 500 ms ahead and continuing smoothly alongside the spoken time.
  - **Vibrate with Announcement:** Optional vibration whenever an announcement, reminder, or shake check triggers.
- **Custom Voice Packs:** Import your own recorded voice packs (`.zip` files containing `hour`, `hourly`, and `minutes` folders) for natural, seamless spoken time without pauses.
- **Countdown Timer:**
  - Create timers with custom names, duration in minutes, optional completion voice message, sound (built-in or device storage), and vibration.
  - Live countdown controller with **Start**, **Pause**, **Resume**, and **End permanently**, plus quick control buttons directly on the notification bar.
  - Long-press multi-select manager to edit or delete timers, and a full-screen completion alert with **Restart** and **Dismiss** buttons (auto-silences after 1 minute).
- **Full-Featured Alarm Clock:**
  - Set alarms with hours (0–23) and minutes (0–59), customizable snooze count and snooze interval, optional voice message read aloud while ringing, and repeat days (Monday–Sunday).
  - Independent **Sound** and **Vibrate** switches, system or custom storage ringtones with continuous looping, 10-minute auto-silence protection, and an interactive alarm list with ON/OFF toggles and multi-select deletion.
- **In-App Updates & Bilingual Support:** Automatically checks for updates on startup (or manually anytime), and supports full **English** and **Vietnamese** interfaces.

## Requirements

- **Operating System:** Android 5.0 (API level 21) or higher
- **Target SDK:** Android 14 (API level 34)
- **Package Name:** `com.smartthinh.timeannouncer`
- **Text-to-Speech:** A working voice engine installed on the device (such as Google Speech Services or Samsung TTS)

## How to Use

### 1. Granting Permissions on First Launch
When you open the app for the first time, allow the requested permissions one by one (Notifications, Unrestricted Battery / Battery Optimization Exemption, Exact Alarms, and Full-Screen Alerts). This keeps the app from being put to sleep by the phone and ensures announcements, alarms, and timers run accurately even when the screen is off or after a restart.

### 2. Auto Speak Time
Check **Auto speak time** to turn on scheduled background time announcements:
- **Announcement interval:** Choose **5, 10, 15, 20, 30, or 60 minutes** (e.g., 15 minutes announces at :00, :15, :30, and :45).
- **Hours to announce:** Pick which hours of the day (0:00 to 23:00) you want to hear announcements, and leave nighttime hours unchecked for quiet sleep.

### 3. Shake to Speak Time
Check **Shake to speak time** if you want to check the time anytime by gently shaking your phone:
- Tap **Shake sensitivity** to pick between **Low**, **Medium**, **High**, or **Very High**.
- While the sensitivity window is open, you can shake your phone right away to feel and test the sensitivity before saving.

### 4. Sound, Vibration & Custom Voice Options
These options are always available on the main screen and work for Auto Speak Time, Shake to Speak Time, and Hourly Reminders:
- **Play sound with announcement:** Turn on to play a chime 500 ms ahead and alongside the spoken time. Tap **Sound** to pick a built-in chime or an audio file from your phone.
- **Vibrate with announcement:** Turn on to have your phone vibrate whenever a time announcement or reminder triggers.
- **Use custom voice announcement:** Turn on and tap **Custom voice announcement** to import `.zip` voice packs, preview them, select your active pack, or delete old packs. *(Note: Hourly reminders pause automatically while a custom voice pack is active.)*

### 5. Hourly Reminders
Tap **Hourly reminders** on the main screen to manage spoken reminders throughout the day:
- Tap **Create reminder**, enter the hour and minute (0–59), and write a message to speak before and/or after the time (for example: *"Time to drink water"*).
- Toggle individual reminders ON or OFF anytime, tap a reminder to edit it, or long-press to select and delete multiple reminders.
- If a reminder happens at the same minute as a regular announcement (or when you shake your phone at that time), the app prioritizes reading your reminder along with your sound and vibration settings.

### 6. TTS Engine Settings
Tap **TTS engine settings** anytime on the main screen to customize your voice:
- Select your preferred voice engine and voice matching your language.
- Adjust **Speech rate** (0.5x to 5.0x) and **Pitch**.
- Adjust **Speech volume**: **50%** (default) matches 100% of your selected audio channel volume; sliding higher than 50% amplifies the sound even louder.
- Choose the **Audio stream** (Media, Ring, Alarm, Accessibility, or Notification) and tap **Test voice** to hear the current time spoken with your settings.

### 7. Time Format & Language
- Tap **Time format** on the main screen to switch between **12-hour format**, **24-hour format**, or **System default**.
- Tap **Language** to switch between **English** and **Tiếng Việt**.

### 8. Setting & Managing Alarms
Tap **Set alarm** on the main screen to view and manage your alarms:
- Toggle any alarm ON/OFF, tap to edit, or long-press to select and delete multiple alarms.
- Tap **Set alarm** inside the list to create a new alarm with hour/minute, snooze repeats and interval, optional spoken message, repeat days, independent **Sound** and **Vibrate** switches, and system or custom ringtone.
- When ringing, tap **Snooze** to delay or **Dismiss** to turn off (auto-silences after 10 minutes if left untouched).

### 9. Using the Countdown Timer
Tap **Timer** on the main screen to create and control countdown timers:
- Tap **Create timer** to set a name, duration in minutes, optional completion message, sound, and vibration.
- Tap any timer to **Start**, **Pause**, **Resume**, or **End permanently**, or control it right from the status bar notification.
- Long-press any timer to select multiple timers to delete, or select one timer to edit it.
- When finished, the alert screen lets you **Restart** immediately or **Dismiss** (auto-silences after 1 minute).

### 10. Updates & Information
- Tap **Check for updates** anytime to look for newer versions (the app also checks automatically on launch), read what's new, and install directly.
- Tap **About** to view the overview, User guide, GPL v3 License, and GitHub source code.

## Project Structure

```text
time-announcer/
├── app/
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           ├── assets/
│           │   └── sounds/                  # Built-in chime audio assets
│           ├── java/
│           │   └── com/
│           │       └── smartthinh/
│           │           └── timeannouncer/
│           │               ├── AlarmAlertActivity.java
│           │               ├── AlarmItem.java
│           │               ├── AlarmManagerHelper.java
│           │               ├── AlarmReceiver.java
│           │               ├── AlarmService.java
│           │               ├── BootReceiver.java
│           │               ├── CustomVoiceManager.java
│           │               ├── GenericFileProvider.java
│           │               ├── MainActivity.java
│           │               ├── ReminderItem.java
│           │               ├── ReminderManagerHelper.java
│           │               ├── ReminderReceiver.java
│           │               ├── TimeAnnouncementReceiver.java
│           │               ├── TimeAnnouncementService.java
│           │               ├── TimerAlertActivity.java
│           │               ├── TimerItem.java
│           │               ├── TimerManagerHelper.java
│           │               ├── TimerReceiver.java
│           │               └── TimerService.java
│           └── res/
│               ├── layout/
│               │   ├── activity_main.xml
│               │   ├── dialog_about.xml
│               │   ├── dialog_alarm_alert.xml
│               │   ├── dialog_alarm_days.xml
│               │   ├── dialog_alarm_edit.xml
│               │   ├── dialog_alarm_list.xml
│               │   ├── dialog_custom_voice.xml
│               │   ├── dialog_custom_voice_item.xml
│               │   ├── dialog_reminder_edit.xml
│               │   ├── dialog_reminder_list.xml
│               │   ├── dialog_timer_alert.xml
│               │   ├── dialog_timer_controller.xml
│               │   ├── dialog_timer_edit.xml
│               │   ├── dialog_timer_list.xml
│               │   ├── dialog_tts_settings.xml
│               │   ├── dialog_update.xml
│               │   ├── item_alarm.xml
│               │   ├── item_reminder.xml
│               │   └── item_timer.xml
│               ├── values/
│               │   └── strings.xml          # English resources
│               ├── values-vi/
│               │   └── strings.xml          # Vietnamese resources
│               └── xml/
│                   └── file_paths.xml
├── sounds/                                  # Audio source files
├── build_apk.bat
├── build_apk.py
├── CHANGELOG.md
├── .gitignore
└── README.md
```

## Permissions Used

- `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: Requests exemption from battery saving so background announcements and shake detection stay active.
- `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`: Allows the background announcer, alarm, and timer services to play audio reliably.
- `android.permission.WAKE_LOCK`: Keeps the device awake briefly while speaking time or ringing alerts.
- `android.permission.POST_NOTIFICATIONS`: Shows background service status notifications and alarm/timer alerts on Android 13+.
- `android.permission.SCHEDULE_EXACT_ALARM` & `android.permission.USE_EXACT_ALARM`: Ensures exact timing for announcements, reminders, alarms, and countdown timers.
- `android.permission.VIBRATE`: Enables vibration for announcements, shake feedback, alarms, and timers.
- `android.permission.RECEIVE_BOOT_COMPLETED`: Restores active announcements, reminders, alarms, and running timers after restarting your phone.
- `android.permission.USE_FULL_SCREEN_INTENT`: Displays full-screen alarm and timer alerts over the lock screen.
- `android.permission.INTERNET` & `android.permission.REQUEST_INSTALL_PACKAGES`: Checks for, downloads, and installs in-app updates from GitHub Releases.

## License

This project is licensed under the GNU General Public License v3 (GPL v3).

You are free to use, study, modify, and distribute this software. Under the terms of the GPL v3 license, any redistributed or modified versions of this application must also be made open source under the same GPL v3 license, with all original copyright notices preserved.
