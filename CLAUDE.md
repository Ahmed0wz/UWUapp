# CLAUDE.md — UWU Calendar

Definitive reference for the UWU Calendar codebase. Reflects the current source
files exactly; supersedes all earlier documentation (HANDOFF_FULL.md, essay.txt,
CHANGES.txt, previous CLAUDE.md).

---

## Project Overview

UWU Calendar is a native Android calendar + productivity app built with
Capacitor (vanilla JS front end, Java back end). Features: dual Gregorian/Hijri
calendar, prayer time integration, equation-challenge alarm system, journaling,
four-period task management, a programmable scoring engine, 12 themes, Firebase
cloud sync, and 4 Android home screen widgets. Full Arabic/English bilingual
support throughout.

- **Package:** `com.ahmed.uwucalendar`
- **Firebase project:** `a-great-calendar`
- **Live PWA:** https://ahmed0wz.github.io/UWU/

---

## Commands

```bash
# Serve the web app locally (no build step needed)
python -m http.server 8000

# After editing any web file, sync to Android
npx cap sync android

# Open in Android Studio
npx cap open android

# Android builds
cd android
./gradlew build           # debug
./gradlew assembleRelease # release APK
./gradlew installDebug    # install to connected device
```

Java/XML changes go directly into the Android project — no `cap sync` needed
for those.

---

## Architecture & Stack

| Layer | Technology |
|-------|-----------|
| Web front end | Vanilla JS (no bundler, no ES modules), Tailwind CSS via CDN |
| Bridge | Capacitor 8 |
| Native back end | Java (AndroidX) |
| Storage | `localStorage` (WebView) for all user data; device-protected SharedPreferences for alarm boot data |
| Sync | Firebase Firestore, AES-GCM 256-bit encryption |

All JS files are plain `<script>` tags in global scope loaded in the order
listed below. There is no bundler.

---

## JS Module Map (`www/js/`)

Load order matches this table top-to-bottom.

| File | Contents |
|------|----------|
| `constants.js` | `STORAGE_KEYS`, `TRANSLATIONS`, `t()`, `applyLanguage()`, `CALENDAR_COLORS`, `DEFAULT_CALENDARS`, `THEMES`, `THEME_NAMES_AR`, `PRAYER_NAMES` |
| `state.js` | Global `state` object, `events` array, DOM helpers (`$`, `showEl`, `hideEl`), `dateToLocalString()`, `todayLocalString()`, prayer time API (`fetchPrayerTimings`, `getPrayerTimings`, `savePrayerTimesCache`, `loadPrayerTimesCache`), `getPrayerTimeInMinutes()`, `minutesToTimeString()`, `islamicMonths` array, `_resizeState` |
| `hijri.js` | Umm al-Qura table, `toHijri()`, `toHijriArithmetic()`, Hijri calendar rendering, moon-sighting offset management |
| `storage.js` | `saveToStorage` / `loadFromStorage` / `removeFromStorage`, all per-feature save/load functions, user management, `loadAllData()`, `saveAllData()`, location settings, score calculators (`calcDayTotal`, `calcDayTaskPts`, `calcDayEventPts`), `fmtScore()` |
| `data.js` | Event/theme/background/calendar persistence, `applyTheme()`, theme picker UI, calendar management UI |
| `events-modal.js` | Event creation/edit modal (`openModal()`), prayer anchor UI, custom repeat sheet, `getRepeatDatesInWindow()`, `isRepeatOccurrence()`, `getEventsForDate()`, `resolvePrayerTimesSync()`, `getNthWeekdayOfMonth()`, `getNthWeekdayInfo()` |
| `events-ui.js` | Event details panel, edit-series modal, event DOM rendering, overlap layout |
| `views.js` | Week, Month, Year, Day views; mini calendar; `calcMonthTotal()`, `calcYearTotal()`, `calcAllTimeTotal()`, `calcHijriMonthTotal()` |
| `tasks.js` | Header score badges, task panel, forgotten tasks, journal editor, score editor, `getWeekTotal()` |
| `navigation.js` | `switchView()`, prev/next/today, date-jump picker, background settings |
| `settings.js` | Account settings panel, search, export/import/clear, variable settings, keyboard shortcuts, `setupEventListeners()` |
| `notifications.js` | Web SW + native Capacitor notifications, per-event alarm UI helpers, `scheduleEventNotification()`, `cancelEventNotification()` |
| `alarms.js` | `EQ_TYPE_GROUPS`, standalone alarm panel, alarm edit screen, `scheduleStandaloneAlarm()`, `getNextAlarmFire()` |
| `sync.js` | `updateWidgetData()`, Firebase sync, `handleAndroidBack()`, `closeAllOverlays()`, `initBackHandler()`, `DOMContentLoaded` entry point |

Android assets mirror `www/` — run `npx cap sync android` after any web change.

---

## Initialization Flow

`DOMContentLoaded` in `sync.js`:
1. `loadUsers()` → `loadAllData()` → `applyLanguage()` (if Arabic)
2. `initSync()` → `initNotifications()`
3. `setTimeout(updateWidgetData, 2000)`
4. Register `visibilitychange` listener (Capacitor only) — on app resume, calls
   `AP.getPendingScoreAdjustment()` and applies any pending widget ±5 score
   adjustments to `state.journalEntries[today]`, then saves + re-renders
