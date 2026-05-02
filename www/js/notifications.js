// ══════════════════════════════════════════════════════════════════════════
// NOTIFICATIONS MODULE
// Two-layer approach:
//   Layer 1 (page-side): setInterval checks every 30s while app is open.
//                        Most reliable — fires even if SW is killed.
//   Layer 2 (SW-side):   On page load, SW is sent all upcoming timers
//                        as a safety net for when app is closed.
// localStorage key: 'uwu_scheduled_notifs' — persists scheduled items.
// ══════════════════════════════════════════════════════════════════════════

const NOTIF_STORAGE_KEY = 'uwu_scheduled_notifs';
let _notifCheckInterval = null;
const _firedNotifs = new Set();

// ─── Detect environment ───────────────────────────────────────────────
function _isCapacitor() {
    return !!(window.Capacitor && window.Capacitor.isNativePlatform && window.Capacitor.isNativePlatform());
}
function _getLocalNotif() {
    return window.Capacitor?.Plugins?.LocalNotifications || null;
}

function _getScheduled() {
    try { return JSON.parse(localStorage.getItem(NOTIF_STORAGE_KEY) || '[]'); } catch { return []; }
}
function _saveScheduled(arr) {
    localStorage.setItem(NOTIF_STORAGE_KEY, JSON.stringify(arr));
}

async function _postToSW(msg) {
    if (!('serviceWorker' in navigator)) return;
    try {
        const reg = await navigator.serviceWorker.ready;
        let attempts = 0;
        while (!reg.active && attempts++ < 15) {
            await new Promise(r => setTimeout(r, 200));
        }
        if (reg.active) reg.active.postMessage(msg);
    } catch(e) { console.warn('[Notif] SW post failed:', e); }
}

// ─── Native (Capacitor) notification helpers ─────────────────────────

async function _nativeSchedule(entry) {
    const LN = _getLocalNotif();
    if (!LN) return false;
    try {
        // Capacitor requires a small positive integer ID
        const nativeId = Math.abs(entry.id) % 2147483647 || 1;
        await LN.schedule({
            notifications: [{
                id:    nativeId,
                title: entry.title,
                body:  entry.body,
                schedule: { at: new Date(entry.timestamp) },
                sound: 'default',
                extra: { eventId: entry.id },
            }]
        });
        return true;
    } catch(e) { console.warn('[Notif] Native schedule failed:', e); return false; }
}

async function _nativeCancel(eventId) {
    const LN = _getLocalNotif();
    if (!LN) return;
    try {
        const nativeId = Math.abs(eventId) % 2147483647 || 1;
        await LN.cancel({ notifications: [{ id: nativeId }] });
    } catch(e) { console.warn('[Notif] Native cancel failed:', e); }
}

async function _nativeRequestPermission() {
    const LN = _getLocalNotif();
    if (!LN) return false;
    try {
        const result = await LN.requestPermissions();
        return result.display === 'granted';
    } catch(e) { return false; }
}

async function _nativeCheckPermission() {
    const LN = _getLocalNotif();
    if (!LN) return false;
    try {
        const result = await LN.checkPermissions();
        return result.display === 'granted';
    } catch(e) { return false; }
}

// ─── Page-side tick (web only) — runs every 30s ───────────────────────

async function _notifTick() {
    if (_isCapacitor()) return; // native handles its own scheduling
    if (Notification.permission !== 'granted') return;
    const now = Date.now();
    const scheduled = _getScheduled();
    let changed = false;

    for (const entry of scheduled) {
        if (entry.timestamp <= now + 500 && !_firedNotifs.has(entry.id)) {
            _firedNotifs.add(entry.id);
            changed = true;
            try {
                const reg = await navigator.serviceWorker.ready;
                await reg.showNotification(entry.title, {
                    body: entry.body, icon: '/UWU/icon.png',
                    tag: String(entry.id), renotify: false,
                });
            } catch(e) {
                try { new Notification(entry.title, { body: entry.body }); } catch(_) {}
            }
        }
    }
    if (changed) {
        const remaining = scheduled.filter(e => e.timestamp > now - 60000 && !_firedNotifs.has(e.id));
        _saveScheduled(remaining);
    }
}

