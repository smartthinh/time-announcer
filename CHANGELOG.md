# Changelog - Time Announcer

All notable changes, new features, and improvements for **Time Announcer** are documented in this file.

---

## [Unreleased]

### Added
- **Shake to Speak Time:**
  - Shake your phone gently to hear the current time read out loud anytime, without needing to unlock or look at the screen.
  - Easily adjust shake sensitivity with 4 simple levels: Low, Medium, High, and Very High.
  - Test shake sensitivity directly inside the settings window to find the level that feels best for you.
  - Plays your selected sound and vibrates together with reading the time whenever sound or vibration is enabled.
- **Smart Reminder Priority:**
  - When an hourly reminder is set for the same time as a regular announcement, the app automatically prioritizes reading your reminder message and time.
  - Shaking the phone at the time of a reminder also reads your reminder message.
  - Reminders fully support your chosen chime sound and vibration settings.
- **Custom Hourly Reminders:**
  - Schedule spoken voice reminders for specific hours and minutes throughout the day.
  - Configure custom messages to be spoken before and/or after the time announcement.
  - Supports any minute from 0 to 59 without restrictions.
  - Adaptive 12-hour (with AM/PM selector) and 24-hour format support.
  - Interactive reminder list with individual ON/OFF toggle switches, tap to edit, and long-press multi-select to batch delete.
  - Automatically paused while custom voice packs are active to ensure proper playback.
- **Time Format Selection:**
  - Added a "Time format" button on the main screen with options for 12-hour format, 24-hour format, and System default.
  - Time announcements and list displays dynamically format according to the selected preference.

### Changed
- **Improved Speech Volume & Amplification:**
  - The default 50% position on the speech volume slider now matches 100% of your selected system audio channel volume directly.
  - Sliding above 50% amplifies the voice and announcement sound even louder when you need extra volume.
- **More Reliable Background & Post-Reboot Voice Playback:**
  - Improved how the app restores and reconnects to your voice engine after restarting your phone or after long idle periods.
- **Simultaneous Sound & Time Speech:**
  - When announcement sound is enabled, the chime starts playing 500 ms ahead and continues alongside the spoken time or reminder instead of making you wait for the chime to finish first.
- **Always-Visible Options on Main Screen:**
  - Sound, vibration, custom voice checkboxes (along with their setup buttons when checked), and the "Hourly reminders" button now remain visible on the main screen even when "Auto speak time" is turned off.
- **Faster and Smoother Experience:**
  - Tapping buttons, turning options on or off, and testing voices now react instantly and feel much smoother throughout the app.
- **More Natural and Concise Time Announcements:**
  - Removed "Bây giờ là" from the beginning and "đúng" from the end of time announcements (e.g., announces "5 giờ" or "5 giờ 15 phút").
- **Dynamic Voice Test Button:**
  - In TTS settings, tapping the "Test voice" button now speaks the device's current live time instead of a static sample text.

### Fixed
- **Duplicate Full-Screen Intent Permission Requests on Android 14+:**
  - Resolved an issue where the system full-screen intent permission screen opened twice consecutively, requiring pressing the back button twice to return to the app. Now opens once and returns immediately.

---

## [Version 1.2] - 2026-11-27