5. `await initLocation()` (auto-detects GPS if no saved location)
6. `renderWeekView()` → `renderMiniCalendar()` → `updateTimeIndicator()`
7. `setInterval` every 60s → `updateTimeIndicator()` + `updateDayTimeIndicator()` (if day view)
8. `setupEventListeners()` → `updateHeaderScores()` → `initBackHandler()`
9. `updateCalendarModeToggleUI()`

---

## Global State Object

```javascript
const state = {
    currentUser: 'default',
    currentDate: new Date(),
    selectedDate: new Date(),
    currentView: 'week',          // 'day' | 'week' | 'month' | 'year'
    activeCalendars: ['personal', 'work', 'reminders'],
    isDarkMode: false,
    currentTheme: 'default',
    showPrayerTimesInView: false,
    backgroundImage: null,        // base64 or null
    backgroundOpacity: 0.5,
    backgroundScope: 'month',     // 'global' | 'month'
    editingEventId: null,
    editingCalendarId: null,
    draggedEvent: null,
    users: ['default'],
    calendars: [...DEFAULT_CALENDARS],
    userLocation: null,           // { lat, lng, city, country } or null
    prayerMethod: 4,              // Aladhan API method number (default: Umm al-Qura)
    prayerTimesCache: {},
    usePrayerTimes: false,        // prayer mode active in event modal
    selectedPrayer: 'Fajr',
    prayerTimesForDate: null,     // prayer times for the date in event modal
    journalEntries: {},           // { 'YYYY-MM-DD': { title, content, score, expression, timestamp } }
    variables: {},                // { varName: numericValue }
    currentDaySidebar: null,
    sidebarView: null,
    taskPeriod: 'day',
    tasks: { day: {}, week: {}, month: {}, year: {} },
    forgottenTasks: [],
    renderWindowDays: 31,
    pfp: null,
    monthlyBackgrounds: {},       // { 'YYYY-MM': { image, opacity } }
    calendarMode: 'gregorian',    // 'gregorian' | 'hijri'
    hijriMonthOffsets: {},        // { 'HY_HM': -1|0|1 } — user moon-sighting adjustment
    language: 'en'
};

let events = [];                  // master events array — base events only, never virtual instances
let _pendingDetailsEvent = null;
let _resizeState = null;          // global resize tracking (single document-level listener)
```

---

## localStorage Keys (`STORAGE_KEYS`)

All user data is keyed per-user so accounts are isolated.

```javascript
CURRENT_USER:         'calendar_current_user'
USERS:                'calendar_users'
EVENTS(user):         `calendar_events_${user}`
THEME(user):          `calendar_theme_${user}`
BACKGROUND(user):     `calendar_background_${user}`
CALENDARS(user):      `calendar_calendars_${user}`
                      `calendar_calendars_${user}_active`   // active calendar IDs (suffix, not separate key)
LOCATION(user):       `calendar_location_${user}`
                      `calendar_location_${user}_method`    // prayer calculation method
PRAYER_TIMES_CACHE(user): `calendar_prayer_cache_${user}`
JOURNAL(user):        `calendar_journal_${user}`
VARIABLES(user):      `calendar_variables_${user}`
SHOW_PRAYER_TIMES(user): `calendar_show_prayer_${user}`
TASKS(user):          `calendar_tasks_${user}`
FORGOTTEN(user):      `calendar_forgotten_${user}`
RENDER_WINDOW(user):  `calendar_render_window_${user}`
PFP(user):            `calendar_pfp_${user}`
MONTHLY_BG(user):     `calendar_monthly_bg_${user}`
CALENDAR_MODE(user):  `calendar_mode_${user}`
HIJRI_OFFSETS(user):  `calendar_hijri_offsets_${user}`
LANGUAGE:             'calendar_language'                   // global, not per-user
ALARM_DIFFICULTY:     'uwu_alarm_difficulty'                // global, not per-user
ALARM_EQ_COUNT:       'uwu_alarm_eq_count'                  // global, not per-user
ALARM_RINGTONE:       'uwu_alarm_ringtone'                  // global, not per-user
ALARM_RINGTONE_NAME:  'uwu_alarm_ringtone_name'             // global, not per-user
ALARM_SNOOZE_MIN:     'uwu_alarm_snooze_min'                // global, not per-user
ALARM_GENTLE_WAKE:    'uwu_alarm_gentle_wake'               // global, not per-user
STANDALONE_ALARMS:    'uwu_standalone_alarms'               // global, not per-user
SYNC_CONFIG:          'calendar_sync_config'                // per-user via _syncKey()
SYNC_META:            'calendar_sync_meta'
SYNC_STATUS:          'calendar_sync_status'
```

Temporary keys used during modal editing (cleared on save):
`_editAlarmEquationTypes`, `_editAlarmEqCount`, `_editAlarmSnoozeMins`,
`_editAlarmSnoozeLimit`, `_editAlarmRingtoneUri`, `_editAlarmRingtoneName`,
`_editAlarmGentleWake`, `_editAlarmWakeUpCheck`, `_editAlarmSafetyStop`,
`_editAlarmEqTimer`, `_eventAlarmEquationTypes_tmp`, `_eventAlarmDifficulty_tmp`,
`_eventAlarmEqCount_tmp`, `_eventAlarmSnooze_tmp`, `_eventAlarmSnoozeLimit_tmp`,
`_eventAlarmRingtoneUri_tmp`, `_eventAlarmRingtoneName_tmp`,
`_eventAlarmGentleWake_tmp`, `_eventAlarmWakeUpCheck_tmp`, `_eventAlarmSafetyStop_tmp`

---

## Data Models

### Event Object