// ─── Permission prompt ────────────────────────────────────────────────

function requestNotificationPermission() {
    if (!('Notification' in window)) return;
    if (Notification.permission !== 'default') return;   // already granted or denied

    const AR = state.language === 'ar';
    const banner = document.createElement('div');
    banner.id = 'notifPermBanner';
    banner.className = 'fixed bottom-20 left-1/2 -translate-x-1/2 w-[calc(100%-2rem)] max-w-sm theme-bg border theme-border rounded-2xl shadow-2xl z-[300] p-4 flex flex-col gap-3';
    banner.innerHTML = `
        <div class="flex items-start gap-3">
            <div class="w-9 h-9 rounded-full bg-blue-100 dark:bg-blue-900/40 flex items-center justify-center shrink-0">
                <svg class="w-5 h-5 text-blue-500" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                    <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 17h5l-1.405-1.405A2.032 2.032 0 0118 14.158V11a6.002 6.002 0 00-4-5.659V5a2 2 0 10-4 0v.341C7.67 6.165 6 8.388 6 11v3.159c0 .538-.214 1.055-.595 1.436L4 17h5m6 0v1a3 3 0 11-6 0v-1m6 0H9"/>
                </svg>
            </div>
            <div class="flex-1">
                <p class="text-sm font-semibold theme-text">${t('notifPermTitle')}</p>
                <p class="text-xs theme-text-secondary mt-0.5 leading-relaxed">${t('notifPermBody')}</p>
            </div>
        </div>
        <div class="flex gap-2">
            <button id="notifPermSkipBtn" class="flex-1 py-2 rounded-xl border theme-border text-sm theme-text-secondary hover:theme-bg-tertiary transition-colors">${t('notifPermSkip')}</button>
            <button id="notifPermAllowBtn" class="flex-1 py-2 rounded-xl bg-blue-500 hover:bg-blue-600 text-white text-sm font-medium transition-colors">${t('notifPermAllow')}</button>
        </div>`;

    document.body.appendChild(banner);

    document.getElementById('notifPermSkipBtn').onclick = () => {
        banner.remove();
        localStorage.setItem('uwu_notif_skipped', '1');
    };
    document.getElementById('notifPermAllowBtn').onclick = async () => {
        banner.remove();
        let granted = false;
        if (_isCapacitor()) {
            granted = await _nativeRequestPermission();
        } else {
            granted = (await Notification.requestPermission()) === 'granted';
        }
        if (granted) await _rescheduleAll();
    };
}

// ─── Schedule a notification for a single event ───────────────────────

