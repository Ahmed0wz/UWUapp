# UWU Calendar

> **Vibe-coded.** This entire project was built with AI assistance. I'm not going to pretend otherwise or justify it — the result speaks for itself.

A personal productivity calendar for Android with prayer times, an equation-challenge alarm system, journaling, task management, and a fully customizable theme engine.

Built with Capacitor — vanilla JS front end, Java back end. No frameworks, no bundler.

---

## Features

**Calendar**
- Week, 3-day, month, and year views
- Dual Gregorian / Hijri calendar with moon-sighting offset adjustments
- Prayer times in the schedule (Fajr, Dhuhr/Jumu'ah, Asr, Maghrib, Isha)
- Events anchored to prayer times with minute offsets
- Custom repeat rules: daily, weekly, monthly (day-of-month or Nth weekday), yearly, weekdays, custom interval
- Overlapping events shown side-by-side
- Multiple calendars with color coding

**Alarm System**
- Equation-challenge alarms — solve math before the alarm stops
- 24 equation types across 5 groups: Arithmetic, Algebra, Geometry, Physics, Other
- Physics problems with canvas-drawn diagrams (v-t graphs, circuits)
- Per-equation countdown timer, gentle wake (volume ramp), wake-up check, safety stop
- Alarms linked to calendar events or standalone
- Survives device reboot via device-protected storage + boot receiver
- Ringtone picker, custom alarm wallpaper

**Tasks**
- Four periods: Day, Week, Month, Year
- Points per task, drag to reorder, swipe to delete
- Forgotten tasks recovery

**Journal & Score**
- Daily journal with title, content, and score expression
- Variables system: define named values, use them in score formulas
- Score aggregated across day, week, month, year, all-time
- Journal streak tracking

**Themes & Customization**
- 19 preset themes — standard and animated gradient
- Custom theme creator: pick colors, generate a theme, save it
- Custom gradient themes: pick 4 colors + accent, auto-generates all gradient variables
- Custom CSS editor: paste any CSS, it overrides the entire app UI

**Sync & Accounts**
- Firebase Firestore sync with AES-GCM 256-bit encryption
- Multiple local accounts, each isolated
- Real-time sync across devices

**Widgets**
- Events widget (today's events + all-day events)
- Tasks widget (progress bar + checklist with tap-to-complete)
- Score widget (±5 buttons, variables list)
- Journal widget (today's entry + streak)

**Language**
- Full Arabic and English support
- RTL layout for Arabic

---

## Installation

### Requirements

- Android Studio (Hedgehog or later)
- Node.js 18+
- Java 17+

### Setup

```bash
git clone https://github.com/ahmed0wz/UWU.git
cd UWU
npm install
```

### Run locally (web)

```bash
python -m http.server 8000
```

Open `http://localhost:8000` in your browser. Most features work in the browser except native ones (alarms, ringtone picker, widgets).

### Build for Android

```bash
npx cap sync android
npx cap open android
```

Then build from Android Studio, or:

```bash
cd android
./gradlew assembleDebug        # debug APK
./gradlew assembleRelease      # release APK (needs signing config)
./gradlew installDebug         # install directly to connected device
```

### Firebase Setup (optional — needed for sync)

1. Create a Firebase project at console.firebase.google.com
2. Add an Android app with package `com.ahmed.uwucalendar`
3. Download `google-services.json` and place it in `android/app/`
4. Enable Firestore in the Firebase console
5. In the app, go to Settings → Sync and enter your gate code and sync code

Without Firebase, the app works fully offline.

---

## Project Structure

```
www/
  index.html          — single-page app shell
  styles.css          — all styling (Tailwind CDN + custom classes)
  manifest.json       — PWA manifest
  sw.js               — service worker
  js/
    constants.js      — themes, translations, storage keys, config
    state.js          — global state, prayer time API, date helpers
    hijri.js          — Umm al-Qura Hijri calendar
    storage.js        — all data persistence, user management
    data.js           — theme system, calendar management, theme editor
    events-modal.js   — event creation/editing, repeat system
    events-ui.js      — event rendering, details panel
    views.js          — week/month/year/day views, mini calendar
    tasks.js          — task panel, journal, score, header badges
    navigation.js     — view switching, background settings
    settings.js       — account settings, search, export/import
    notifications.js  — alarm scheduling bridge
    alarms.js         — alarm panel, alarm edit screen
    sync.js           — Firebase sync, back handler, app init

android/
  app/src/main/java/com/ahmed/uwucalendar/
    MainActivity.java
    AlarmPlugin.java
    AlarmActivity.java
    AlarmReceiver.java
    AlarmRescheduleService.java
    BootReceiver.java
    WakeUpCheckReceiver.java
    WakeUpDismissReceiver.java
    RingtonePickerActivity.java
    BgPickerActivity.java
    WidgetPlugin.java
    WidgetData.java
    EventsWidget.java / TasksWidget.java / ScoreWidget.java / JournalWidget.java
    ...
```

---

## Customization

The app is designed to be configurable without touching code. From the theme picker:

- **Preset themes** — 19 options including Nord, Gruvbox, Tokyo Night, Catppuccin, Dracula, and animated gradient themes
- **Create theme** — pick colors with a color picker, preview live, save
- **Create gradient theme** — pick 4 colors + accent, generates animated full-app gradient
- **Custom CSS** — write any CSS, applied on top of any theme with full specificity

For deeper customization, clone the repo and edit `styles.css`, `constants.js`, or any JS file. There is no build step for the web layer — changes are live immediately.

---

## PWA

The app is also available as a PWA at [https://ahmed0wz.github.io/UWU/](https://ahmed0wz.github.io/UWU/)

Native features (alarms, widgets, ringtone picker) are Android-only. Everything else works in the browser.

---

## Technical Reference

See [CLAUDE.md](CLAUDE.md) for the full technical reference — architecture, data models, alarm intent chain, known bugs, and contributor gotchas.

---

## License

MIT — see [LICENSE](LICENSE)

---

*Built in Makkah, Saudi Arabia. Vibe-coded with AI from start to finish — 18,000+ lines, one conversation.*