```javascript
{
    id: 1700000000000,          // Date.now() at creation
    title: 'Meeting',
    date: '2025-03-23',         // base date YYYY-MM-DD
    isAllDay: false,
    startTime: '09:00',
    endTime:   '10:00',
    calendar: 'personal',
    color: 'blue',
    description: '',
    points: 0,
    completed: false,
    repeat: 'none',             // 'none'|'daily'|'weekly'|'monthly'|'yearly'|'weekdays'|'custom'
    repeatConfig: {             // only when repeat === 'custom' or 'monthly'
        interval: 1,
        unit: 'days',           // 'days'|'weeks'|'months'|'years'
        days: [1,3,5],          // day-of-week indices (unit='weeks' only)
        endType: 'never',       // 'never'|'after'|'on'
        endCount: 52,
        endDate: '2026-01-01',
        monthOverflow: 'snap',  // 'snap'|'skip'
        monthlyType: 'dayOfMonth', // 'dayOfMonth'|'nthWeekday'
        nthWeek: 3,             // only when monthlyType='nthWeekday'
        nthWeekday: 3,          // day-of-week index, only when monthlyType='nthWeekday'
    },
    deletedDates: [],           // YYYY-MM-DD strings of skipped occurrences
    modifiedOccurrences: {},    // { 'YYYY-MM-DD': { title, startTime, ... } }
    // Prayer-based timing
    isPrayerBased: false,
    prayerConfig: {
        startType: 'prayer',    // 'prayer' | 'time'
        startPrayer: 'Fajr',
        startOffset: 15,        // minutes (positive = after, negative = before)
        startFixedTime: null,   // 'HH:MM' — used when startType='time'
        endType: 'time',
        endPrayer: null,
        endOffset: 0,
        endFixedTime: '06:00',
    },
    // Reminder / alarm settings
    reminderMinutes: 15,        // null or number
    reminderType: 'notification', // 'notification' | 'alarm'
    alarmEquationTypes: [],     // [{ type: 'add_sub', difficulty: 'medium' }]
    alarmDifficulty: 'medium',  // legacy field, per-type difficulty is in alarmEquationTypes
    alarmEqCount: 2,
    alarmSnoozeMins: 5,
    alarmSnoozeLimit: 0,        // 0 = unlimited
    alarmRingtoneUri: '',
    alarmRingtoneName: 'Default alarm sound',
    alarmGentleWake: true,
    alarmWakeUpCheck: false,
    alarmSafetyStop: false,
    // alarmEqTimer is NOT currently saved on the event object
}
```

Virtual repeat instances are **never stored**. `getEventsForDate(dateStr)` computes
them on demand. Virtual instances get composite IDs like `'1700000000000_2025-04-15'`.
When editing a virtual instance, JS resolves back to the base event ID via
`parseInt(event.id.split('_')[0])`.

**Note on `repeat: 'weekends'`:** This value is exposed in the standalone alarms
module and works correctly there. It is **not implemented** in `getRepeatDatesInWindow()`
or `isRepeatOccurrence()` — calendar events with `repeat: 'weekends'` will silently
produce no occurrences (falls through to `default: return false`).

### Journal Entry Object

```javascript
state.journalEntries['2025-03-23'] = {
    title: '',
    content: '',
    score: 0,
    expression: '0',    // raw score formula string (e.g. 'sleep * 10 + exercise * 30')
    timestamp: 0,       // Date.now() stamped on every save
}
```

Journal streak: counted backwards from today in `updateWidgetData()`.

### Standalone Alarm Object

```javascript
{
    id: 1700000000000,           // Date.now() — also AlarmManager requestCode
    label: 'Wake up',
    time: '07:30',               // HH:MM
    repeat: 'none',              // 'none'|'daily'|'weekdays'|'weekends'|'weekly'
    enabled: true,
    equationTypes: [{ type: 'add_sub', difficulty: 'medium' }],
    eqCount: 3,
    snoozeMins: 5,
    snoozeLimit: 2,              // 0 = unlimited
    ringtoneUri: '',
    ringtoneName: 'Default',
    gentleWake: true,
    wakeUpCheck: false,
    safetyStop: false,
    eqTimer: 0,                  // per-equation countdown in seconds; 0 = off
    nextTimestamp: 1700000000000, // stamped by scheduleStandaloneAlarm()
}
```

`saveStandaloneAlarms()` calls `AP.saveAlarmStore()` for compatibility — that
method is a no-op in Java. Real persistence happens inside `AP.scheduleAlarm()`
which writes to device-protected SharedPreferences.

---

## View System

Four views, controlled by `state.currentView`:

| Value | Description |
|-------|-------------|
| `'day'` | Single-day scrollable time grid |
| `'week'` | 7-day grid on desktop; 3-day (today ±1) on mobile — same `currentView` value |
| `'month'` | Full month grid |
| `'year'` | 12 mini-calendars |

Switch via `switchView(viewName)`. Navigation: `navigatePrev()` / `navigateNext()` / `goToToday()`.

- **Arrow keys** → `navigatePrev()` / `navigateNext()`
- **Swipe** → touch delta > 50px
- **Current-time line** → red `<div>` in day/week views, updated every minute
- **Overlapping events** → column-assignment algorithm in `renderDayTimeline()`
- **Back navigation** → day/month → `switchView('week')`

---

## Events & Virtual Instances

Supported `repeat` values (fully working): `none`, `daily`, `weekly`, `monthly`,
`yearly`, `weekdays`, `custom`.