async function scheduleEventNotification(ev) {
    await cancelEventNotification(ev.id);

    if (ev.reminderMinutes == null || ev.isAllDay) return;
    const isAlarmType = ev.reminderType === 'alarm';

    const eventDateTime = new Date(`${ev.date}T${ev.startTime || '09:00'}:00`);
    const fireAt = eventDateTime.getTime() - (ev.reminderMinutes * 60 * 1000);

    // For alarm-type events, we compute the real next timestamp via computeEANextTimestamp
    // which handles repeating and prayer-based events correctly — don't bail on a past
    // base-date fireAt in that case. For plain notifications, the old check still applies.
    if (!isAlarmType && fireAt <= Date.now()) return;

    const body = ev.reminderMinutes === 0
        ? (state.language === 'ar' ? 'يبدأ الآن' : 'Starting now')
        : (state.language === 'ar'
            ? `يبدأ خلال ${ev.reminderMinutes < 60 ? ev.reminderMinutes + ' دقيقة' : (ev.reminderMinutes/60) + ' ساعة'}`
            : `Starts in ${ev.reminderMinutes < 60 ? ev.reminderMinutes + ' min' : (ev.reminderMinutes/60) + ' hr'}`);

    const entry = { id: ev.id, title: ev.title, body, timestamp: fireAt };

    const scheduled = _getScheduled().filter(n => n.id !== ev.id);
    scheduled.push(entry);
    _saveScheduled(scheduled);

    if (_isCapacitor()) {
        // ── Native path ──
        let granted = await _nativeCheckPermission();
        if (!granted) granted = await _nativeRequestPermission();
        if (!granted) return;

        const AP = _getAlarmPlugin();
        if (AP && isAlarmType) {
            // Full-screen alarm — sync to linked alarm store first, then schedule
            const linked = syncLinkedAlarm(ev);
            const ts = linked ? await computeEANextTimestamp(linked) : null;
            if (!ts) {
                // No future occurrence (past event, non-repeating) — skip scheduling
                return;
            }
            linked.nextTimestamp = ts;
            const allAlarms = getStandaloneAlarms();
            const li = allAlarms.findIndex(a => a.isEventLinked && a.eventId === ev.id);
            if (li >= 0) { allAlarms[li] = linked; saveStandaloneAlarms(allAlarms); }
            try {
                await AP.scheduleAlarm({
                    eventId:       ev.id,
                    title:         ev.title,
                    time:          ev.startTime || '',
                    timestamp:     ts,
                    difficulty:    ev.alarmDifficulty  || 'medium',
                    equationTypes: JSON.stringify(ev.alarmEquationTypes || []),
                    eqCount:       ev.alarmEqCount      || 2,
                    snoozeMins:    ev.alarmSnoozeMins   || 5,
                    snoozeLimit:   ev.alarmSnoozeLimit  ?? 0,
                    ringtoneUri:   ev.alarmRingtoneUri  || '',
                    gentleWake:    ev.alarmGentleWake   !== false,
                    wakeUpCheck:   !!ev.alarmWakeUpCheck,
                    safetyStop:    !!ev.alarmSafetyStop,
                    safetyStopMins: ev.alarmSafetyStopMins ?? 5,
                    eqTimer:       ev.alarmEqTimer      || 0,
                });
            } catch(e) {
                console.warn('[Alarm] scheduleAlarm failed, falling back to notification:', e);
                await _nativeSchedule(entry);
            }
        } else {
            // Simple notification (no alarm) or AlarmPlugin unavailable
            await _nativeSchedule(entry);
        }
    } else {
        // ── Web path (browser) ──
        if (Notification.permission === 'default') {
            const result = await Notification.requestPermission();
            if (result !== 'granted') return;
        }
        if (Notification.permission !== 'granted') return;

        const delay = fireAt - Date.now();
        if (delay > 0) {
            setTimeout(async () => {
                if (_firedNotifs.has(ev.id)) return;
                _firedNotifs.add(ev.id);
                try {
                    const reg = await navigator.serviceWorker.ready;
                    await reg.showNotification(ev.title, {
                        body: entry.body, icon: '/UWU/icon.png',
                        tag: String(ev.id), renotify: false,
                    });
                } catch(e) {
                    try { new Notification(ev.title, { body: entry.body }); } catch(_) {}
                }
                const remaining = _getScheduled().filter(e => e.id !== ev.id);
                _saveScheduled(remaining);
            }, delay);
        }
        await _postToSW({ type: 'SCHEDULE', ...entry });
    }
}

async function cancelEventNotification(eventId) {
    const scheduled = _getScheduled().filter(n => n.id !== eventId);
    _saveScheduled(scheduled);
    // Remove from linked alarm store (no-op if this eventId has no linked alarm)
    removeLinkedAlarm(eventId);
    if (_isCapacitor()) {
        const AP = _getAlarmPlugin();
        if (AP) await AP.cancelAlarm({ eventId });
        await _nativeCancel(eventId);
    } else {
        await _postToSW({ type: 'CANCEL', id: eventId });
    }
}

// ─── Re-send all pending notifications to SW (backup layer) ──────────

async function _rescheduleAll() {
    const now = Date.now();
    const scheduled = _getScheduled().filter(n => n.timestamp > now);
    _saveScheduled(scheduled);
    if (_isCapacitor()) {
        for (const entry of scheduled) await _nativeSchedule(entry);
    } else {
        if (Notification.permission !== 'granted') return;
        for (const entry of scheduled) await _postToSW({ type: 'SCHEDULE', ...entry });
    }
}