### Added
- **Countdown Timer:** Added a comprehensive timer feature accessible via the "Timer" button on the main screen:
  - **Create and Configure Timers:** Set timer name, duration in minutes, optional completion message spoken via TTS, sound playback toggle with bundled sounds and device storage audio picker, and vibration toggle.
  - **Intuitive Controller Dialog:** Displays real-time countdown with dynamic controls (Start, Pause, Resume, and End permanently) and smooth real-time ticker synchronization.
  - **Interactive Timer Manager:** Displays all saved timers, supports long-press multi-select mode with "Select all", "Delete", and an "Edit" button that dynamically appears only when exactly one timer is selected.
  - **Full Alert Experience:** Loops audio and continuous vibration upon completion, speaks custom messages via TTS, wakes the screen with an alarm-style alert dialog featuring "Restart" ("Bấm lại") to repeat the countdown and "Dismiss" ("Tắt") to stop, and automatically silences after 1 minute (shorter than the alarm's 10 minutes).
  - **Quick Return & Notification Controls:** Tapping the ongoing notification or the "Timer" button on the main screen opens directly into the active timer controller dialog. Convenient action buttons ("Pause", "Resume", "End") on the status bar notification allow controlling the countdown without opening the app.
- **Custom Voice Pack Support:** Import and use personalized voice recordings via .zip packages containing `hour`, `hourly`, and `minutes` folders. If a descriptor JSON file is not included, the package automatically adopts the ZIP file name as its display name. Easily select, preview, or delete voice packs, and enjoy seamless, natural gapless time speech without pauses between hours and minutes.
- **Vibration with Time Announcements:** Added a dedicated "Vibrate with announcement" checkbox on the main screen (visible when auto-speak is enabled). When checked, the device vibrates each time an announcement triggers; unchecked by default.
- **Alarm Sound & Vibration Toggles:** Added independent "Sound" and "Vibrate" checkboxes in the alarm dialog. Alarms can now ring with audio, vibrate in a continuous rhythmic pattern, or both. The ringtone picker automatically hides when sound is disabled.
- **Always-Visible TTS Settings Button:** The "TTS engine settings" button is now permanently visible on the main screen, allowing Text-to-Speech configuration at any time.

### Changed
- **Optimized UI Responsiveness:** Eliminated stutter and delays when toggling checkboxes or selecting options in dialogs for instant, fluid interactions.
- **Simplified Alarm Day Selection:** Removed the "Every day" button from the alarm repeat days dialog, keeping the interface clean and letting users check only the desired individual days directly.
- **Removed Auto-Speak Toggle Popups:** Removed the notification toast messages when turning "Auto speak time" on or off for a quieter, smoother user experience.
- **Higher Speech Rate Support:** Speech rate can now be adjusted up to 5.0x with smooth slider increments.
- **Clean Slider Labels:** Streamlined the speech rate, pitch, and speech volume slider labels without redundant numbers or percentage tags for improved clarity and screen reader compatibility.

### Fixed
- **Time Announcements After Reboot:** Automatic time announcements now reliably resume after powering on or restarting the device, without needing to toggle the setting off and on.
- **Alarm Reliability Across Reboots and Screen-Off:** All enabled alarms automatically restore on boot (including Direct Boot before first unlock) and trigger accurately on time during deep sleep and screen-off.

---

## [Version 1.1] - 2026-11-25

A major update adding a comprehensive Alarm Clock feature, seamless permission handling on first launch, automatic in-app updates, and a cleaner user interface.

### New Features:
- **Full-Featured Alarm Clock:**
  - **Accurate Alarm Scheduling:** Easily set hours and minutes. When creating a new alarm, the current device time is automatically filled in for you.
  - **Input Validation:** Automatically prevents typing invalid times (limits hours to 0–23 and minutes to 0–59, instantly clearing invalid entries).
  - **Smart Snooze & Repeat Controls:** Customize the maximum number of snooze repetitions (default: 3 times) and the snooze interval in minutes (default: 5 minutes).
  - **Voice Announcements (Text-to-Speech):** Optionally enter a custom message (e.g., *"Time to wake up and get ready"*). When the alarm rings, your TTS engine reads the message aloud continuously with a 1-second pause between readings.
  - **Flexible Repeat Days:** Includes an easy-to-use **Every day** button to select all days with one tap, or check individual days from Monday to Sunday (automatically selects today by default).
  - **Rich Ringtone Options:** Choose from all default system alarm ringtones with instant playback preview, or pick any music file from your device internal storage.
  - **Continuous Melody Looping:** Ringtones repeat seamlessly while ringing so the audio never stops unexpectedly.
  - **10-Minute Auto-Silence:** If an alarm is left unattended, it automatically silences after 10 minutes to protect your battery and device speakers.
  - **Intuitive Ringing Screen:** Displays large, legible time with two clear action buttons: **Snooze** (to ring again later) and **Dismiss** (to turn off the alarm completely).

- **Interactive Alarm Manager:**
  - View all your scheduled alarms in a neat list with individual ON/OFF toggle switches.
  - Tap any alarm to view and edit its settings (smoothly returning to the alarm list once saved or canceled).
  - Long-press any alarm to switch into multi-select mode with checkboxes, allowing you to select all and batch-delete alarms easily.

- **Automatic Permission Request on First Launch:**
  - When opening the app for the first time, necessary permissions (notifications, battery optimization exemption, and exact alarms) are requested automatically. You no longer need to find and enable the "Auto speak time" checkbox first to grant them.

- **Automatic Alarm Recovery After Reboot:**
  - All enabled alarms are automatically rescheduled whenever you restart your device.

- **In-App GitHub Auto-Update:**
  - **Automatic Check on Startup:** The app now automatically checks for updates quietly in the background whenever you open it. If a newer version is found, an update window will appear to let you know.
  - **Manual Check:** You can also manually check for updates at any time by tapping the **Check for updates** button on the main screen.
  - **Clear Update Details:** When an update is available, you can read what is new line-by-line right inside the app before choosing to update.
  - **One-Tap Download & Install:** Download updates directly with a smooth 0% to 100% progress bar, and automatically open the installer as soon as the download finishes.

### UI & Usability Improvements:
- **Streamlined Main Screen:** Simplified the main screen by combining alarm creation and management into a single, clean **"Set alarm"** button, and added the dedicated **"Check for updates"** button.
- **Cleaner About Dialog:** Removed hardcoded version numbers from the About description in both English and Vietnamese for a cleaner, unified presentation.
- **Inline Input Hints:** Removed redundant label text lines above input fields and embedded labels directly inside the fields as hints (Hour, Minute, Snooze repeats, etc.), creating a much cleaner interface.
- **Updated Documentation & Translations:** Updated the User Guide, About dialogs, and `README.md` with full English and Vietnamese localization.

---

## [Version 1.0] - 2026-11-24

Initial release of the Time Announcer application.

### Key Features:
- **Automatic Voice Time Announcements:** Periodically announces the current time using Text-to-Speech without needing to look at or unlock your phone.
- **Customizable Intervals:** Choose announcement frequency every 5, 10, 15, 20, 30, or 60 minutes (top of the hour).
- **24-Hour Checklist:** Select which hours of the day (from 0 to 23) should trigger announcements, keeping your night hours quiet.
- **Text-to-Speech Customization:**
  - Detects all TTS engines installed on your device (Google Speech Services, Samsung TTS, Vocalizer, etc.).
  - Filters voices to match your device current system language.
  - Fine-tune speech rate, pitch, and speech volume up to 100%.
- **5 Audio Channels:** Route audio through Media, Ring, Alarm, Accessibility, or Notification volume streams.
- **Announcement Chime Sounds:** Play optional chimes before time announcements, including 18 bundled chime sounds or custom audio files from internal storage.
- **Reliable Background Service:** Operates as a foreground service with battery optimization exemption to prevent the OS from terminating it when the screen is locked.
- **Multilingual Support:** Clean bilingual support in English and Vietnamese.