`monthly` repeat has two modes stored in `repeatConfig.monthlyType`:
- `'dayOfMonth'` — repeats on the same day number; uses `monthOverflow` (snap/skip)
  for months shorter than the base day
- `'nthWeekday'` — repeats on the Nth weekday of each month (e.g. "3rd Wednesday");
  `nthWeek` and `nthWeekday` are derived from the event's base date via
  `getNthWeekdayInfo()` at save time

Virtual instances: `getEventsForDate(dateStr)` calls `isRepeatOccurrence()` for
every base event. Cross-midnight events synthesise a `isContinuation: true` instance
on the next day starting at `'00:00'`. Prayer-based events are resolved to actual
times via `resolvePrayerTimesSync()` using the cached prayer data.

---

## Hijri Calendar

`toHijri(date)` uses an Umm al-Qura lookup table for its covered range,
`toHijriArithmetic()` outside it. Moon-sighting adjustments are stored in
`state.hijriMonthOffsets` as `{ 'HY_HM': -1|0|1 }` and applied at render time.
In Gregorian mode: Gregorian day is large, Hijri is small top-right. Reversed in
Hijri mode.

Hijri month total uses `calcHijriMonthTotal()` which maps a Hijri month back to
the Gregorian dates it covers and sums those days.

---

## Prayer Time System

`fetchPrayerTimings(date, loc)` calls the Aladhan API. Results are cached in
`state.prayerTimesCache` keyed as `'YYYY-MM-DD_city_country_mN'` or
`'YYYY-MM-DD_lat_lng_mN'`. Cache is trimmed to 90 days on save.

`state.prayerMethod` (default `4` = Umm al-Qura Makkah) is saved per-user
alongside location data.

Prayer times appear in day/week views as labelled horizontal lines when
`state.showPrayerTimesInView` is true. Dhuhr is labelled "Jumu'ah" on Fridays.

Event prayer anchors: each anchor (start and end) independently chooses
`'prayer'` mode (prayer + minute offset) or `'time'` mode (fixed clock time).
`resolvePrayerTimesSync()` looks up the cache at render time, supporting both
new dual-anchor format and legacy single-prayer format.

---

## Score System

Three sources contribute to each day's score:

1. **Journal score** — `state.journalEntries[dateStr].score`
2. **Completed day task points** — `calcDayTaskPts(dateStr)`
3. **Completed event points** — `calcDayEventPts(dateStr)` (events with
   `completed: true` on that date, filtered by `activeCalendars`)

Aggregation (defined in `views.js` and `tasks.js`):

| Function | Logic |
|----------|-------|
| `calcDayTotal(dateStr)` | journal score + day task pts + event pts |
| `getWeekTotal(dateStr)` | sum of `calcDayTotal` for all 7 days in the Sun-based week + `calcWeekTaskPts` for that week key |
| `calcMonthTotal(dateStr)` | sum of `calcDayTotal` per day + `calcWeekTaskPts` for each distinct week key whose Sunday falls in the month + `calcMonthTaskPts` |
| `calcYearTotal()` | same pattern for the full year |
| `calcAllTimeTotal()` | sums all journal scores + all completed task points across all periods — **does not include event points** |

`fmtScore(n)` formats large scores as `1.5K` or `2M`.

**Week task key format:** `getWeekKey(dateStr)` returns `dateToLocalString` of
the Sunday of that week — a `YYYY-MM-DD` string, **not** ISO `YYYY-Www`.

---

## Task System

```javascript
state.tasks = {
    day:   { 'YYYY-MM-DD': [{ id, name, completed, points, notes }] },
    week:  { 'YYYY-MM-DD': [...] },   // key = Sunday of week
    month: { 'YYYY-MM': [...] },
    year:  { 'YYYY': [...] },
}
```

`getTaskKey(dateStr)` returns the right key for `state.taskPeriod`. Drag-to-reorder
via HTML5 drag events; swipe-to-delete via touch delta.

---

## Variable System

`state.variables = { sleep: 7, exercise: 1 }`. Users write a math expression
(e.g. `sleep * 10 + exercise * 30`) in the journal score field.
`evaluateScoreExpression()` replaces variable names and evaluates safely.
The expression string is saved in `journalEntries[dateStr].expression`.

---

## Translation System

```javascript
t('someKey')        // returns string for state.language ('en' or 'ar')
tHijri(hm)          // returns Hijri month name (1-based) in current language
applyLanguage()     // patches all data-i18n elements and re-renders
toggleLanguage()    // flips language, saves, calls applyLanguage + updateWidgetData
```

RTL is applied via `body.lang-ar` CSS class, **not** `dir="rtl"` on `<html>`,
to avoid corrupting directionally-neutral flex layouts.

Navigation bar uses short translation keys (`navMenu`, `navAdd`, `navPrayer`)
distinct from the full settings labels, to prevent `applyLanguage()` overwriting
the shorter mobile labels.

---

## Theme System

12 themes in `THEMES` array. Each has `light` and `dark` CSS variable maps
applied to `:root`. Gradient themes (`crimson_moon`, `chroma_glow`, `sakura`,
`aurora`, `golden_hour`) are **dark-only** — `applyTheme()` forces
`effectiveMode = 'dark'` for them and shows a toast if the user tries to toggle.

Theme IDs: `default`, `discord`, `midnight`, `forest`, `sunset`, `rose`, `slate`,
`crimson_moon`, `chroma_glow`, `sakura`, `aurora`, `golden_hour`.

`selectTheme(themeId)` → `applyTheme()` → `saveTheme()`.

---

## Alarm System

### Equation Types