// ─── Init (called on DOMContentLoaded) ───────────────────────────────

function initNotifications() {
    if (_isCapacitor()) {
        _rescheduleAll();
        const skipped = localStorage.getItem('uwu_notif_skipped');
        if (!skipped) {
            _nativeCheckPermission().then(granted => {
                if (!granted) setTimeout(requestNotificationPermission, 4000);
            });
        }
        // Reschedule all enabled standalone alarms on app open (covers boot scenario).
        // EAs are chain-scheduled via visibilitychange after dismissal — skip them here.
        setTimeout(async () => {
            const AP = _getAlarmPlugin();
            if (!AP) return;
            const alarms = getStandaloneAlarms();
            for (const alarm of alarms) {
                if (alarm.enabled && !alarm.isEventLinked) {
                    await scheduleStandaloneAlarm(alarm);
                }
            }
        }, 2000);
        // Request "Draw over other apps" permission for full-screen alarm
        const AP = _getAlarmPlugin();
        if (AP) {
            AP.checkOverlayPermission().then(result => {
                if (!result.granted && !localStorage.getItem('uwu_overlay_skipped')) {
                    setTimeout(requestOverlayPermission, 5000);
                }
            }).catch(() => {});
        }
        return;
    }

    if (!('Notification' in window)) return;

    // Web: page-side tick as primary layer
    if (_notifCheckInterval) clearInterval(_notifCheckInterval);
    _notifCheckInterval = setInterval(_notifTick, 30_000);
    setTimeout(_notifTick, 1000);

    if (Notification.permission === 'granted') _rescheduleAll();

    const skipped = localStorage.getItem('uwu_notif_skipped');
    if (Notification.permission === 'default' && !skipped) {
        setTimeout(requestNotificationPermission, 4000);
    }
}


// ─── Notification debug helper (call notifDebug() in console) ────────
async function notifDebug() {
    const lines = [];
    lines.push('=== Notification Debug ===');
    lines.push('Notification API: ' + ('Notification' in window ? 'YES' : 'NO'));
    lines.push('Permission: ' + (('Notification' in window) ? Notification.permission : 'N/A'));
    lines.push('ServiceWorker API: ' + ('serviceWorker' in navigator ? 'YES' : 'NO'));

    if ('serviceWorker' in navigator) {
        try {
            const reg = await navigator.serviceWorker.getRegistration();
            lines.push('SW registered: ' + (reg ? 'YES' : 'NO'));
            if (reg) {
                lines.push('SW active: '  + (reg.active  ? reg.active.state  : 'none'));
                lines.push('SW waiting: ' + (reg.waiting ? reg.waiting.state : 'none'));
                lines.push('SW scope: '   + reg.scope);
            }
        } catch(e) { lines.push('SW check error: ' + e.message); }
    }

    const scheduled = _getScheduled();
    lines.push('Scheduled notifs in storage: ' + scheduled.length);
    scheduled.forEach(n => {
        const inMs = n.timestamp - Date.now();
        lines.push('  [' + n.id + '] "' + n.title + '" fires in ' + Math.round(inMs/1000) + 's  (timestamp=' + n.timestamp + ')');
    });

    lines.push('_firedNotifs this session: ' + [..._firedNotifs].join(', '));
    lines.push('Tick interval running: ' + (_notifCheckInterval ? 'YES' : 'NO'));

    // Test if Notification constructor works right now
    if (Notification.permission === 'granted') {
        lines.push('--- Firing a TEST notification now ---');
        lines.push('Running as Capacitor: ' + _isCapacitor());
        if (_isCapacitor()) {
            try {
                const LN = _getLocalNotif();
                await LN.schedule({ notifications: [{
                    id: 999999, title: 'Test ✓', body: 'Native notifications working!',
                    schedule: { at: new Date(Date.now() + 3000) },
                }]});
                lines.push('Native notification scheduled (fires in 3s)');
            } catch(e) { lines.push('Native notification FAILED: ' + e.message); }
        } else {
            try {
                const reg = await navigator.serviceWorker.ready;
                await reg.showNotification('Test ✓', { body: 'Notifications are working!', icon: '/UWU/icon.png' });
                lines.push('Test notification fired OK (via SW)');
            } catch(e) {
                lines.push('SW showNotification failed: ' + e.message);
                try { new Notification('Test ✓', { body: 'Fallback test' }); lines.push('Fallback OK'); }
                catch(e2) { lines.push('FAILED: ' + e2.message); }
            }
        }
    }

    const out = lines.join('\n');
    console.log(out);
    alert(out);
    return out;
}
window.notifDebug = notifDebug;