**24 types in 5 groups** as defined in `EQ_TYPE_GROUPS` in `alarms.js`:

| Group | Types |
|-------|-------|
| Arithmetic | `add_sub`, `multiply`, `divide`, `mixed_chains`, `diff_squares` |
| Algebra | `linear_x`, `ax2`, `quad_roots`, `quad_vertex`, `expand`, `cubic` |
| Geometry | `circle_area`, `arc_length`, `sector_area`, `chord` |
| Other | `percentage`, `complex_add`, `complex_mul` |
| Physics | `phys_motion`, `phys_forces`, `phys_energy`, `phys_electricity`, `phys_graphs`, `phys_pressure` |

Physics types are all full-range difficulty (easy through expert). Physics
problems use g=10, clean integer answers, scenario-based wording. `phys_motion`,
`phys_electricity`, and `phys_graphs` can draw canvas diagrams (v-t graphs,
series/parallel circuits).

### Alarm Intent Chain

```
JS scheduleAlarm() / scheduleStandaloneAlarm()
  → AlarmPlugin.java
    → am.setAlarmClock()          (highest priority, shown in status bar)
    → saveToDeviceProtectedStorage()
      → AlarmReceiver.onReceive()
        → startActivity(AlarmActivity)  (full-screen, over lock screen)
```

**Every intent in this chain must carry all parameters:**
`EXTRA_EVENT_TITLE`, `EXTRA_EVENT_TIME`, `EXTRA_EVENT_ID`, `EXTRA_DIFFICULTY`,
`EXTRA_EQUATION_TYPES`, `EXTRA_EQ_COUNT`, `EXTRA_SNOOZE_MIN`, `EXTRA_SNOOZE_LIMIT`,
`EXTRA_SNOOZE_COUNT`, `EXTRA_RINGTONE`, `EXTRA_GENTLE_WAKE`, `EXTRA_WAKE_UP_CHECK`,
`EXTRA_SAFETY_STOP`, `EXTRA_EQ_TIMER`. Missing one causes silent default-value substitution.

### AlarmActivity

Two phases:
- `phaseWake` — clock, event title, START button, SNOOZE button
- `phaseChallenge` — equation text, optional canvas diagram (`shapeView`), answer
  input, SUBMIT button, progress dots

Key fields:
```java
private int    eqTimerSecs = 0;           // per-equation timer (0 = off)
private final List<String> recentEquations = new ArrayList<>();
private static final int RECENT_BUFFER_SIZE = 5;
private android.os.CountDownTimer eqCountdown = null;
```

**Per-equation countdown timer:** When `eqTimerSecs > 0`, a `CountDownTimer`
starts with each new equation. Display turns red at 10 seconds. On timeout, the
equation is discarded (solved count does not advance), sound resumes, a new
equation is generated.

**No-repeat buffer:** `showNextEquation()` regenerates up to 10 times if the new
equation text matches something in the 5-item `recentEquations` list.

**Security mechanisms:**
1. `PREF_ACTIVE = true` on start; set `false` only on legitimate dismiss
2. `onDestroy` checks `PREF_ACTIVE` → tries `startActivity(buildRelaunchIntent())`
   + `scheduleImmediateRefire()` (200ms AlarmManager backup)