// ─── Per-event reminder UI helpers ───────────────────────────────────

function toggleAlarmOptions() {
    const reminderInput = document.getElementById('eventReminder');
    const typeRow       = document.getElementById('reminderTypeRow');
    const alarmRow      = document.getElementById('alarmOptionsRow');
    const val           = reminderInput?.value?.trim();
    const hasReminder   = val !== '' && val != null && !isNaN(parseInt(val));
    if (typeRow) typeRow.classList.toggle('hidden', !hasReminder);
    if (!hasReminder && alarmRow) alarmRow.classList.add('hidden');
}

function setReminderType(type) {
    const notifBtn = document.getElementById('typeNotifBtn');
    const alarmBtn = document.getElementById('typeAlarmBtn');
    const alarmRow = document.getElementById('alarmOptionsRow');
    if (!notifBtn || !alarmBtn) return;
    if (type === 'alarm') {
        alarmBtn.classList.add('bg-orange-500', 'text-white');
        alarmBtn.classList.remove('theme-text-secondary');
        notifBtn.classList.remove('bg-blue-500', 'text-white');
        notifBtn.classList.add('theme-text-secondary');
        if (alarmRow) alarmRow.classList.remove('hidden');
    } else {
        notifBtn.classList.add('bg-blue-500', 'text-white');
        notifBtn.classList.remove('theme-text-secondary');
        alarmBtn.classList.remove('bg-orange-500', 'text-white');
        alarmBtn.classList.add('theme-text-secondary');
        if (alarmRow) alarmRow.classList.add('hidden');
    }
}

// ── Event alarm popup — now redirects to the unified alarm edit screen ────
// When opened from the event modal (before the event is saved), there is no
// linked alarm object yet. We bridge by copying _tmp keys → _editAlarm* keys,
// opening the unified screen in 'modal' mode, and writing back on save.

function openEventAlarmPopup() {
    // Copy current _tmp staging values into the _editAlarm* keys that
    // openAlarmEditScreen reads from
    const eqTypes = localStorage.getItem('_eventAlarmEquationTypes_tmp') || '[]';
    localStorage.setItem('_editAlarmEquationTypes',  eqTypes);
    localStorage.setItem('_editAlarmEqCount',        localStorage.getItem('_eventAlarmEqCount_tmp')      || '2');
    localStorage.setItem('_editAlarmSnoozeMins',     localStorage.getItem('_eventAlarmSnooze_tmp')       || '5');
    localStorage.setItem('_editAlarmSnoozeLimit',    localStorage.getItem('_eventAlarmSnoozeLimit_tmp')  ?? '0');
    localStorage.setItem('_editAlarmRingtoneUri',    localStorage.getItem('_eventAlarmRingtoneUri_tmp')  || '');
    localStorage.setItem('_editAlarmRingtoneName',   localStorage.getItem('_eventAlarmRingtoneName_tmp') || 'Default alarm sound');
    localStorage.setItem('_editAlarmGentleWake',     localStorage.getItem('_eventAlarmGentleWake_tmp')   ?? 'true');
    localStorage.setItem('_editAlarmWakeUpCheck',    localStorage.getItem('_eventAlarmWakeUpCheck_tmp')  || 'false');
    localStorage.setItem('_editAlarmSafetyStop',     localStorage.getItem('_eventAlarmSafetyStop_tmp')   || 'false');
    localStorage.setItem('_editAlarmEqTimer',        localStorage.getItem('_eventAlarmEqTimer_tmp')      || '0');

    // 'modal' is not a valid array index — saveAlarmEditScreen detects this and
    // writes back to _tmp keys instead of the alarm store
    localStorage.setItem('_editAlarmFromEventModal', 'true');
    openAlarmEditScreen('modal');
}

// ══════════════════════════════════════════════════════════════════════════
// LINKED ALARM HELPERS (event alarms ↔ standalone alarm store)
// ══════════════════════════════════════════════════════════════════════════

/**
 * Creates or updates the linked alarm object in STANDALONE_ALARMS for an event.
 * Called every time an event with reminderType='alarm' is saved.
 * Returns the linked alarm object, or null if not applicable.
 */
function syncLinkedAlarm(ev) {
    if (ev.reminderType !== 'alarm' || ev.reminderMinutes == null || ev.isAllDay) return null;

    // Compute a human-readable fire time string for fixed-time events (display only)
    let displayTime = '';
    if (!ev.isPrayerBased && ev.startTime) {
        const [h, m] = ev.startTime.split(':').map(Number);
        const fireM = (h * 60 + m) - (ev.reminderMinutes || 0);
        const normM = ((fireM % 1440) + 1440) % 1440;
        displayTime = `${String(Math.floor(normM / 60)).padStart(2,'0')}:${String(normM % 60).padStart(2,'0')}`;
    }

    const alarms = getStandaloneAlarms();
    const existingIdx = alarms.findIndex(a => a.isEventLinked && a.eventId === ev.id);

    const linked = {
        id:              ev.id,
        isEventLinked:   true,
        eventId:         ev.id,
        eventTitle:      ev.title,
        repeat:          ev.repeat || 'none',
        isPrayerBased:   !!ev.isPrayerBased,
        prayerConfig:    ev.prayerConfig || null,
        baseDate:        ev.date,
        reminderMinutes: ev.reminderMinutes,
        startTime:       ev.startTime || '09:00',
        displayTime,
        equationTypes:   ev.alarmEquationTypes  || [],
        eqCount:         ev.alarmEqCount        || 2,
        snoozeMins:      ev.alarmSnoozeMins      || 5,
        snoozeLimit:     ev.alarmSnoozeLimit     ?? 0,
        ringtoneUri:     ev.alarmRingtoneUri     || '',
        ringtoneName:    ev.alarmRingtoneName    || 'Default',
        gentleWake:      ev.alarmGentleWake      !== false,
        wakeUpCheck:     !!ev.alarmWakeUpCheck,
        safetyStop:      !!ev.alarmSafetyStop,
        safetyStopMins:  ev.alarmSafetyStopMins  ?? 5,
        eqTimer:         ev.alarmEqTimer         || 0,
        enabled:         true,
        nextTimestamp:   existingIdx >= 0 ? (alarms[existingIdx].nextTimestamp || 0) : 0,
    };

    if (existingIdx >= 0) {
        alarms[existingIdx] = linked;
    } else {
        alarms.push(linked);
    }
    saveStandaloneAlarms(alarms);
    return linked;
}

/**
 * Removes the linked alarm entry for a given eventId from STANDALONE_ALARMS.
 * Called when an alarm is cancelled (event deleted, reminder removed, type changed).
 */
function removeLinkedAlarm(eventId) {
    const alarms = getStandaloneAlarms().filter(a => !(a.isEventLinked && a.eventId === eventId));
    saveStandaloneAlarms(alarms);
}

/**
 * Returns the next occurrence date string (YYYY-MM-DD) for an event strictly after afterDate.
 * Searches up to 400 days ahead using isRepeatOccurrence (defined in events-modal.js).
 */
function _getNextEventOccurrenceDate(ev, afterDate) {
    const after = new Date(afterDate);
    after.setHours(23, 59, 59, 0);

    if (!ev.repeat || ev.repeat === 'none') {
        return (ev.date > dateToLocalString(after)) ? ev.date : null;
    }
    for (let i = 1; i <= 400; i++) {
        const check = new Date(after);
        check.setDate(after.getDate() + i);
        const dateStr = dateToLocalString(check);
        if (isRepeatOccurrence(ev, dateStr)) return dateStr;
    }
    return null;
}