3. Back button blocked in challenge phase (`onBackPressed()` override — see Gotcha #7)
4. `onUserLeaveHint` (home button, recent apps) → `startActivity(buildRelaunchIntent())`
5. Inactivity timer: 40s without typing → sound resumes
6. Safety stop: 5-minute runnable fades in the emergency stop button
7. Zero equation types = tap-to-dismiss (START immediately calls `dismiss()`)

**Gentle wake:** volume starts at 0, `volumeEnforcer` runnable increments every 2s
over 30 seconds.

**Canvas diagrams** — drawn programmatically via `Bitmap` + `Canvas`, stored in
`shapeView` (ImageView). Current diagram types: `circle_area`, `arc_length`,
`sector_area`, `chord`, `vt_graph`, `circuit_series`, `circuit_parallel`.

**Snooze alarm type:** `snooze()` and `scheduleImmediateRefire()` use
`setExactAndAllowWhileIdle` (not `setAlarmClock`) — this is intentional. Snooze
is a secondary reschedule that does not need status-bar visibility. Only the
initial `scheduleAlarm()` in `AlarmPlugin` uses `setAlarmClock`.

### Boot Alarm Persistence

`BootReceiver` (`directBootAware="true"`) fires on `LOCKED_BOOT_COMPLETED`,
`BOOT_COMPLETED`, `USER_UNLOCKED`. A static `sFired` flag (volatile) ensures it
only acts once. It starts `AlarmRescheduleService` (a `ForegroundService`) which:
1. Guards against duplicate runs with a static `sRunning` flag
2. Posts a low-priority notification (`IMPORTANCE_MIN`)
3. Reads alarm params from device-protected SharedPreferences (`uwu_boot_alarms`
   prefs — created via `createDeviceProtectedStorageContext()`)
4. Calls `am.setAlarmClock()` for each future alarm
5. Calls `stopForeground(STOP_FOREGROUND_REMOVE)` + notification cancel + stops itself

`MainActivity.onResume()` also calls `AlarmRescheduleService.rescheduleFromStorage()`
as a fallback in case the boot broadcast was blocked entirely.

`AlarmPlugin` uses `commit()` (synchronous), not `apply()`, when writing to
device-protected storage — prevents Samsung killing the process before data flushes.

Battery optimization: `AlarmPlugin` exposes `checkBatteryOptimization()` and
`requestBatteryOptimization()` so JS can prompt the user to whitelist the app.

---

## Widget System

JS calls `WP.updateData({ data: JSON.stringify(payload) })` on every data change.
All four widgets read from `UWUWidget` SharedPreferences (`"widget_data"` key).

Widget payload:
```javascript
{
    language, dateDisplay, hijriDate,
    events: [{ title, startTime, endTime, color }],     // up to 8 timed events
    allDayEvents: [{ title, color }],                    // up to 3
    tasksTotal, tasksDone,
    taskList: [{ title, completed, points, period, index }],
    prayerTimes: { Fajr, Dhuhr, Asr, Maghrib, Isha },
    journalTitle, journalContent, journalScore, journalStreak,
    scoreDay, scoreWeek, scoreMonth, scoreYear, scoreAllTime,
    variables: [{ name, value }],
}
```

Language travels in this payload — it is **never** stored separately in
SharedPreferences. Java reads it via `WidgetData.isAr(context)`.

### Widget Classes

| Widget | Java class | Min size | Deep link |
|--------|-----------|----------|-----------|
| Events | `EventsWidget` | 146×146dp | `open_view=day` |
| Tasks | `TasksWidget` | 146×73dp | `open_view=tasks` |
| Journal | `JournalWidget` | 146×146dp | `open_view=journal` |
| Score | `ScoreWidget` | 146×73dp | `open_view=score` |

All four support `home_screen|keyguard` and `horizontal|vertical` resize.
`updatePeriodMillis="1800000"` (30 min) — but `WidgetPlugin.updateData()` pushes
updates immediately on every JS data change.

**Score widget ±5 buttons:** `ScoreAdjustReceiver` handles `SCORE_ADD` /
`SCORE_SUBTRACT` broadcast actions. It writes `score_pending_adjustment` to
`UWUWidget` prefs and updates `scoreDay` optimistically in `widget_data` for
immediate visual feedback. JS reads the pending value via
`AP.getPendingScoreAdjustment()` on `visibilitychange` and applies it to the
real journal score.

**Task checkbox taps:** `TaskToggleReceiver` handles `TASK_TOGGLE` broadcasts from
`TasksWidget`. It modifies `taskList` in `widget_data` directly (toggling
`completed`) and calls `TasksWidget.update()`. There is no JS involvement —
`WidgetPlugin.updateTaskStatus()` does **not** exist.

**Widget deep links:** `MainActivity.handleOpenViewIntent()` evaluates JS after
800ms delay. Supported `open_view` values and their JS calls:

| Value | JS called |
|-------|-----------|
| `"day"` | `closeAllOverlays();switchView('day');` |
| `"tasks"` | `closeAllOverlays();openViewAllTasks();` |
| `"journal"` | `closeAllOverlays();showJournalEditor();` |
| `"score"` | `closeAllOverlays();openScoreView();` |

`closeAllOverlays()` closes every modal, panel, sidebar, and dynamic overlay in
one pass — each operation wrapped in `try/catch`.

### Score Widget Responsive Behaviour

- `minH >= 160dp` → shows detail row (week/month/year/alltime scores)
- `minW >= 280dp` → shows variables list (`ScoreVariablesService` remote adapter)
  Tapping a variable item fires `ScoreAdjustReceiver.ACTION_ADD` with the variable's
  numeric value as amount.

### Supporting Java Classes

| Class | Role |
|-------|------|
| `WidgetData` | Loads `widget_data` JSON from `UWUWidget` prefs; `isAr()`, `colorForKey()` |
| `WidgetPlugin` | Capacitor plugin — `updateData()` only |
| `ScoreAdjustReceiver` | ±5 score button handler for `ScoreWidget` |
| `TaskToggleReceiver` | Task checkbox handler for `TasksWidget` |
| `EventsWidgetService` | `RemoteViewsService` for scrollable events list |
| `TasksWidgetService` | `RemoteViewsService` for scrollable tasks list |
| `ScoreVariablesService` | `RemoteViewsService` for scrollable variables list |

---

## Back Button Handling

`initBackHandler()` in `sync.js` uses two paths:

**Capacitor (native):**
```javascript
Capacitor.Plugins.App.addListener('backButton', () => {
    const consumed = handleAndroidBack();
    if (!consumed) Capacitor.Plugins.App.minimizeApp?.();
});
```

**Web/PWA fallback:**
`history.pushState` + `popstate` listener. Double-back within 2.2 seconds shows
"Press back again to exit" toast; second back calls `history.back()`.

`handleAndroidBack()` closes UI layers in priority order:
1. `customRepeatSheet`
2. `pickerPopup`
3. `eqTypePicker`
4. `eventAlarmPopup`
5. `alarmEditScreen`
6. `standaloneAlarmsPanel`
7. `eventDetailsModal`
8. `daySidebar`
9. `dateJumpPopover`
10. `accountSettingsPanel`
11. `themePickerModal`
12. `variableSettingsModal`
13. `viewAllTasksModal`
14. `syncModal`
15. `clearDataModal`
16. Static modals: `eventModal`, `editSeriesModal`, `calendarEditModal`,
    `addCalendarModal`, `addAccountModal`, `deleteAccountModal`,
    `forgottenTasksModal`, `renderWindowModal`, `locationModal`,
    `backgroundModal`, `searchModal`
17. `mainSidebar` (mobile-open class)
18. day/month → `switchView('week')`
19. Returns `false` → minimise app

---

## Capacitor Plugins

### AlarmPlugin (JS → Java)

| Method | Purpose |
|--------|---------|
| `scheduleAlarm(params)` | Schedule + save to device-protected storage |
| `cancelAlarm({ eventId })` | Cancel + remove from device-protected storage |
| `previewAlarm(params)` | Launch AlarmActivity in non-binding preview mode |
| `pickRingtone({ currentUri })` | System ringtone picker (async, polled) |
| `getRingtoneResult()` | Poll for ringtone picker result |
| `pickAlarmBackground()` | Gallery picker for alarm wallpaper |
| `getAlarmBackground()` | Get current alarm wallpaper URI |
| `removeAlarmBackground()` | Clear alarm wallpaper |
| `checkOverlayPermission()` | Returns `{ granted: bool }` |
| `requestOverlayPermission()` | Opens system overlay settings |
| `getPendingScoreAdjustment()` | Returns `{ adjustment: n }` from widget ±5; clears after read |
| `checkBatteryOptimization()` | Returns `{ exempt: bool }` — `true` if app is whitelisted |
| `requestBatteryOptimization()` | Opens battery optimization settings |
| `saveAlarmStore({ alarmsJson })` | **No-op** (legacy, kept for compat) |

### WidgetPlugin (JS → Java)

| Method | Purpose |
|--------|---------|
| `updateData({ data })` | Write JSON payload to SharedPreferences, trigger refresh on all 4 widgets |

---

## Supporting Java Activities

### `RingtonePickerActivity`
Wraps `RingtoneManager.ACTION_RINGTONE_PICKER`. Result stored in `uwu_ringtone_result`
SharedPreferences (`uri`, `name`, `ready` keys). JS polls via `AP.getRingtoneResult()`
on `visibilitychange` because Capacitor's `handleOnActivityResult` is unreliable.

### `BgPickerActivity`
Wraps `ACTION_GET_CONTENT` for image selection. Copies the selected image to
`getFilesDir()/alarm_bg.jpg` (private app storage) to maintain persistent access
beyond the original content URI lifetime. Stores absolute file path in
`uwu_alarm_bg` SharedPreferences (`bg_uri` key).

---

## Firebase Sync

AES-GCM 256-bit encryption. Key derived via PBKDF2 (200,000 iterations, SHA-256)
from the user's `syncCode`. IV is random per-write.

Firestore path: `{gateCode}/users/{syncCode}/data/{docName}`

Documents: `events`, `journal`, `tasks`, `meta`
(`meta` holds calendars, activeCalendars, variables, forgottenTasks, hijriOffsets,
location, calendarMode, renderWindow, showPrayerTimes)

**Merge:** `_mergeEvents` — union by event ID, remote wins on conflict. Journal,
tasks, and meta fields use spread merge (remote fields overwrite local).

**Debounce:** 2.5 seconds (`syncDebounce()`). Real-time via Firestore `onSnapshot`.
`hasPendingWrites: true` snapshots are skipped (own-write echo prevention).

Each account has independent `syncCode` and cloud partition.

---

## AndroidManifest Key Points

- `android:directBootAware="true"` on `<application>`, `AlarmActivity`,
  `AlarmReceiver`, `WakeUpCheckReceiver`, `WakeUpDismissReceiver`, `BootReceiver`,
  `AlarmRescheduleService`
- `BootReceiver` listens for `BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, `USER_UNLOCKED`
- `AlarmActivity`: `showOnLockScreen`, `turnScreenOn`, `excludeFromRecents`,
  `taskAffinity=""`
- `AlarmRescheduleService`: declared with `directBootAware="true"`, type `shortService`
- Permissions:
  `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, `USE_EXACT_ALARM`,
  `USE_FULL_SCREEN_INTENT`, `WAKE_LOCK`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`,
  `VIBRATE`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`,
  `INTERNET`,
  `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE` (maxSdkVersion="32"),
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SHORT_SERVICE`,
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `MODIFY_AUDIO_SETTINGS`

---

## Known Bugs

### 1. Snooze requires multiple presses (Samsung/Android)

**Location:** `AlarmActivity.java` — `onUserLeaveHint()`

**Problem:** When `snooze()` calls `finish()`, Android fires `onUserLeaveHint()`
before the activity is fully destroyed. At that moment `PREF_ACTIVE` has already
been cleared by `clearActiveAlarm()`, but `onUserLeaveHint` unconditionally calls
`startActivity(buildRelaunchIntent())` — relaunching the alarm instantly.

**Fix (not yet applied):** Add a boolean flag and guard both lifecycle methods:
```java
// New field
private boolean isDismissingOrSnoozing = false;

// First line of snooze():
isDismissingOrSnoozing = true;

// First line of dismiss():
isDismissingOrSnoozing = true;

// Guard in onUserLeaveHint():
if (isDismissingOrSnoozing) return;

// Guard in onDestroy():
if (!isPreviewMode && !isDismissingOrSnoozing &&
        getSharedPreferences(PREFS_ALARM, MODE_PRIVATE).getBoolean(PREF_ACTIVE, false)) {
    ...
}
```

---

### 2. Event alarms ignore `snoozeLimit` and `safetyStop`

**Location:** `notifications.js` — the `AP.scheduleAlarm()` call inside
`scheduleEventNotification()`

**Problem:** The call passes `eqTimer` but omits `snoozeLimit` and `safetyStop`.
Both are saved on the event object and shown in the event alarm popup, but they
never reach Java. Event alarms always fire with unlimited snoozes and no safety
stop button regardless of the user's settings. Standalone alarms are unaffected.

**Fix:** Add to the `scheduleAlarm()` call:
```javascript
snoozeLimit: ev.alarmSnoozeLimit ?? 0,
safetyStop:  !!ev.alarmSafetyStop,
```

---

### 3. `weekends` repeat not implemented for calendar events

**Location:** `events-modal.js` — `getRepeatDatesInWindow()` and
`isRepeatOccurrence()`

**Problem:** `repeat: 'weekends'` is fully implemented for standalone alarms but
has no case in the two calendar event repeat functions. Any calendar event with
`repeat: 'weekends'` silently produces zero occurrences (falls to `default`).

**Fix:** Add `weekends` cases to both functions, mirroring the `weekdays` logic
but filtering for `getDay() === 0 || getDay() === 6`.

---

## Critical Gotchas

1. **Virtual event IDs are composite.** Always resolve to base ID before editing:
   `parseInt(event.id.split('_')[0])`. Virtual instances also have `parentId` set.

2. **Alarm intent chain — all parameters must be present in every `putExtra` call**
   in `AlarmPlugin`, `AlarmReceiver`, `AlarmActivity` (snooze intent, wake-up check
   intent, relaunch intent, refire broadcast), `AlarmRescheduleService`. Missing
   one causes silent default-value substitution. The full list is:
   `EXTRA_EVENT_TITLE`, `EXTRA_EVENT_TIME`, `EXTRA_EVENT_ID`, `EXTRA_DIFFICULTY`,
   `EXTRA_EQUATION_TYPES`, `EXTRA_EQ_COUNT`, `EXTRA_SNOOZE_MIN`, `EXTRA_SNOOZE_LIMIT`,
   `EXTRA_SNOOZE_COUNT`, `EXTRA_RINGTONE`, `EXTRA_GENTLE_WAKE`, `EXTRA_WAKE_UP_CHECK`,
   `EXTRA_SAFETY_STOP`, `EXTRA_EQ_TIMER`.

3. **Tailwind CDN limitations.** Arbitrary values like `z-[200]` do not work with
   the pre-built CDN Tailwind. Use `element.style.zIndex = '200'` for runtime
   z-index values.

4. **`saveStandaloneAlarms()` calls `saveAlarmStore()`** which is a no-op.
   Device-protected storage is updated only when `AP.scheduleAlarm()` is called.
   To update boot-restart persistence, always reschedule the alarm via
   `scheduleStandaloneAlarm()`.

5. **Prayer times are async.** `loadPrayerTimesForDate(dateStr)` must complete
   before the event modal opens. Result is held in `state.prayerTimesForDate`.

6. **Device-protected vs regular storage.** Use
   `context.createDeviceProtectedStorageContext()` for anything that must be
   readable before first unlock. Regular `getSharedPreferences()` is
   credential-encrypted and blocked until then.

7. **`onBackPressed()` is deprecated on Android 13+.** In `MainActivity`, always
   use `getOnBackPressedDispatcher().addCallback()` — never add `onBackPressed()`
   overrides there. **Exception:** `AlarmActivity` intentionally uses an
   `onBackPressed()` override to block the back button during the challenge phase.
   This is correct behaviour for a security-critical screen.

8. **`setAlarmClock` vs `setExactAndAllowWhileIdle`.** Use `setAlarmClock` for
   the initial scheduling of user-facing alarms in `AlarmPlugin.scheduleAlarm()`
   and `AlarmRescheduleService` — it is higher priority, shown in the status bar,
   and fires reliably on the lock screen. **Exception:** `AlarmActivity.snooze()`
   and `scheduleImmediateRefire()` use `setExactAndAllowWhileIdle`, which is
   intentional — snooze reschedules do not need status-bar presence.

9. **Score calculations.** `calcDayTotal` sums journal score + day task points +
   event points. Week/month/year totals also separately add their period's task
   points via `calcWeekTaskPts`/`calcMonthTaskPts`/`calcYearTaskPts`. Do NOT
   sum these differently. `calcAllTimeTotal` does not include event points.

10. **Week task keys are Sunday-based `YYYY-MM-DD`**, not ISO `YYYY-Www`.
    `getWeekKey(dateStr)` returns `dateToLocalString` of the Sunday of that week.

11. **Language in Java** — never stored in SharedPreferences directly. It travels
    in the widget payload JSON every time `updateWidgetData()` is called, which is
    on every data-changing operation.

12. **Samsung/RemoteViews** — `android.view.View` is NOT allowed in widget layouts.
    Use `TextView` with background instead.

13. **Ringtone picker** — uses `RingtonePickerActivity` + SharedPreferences polling
    via `AP.getRingtoneResult()` on `visibilitychange`, because Capacitor's
    `handleOnActivityResult` is unreliable.

14. **`loadEvents()` auto-migrates.** On load it filters out any stored instances
    (`parentId` present) and re-saves — a one-time migration from the old approach
    of storing virtual instances.

15. **`checkBatteryOptimization()` returns `{ exempt: bool }`, not `optimized`.**
    `exempt: true` means the app IS whitelisted (battery optimization is disabled
    for it). JS code checking this result must use `.exempt`, not `.optimized`.

16. **`WidgetPlugin.updateTaskStatus()` does not exist.** Task toggling from the
    widget is handled entirely natively by `TaskToggleReceiver` — no JS call is
    made. Do not attempt to call `WP.updateTaskStatus()`.

17. **Journal score expression is separate from score value.** The `expression`
    field stores the raw formula string; `score` stores the computed number. Both
    must be saved when updating the journal. Never update only one.