/**
 * Computes the next fire timestamp (ms) for a linked alarm.
 * Handles both fixed-time and prayer-based events.
 * Returns a future timestamp or null.
 */
async function computeEANextTimestamp(linkedAlarm) {
    const ev = events.find(e => e.id === linkedAlarm.eventId);
    if (!ev) return null;

    const nextDate = _getNextEventOccurrenceDate(ev, new Date());
    if (!nextDate) return null;

    let startMinutes = null;

    if (linkedAlarm.isPrayerBased && linkedAlarm.prayerConfig) {
        const cfg = linkedAlarm.prayerConfig;
        if (!state.userLocation) return null;
        let prayerTimes = null;
        try { prayerTimes = await fetchPrayerTimings(new Date(nextDate + 'T12:00:00'), state.userLocation); } catch(e) {}
        if (!prayerTimes) return null;

        if (cfg.startType === 'prayer' && cfg.startPrayer && prayerTimes[cfg.startPrayer]) {
            startMinutes = getPrayerTimeInMinutes(prayerTimes[cfg.startPrayer]) + (cfg.startOffset || 0);
        } else if (cfg.startType === 'time' && cfg.startFixedTime) {
            const [h, m] = cfg.startFixedTime.split(':').map(Number);
            startMinutes = h * 60 + m;
        }
    } else {
        const [h, m] = (linkedAlarm.startTime || '09:00').split(':').map(Number);
        startMinutes = h * 60 + m;
    }

    if (startMinutes == null) return null;

    const fireM  = startMinutes - (linkedAlarm.reminderMinutes || 0);
    const normM  = ((fireM % 1440) + 1440) % 1440;
    const timeStr = `${String(Math.floor(normM / 60)).padStart(2,'0')}:${String(normM % 60).padStart(2,'0')}`;
    const ts = new Date(`${nextDate}T${timeStr}:00`).getTime();
    return ts > Date.now() ? ts : null;
}

/**
 * Chain-reschedules the next occurrence of a linked event alarm after dismissal.
 * Called from the visibilitychange handler in sync.js.
 */
async function _chainRescheduleEventAlarm(eventId) {
    const AP = _getAlarmPlugin();
    if (!AP || !_isCapacitor()) return;

    const alarms = getStandaloneAlarms();
    const idx = alarms.findIndex(a => a.isEventLinked && a.eventId === eventId);
    if (idx < 0 || !alarms[idx].enabled) return;

    const linkedAlarm = alarms[idx];
    const ts = await computeEANextTimestamp(linkedAlarm);
    if (!ts) { console.warn('[Alarm] No future occurrence found for event', eventId); return; }

    linkedAlarm.nextTimestamp = ts;
    alarms[idx] = linkedAlarm;
    saveStandaloneAlarms(alarms);

    try {
        await AP.scheduleAlarm({
            eventId:       linkedAlarm.eventId,
            title:         linkedAlarm.eventTitle,
            time:          linkedAlarm.startTime || '',
            timestamp:     ts,
            difficulty:    (linkedAlarm.equationTypes[0]?.difficulty) || 'medium',
            equationTypes: JSON.stringify(linkedAlarm.equationTypes || []),
            eqCount:       linkedAlarm.eqCount    || 2,
            snoozeMins:    linkedAlarm.snoozeMins  || 5,
            snoozeLimit:   linkedAlarm.snoozeLimit ?? 0,
            ringtoneUri:   linkedAlarm.ringtoneUri || '',
            gentleWake:    linkedAlarm.gentleWake  !== false,
            wakeUpCheck:   !!linkedAlarm.wakeUpCheck,
            safetyStop:    !!linkedAlarm.safetyStop,
            safetyStopMins: linkedAlarm.safetyStopMins ?? 5,
            eqTimer:       linkedAlarm.eqTimer     || 0,
        });
        console.log('[Alarm] Chain scheduled event alarm', eventId, 'at', new Date(ts).toLocaleString());
    } catch(e) { console.warn('[Alarm] chain reschedule failed:', e); }
}

// ══════════════════════════════════════════════════════════════════════════
