package com.ahmed.uwucalendar;

import android.animation.ObjectAnimator;
import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class AlarmActivity extends AppCompatActivity {

    public static final String PREFS_ALARM   = "uwu_active_alarm";
    public static final String PREF_ACTIVE   = "active";
    public static final String PREF_TITLE    = "title";
    public static final String PREF_TIME     = "time";
    public static final String PREF_EVENT_ID = "event_id";
    public static final String PREF_SNOOZE   = "snooze_min";
    public static final String PREF_RINGTONE = "ringtone";
    public static final String EXTRA_PREVIEW_MODE = "preview_mode";

    private MediaPlayer mediaPlayer;
    private final Random random = new Random();
    private AudioManager audioManager;
    private int originalVolume;
    private final Handler volumeHandler = new Handler();
    private Runnable volumeEnforcer;
    private final Handler inactivityHandler = new Handler();
    private Runnable inactivityRunnable;

    private String correctAnswerStr = "";
    private int    equationsTotal;
    private int    equationsSolved = 0;
    // Each entry: { type: "circle_area", difficulty: "expert" }
    private List<String[]> equationTypesList = new ArrayList<>(); // [type, difficulty]
    private String currentEqType = "";
    private int    snoozeMins;
    private int    snoozeLimit;
    private int    snoozeCount;
    private long   eventId;
    private String ringtoneUri;
    private boolean inChallengePhase = false;
    private boolean isPreviewMode    = false;
    private boolean wakeUpCheck      = false;
    private boolean safetyStop       = false;
    private boolean gentleWake       = true;
    private int    eqTimerSecs      = 0;
    private final List<String> recentEquations = new ArrayList<>();
    private static final int RECENT_BUFFER_SIZE = 5;
    private android.os.CountDownTimer eqCountdown = null;
    private long    alarmStartTime   = 0;
    private static final long GENTLE_RAMP_MS     = 30_000;
    private static final long PREVIEW_TIMEOUT_MS = 60_000;
    private final Handler previewHandler = new Handler();

    // Views
    private TextView     tvTitle, tvTime, tvClock, tvEquation, tvProgress, tvError, tvChallengeLabel;
    private EditText     etAnswer;
    private Button       btnStart, btnSnooze, btnSubmit;
    private LinearLayout phaseWake, phaseChallenge;
    private LinearLayout safetyStopContainer;
    private View         overlay;
    private ImageView    bgView, shapeView;
    private int    safetyStopMins    = 5;  // user-configurable minutes before stop button appears
    private final Handler safetyStopHandler = new Handler();
    private Runnable safetyStopRunnable;

    // Clock tick
    private final Handler clockHandler = new Handler();
    private final Runnable clockRunnable = new Runnable() {
        @Override public void run() {
            updateClock();
            clockHandler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Show over lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON   |
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            );
        }

        setContentView(R.layout.activity_alarm);

        String title         = getIntent().getStringExtra(AlarmReceiver.EXTRA_EVENT_TITLE);
        String time          = getIntent().getStringExtra(AlarmReceiver.EXTRA_EVENT_TIME);
        eventId              = getIntent().getLongExtra(AlarmReceiver.EXTRA_EVENT_ID, 0);
        String equationTypesJson = getIntent().getStringExtra(AlarmReceiver.EXTRA_EQUATION_TYPES);
        int    eqCount       = getIntent().getIntExtra(AlarmReceiver.EXTRA_EQ_COUNT, 2);
        snoozeMins           = getIntent().getIntExtra(AlarmReceiver.EXTRA_SNOOZE_MIN, 5);
        snoozeLimit          = getIntent().getIntExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT, 0);
        snoozeCount          = getIntent().getIntExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, 0);
        ringtoneUri          = getIntent().getStringExtra(AlarmReceiver.EXTRA_RINGTONE);
        isPreviewMode        = getIntent().getBooleanExtra(EXTRA_PREVIEW_MODE, false);
        gentleWake           = getIntent().getBooleanExtra(AlarmReceiver.EXTRA_GENTLE_WAKE, true);
        wakeUpCheck          = getIntent().getBooleanExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK, false);
        safetyStop           = getIntent().getBooleanExtra(AlarmReceiver.EXTRA_SAFETY_STOP, false);
        safetyStopMins       = getIntent().getIntExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, 5);
        eqTimerSecs          = getIntent().getIntExtra(AlarmReceiver.EXTRA_EQ_TIMER, 0);

        // Parse equation types
        equationTypesList.clear();
        try {
            JSONArray arr = new JSONArray(equationTypesJson != null ? equationTypesJson : "[]");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                equationTypesList.add(new String[]{ obj.getString("type"), obj.getString("difficulty") });
            }
        } catch (Exception e) { /* empty list = tap to dismiss */ }
        equationsTotal = equationTypesList.isEmpty() ? 0 : eqCount;

        // Mark active alarm (skip in preview — don't block MainActivity)
        if (!isPreviewMode) {
            SharedPreferences.Editor ed = getSharedPreferences(PREFS_ALARM, MODE_PRIVATE).edit();
            try {
                org.json.JSONArray arr = new org.json.JSONArray();
                for (String[] tp : equationTypesList) {
                    org.json.JSONObject o = new org.json.JSONObject();
                    o.put("type", tp[0]); o.put("difficulty", tp[1]); arr.put(o);
                }
                ed.putString("equation_types", arr.toString());
            } catch (Exception e) { ed.putString("equation_types", "[]"); }
            ed.putBoolean(PREF_ACTIVE, true)
              .putString(PREF_TITLE,   title    != null ? title    : "")
              .putString(PREF_TIME,    time     != null ? time     : "")
              .putLong(PREF_EVENT_ID,  eventId)
              .putInt("eq_count",      equationsTotal)
              .putInt(PREF_SNOOZE,     snoozeMins)
              .putString(PREF_RINGTONE, ringtoneUri != null ? ringtoneUri : "")
              .apply();
        }

        // Bind views
        tvTitle         = findViewById(R.id.alarm_event_title);
        tvTime          = findViewById(R.id.alarm_time);
        tvClock         = findViewById(R.id.alarm_clock);
        tvEquation      = findViewById(R.id.alarm_equation);
        tvProgress      = findViewById(R.id.alarm_progress);
        tvError         = findViewById(R.id.alarm_error);
        tvChallengeLabel = findViewById(R.id.alarm_challenge_label);
        etAnswer        = findViewById(R.id.alarm_answer);
        btnStart        = findViewById(R.id.alarm_start);
        btnSnooze       = findViewById(R.id.alarm_snooze);
        btnSubmit       = findViewById(R.id.alarm_submit);
        shapeView       = findViewById(R.id.alarm_shape_view);
        safetyStopContainer = findViewById(R.id.safety_stop_container);

        // Apply language to static button labels
        btnStart.setText(s("START", "ابدأ"));
        btnSubmit.setText(s("SUBMIT", "إرسال"));

        // Safety stop hint/button translated text
        ((android.widget.TextView) findViewById(R.id.safety_stop_hint))
                .setText(s("Safety stop available", "إيقاف الطوارئ متاح"));
        ((android.widget.Button) findViewById(R.id.safety_stop_btn))
                .setText(s("STOP ALARM", "إيقاف المنبّه"));
        findViewById(R.id.safety_stop_btn).setOnClickListener(v -> dismiss());
        phaseWake       = findViewById(R.id.phase_wake);
        phaseChallenge  = findViewById(R.id.phase_challenge);
        overlay         = findViewById(R.id.alarm_overlay);
        bgView          = findViewById(R.id.alarm_bg);

        if (title != null) tvTitle.setText(title);
        if (time  != null) tvTime.setText(time);
        updateSnoozeButton();

        // Load custom background
        String bgUri = getSharedPreferences("uwu_alarm_bg", MODE_PRIVATE)
                .getString("bg_uri", "");
        if (!bgUri.isEmpty()) {
            try {
                if (bgUri.startsWith("/")) {
                    // Local file path
                    bgView.setImageBitmap(android.graphics.BitmapFactory.decodeFile(bgUri));
                } else {
                    // Content URI
                    bgView.setImageURI(Uri.parse(bgUri));
                }
                bgView.setVisibility(View.VISIBLE);
            } catch (Exception ignored) {}
        }

        // Start clock
        clockHandler.post(clockRunnable);

        // Phase 1 buttons
        btnStart.setOnClickListener(v -> startChallenge());
        btnSnooze.setOnClickListener(v -> snooze());

        // Phase 2 — answer checking
        etAnswer.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                resetInactivityTimer();
                pauseSound();
            }
        });
        btnSubmit.setOnClickListener(v -> { resetInactivityTimer(); pauseSound(); checkAnswer(); });

        // Preview mode: show a close button, relabel START, schedule auto-dismiss
        if (isPreviewMode) {
            tvTitle.setText(s("Preview — ", "معاينة — ") + equationTypesList.size()
                    + s(" type" + (equationTypesList.size() != 1 ? "s" : ""),
                       " " + (equationTypesList.size() == 1 ? "نوع" : "أنواع")));
            tvTime.setText(s("This is how your alarm will look & sound",
                             "هكذا سيبدو منبّهك ويُسمَع"));
            btnStart.setText(s("TRY CHALLENGE", "جرّب التحدي"));
            btnSnooze.setText(s("Close Preview", "إغلاق المعاينة"));
            btnSnooze.setVisibility(View.VISIBLE);
            btnSnooze.setOnClickListener(v -> dismiss());
            // No auto-close — user closes preview manually via "Close Preview" button
        }

        // Start playing
        playSound();
    }

    private void updateClock() {
        String t = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        tvClock.setText(t);
    }

    // ── Phase transition ──────────────────────────────────────────────

    private void startChallenge() {
        inChallengePhase = true;

        if (equationsTotal == 0) {
            // No equations — just dismiss
            dismiss();
            return;
        }

        // Fade in overlay
        ObjectAnimator.ofFloat(overlay, "alpha", 0f, 1f).setDuration(300).start();

        // Switch phases
        phaseWake.setVisibility(View.GONE);
        phaseChallenge.setVisibility(View.VISIBLE);

        // Stop ringtone
        pauseSound();

        // Show type count label
        tvChallengeLabel.setText(equationTypesList.size()
                + s(" type" + (equationTypesList.size() != 1 ? "s" : "") + " — solve to dismiss",
                   " " + (equationTypesList.size() == 1 ? "نوع" : "أنواع") + " — أجب للإغلاق"));

        // Show first equation
        showNextEquation();

        // Start inactivity timer
        resetInactivityTimer();
    }

    // ── Inactivity → restart sound ────────────────────────────────────

    private void resetInactivityTimer() {
        inactivityHandler.removeCallbacks(inactivityRunnable);
        inactivityRunnable = () -> {
            if (inChallengePhase) resumeSound();
        };
        inactivityHandler.postDelayed(inactivityRunnable, 40000); // 5s inactivity
    }

    private void pauseSound() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
        }
    }

    private void resumeSound() {
        if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
            try { mediaPlayer.start(); } catch (Exception ignored) {}
        }
    }

    // ── Equation logic ────────────────────────────────────────────────

    private void showNextEquation() {
        equationsSolved++;
        updateProgress();

        // Pick a random type from the list
        String[] typePair;
        if (equationTypesList.isEmpty()) {
            // No types = shouldn't happen (equationsTotal would be 0), fallback
            tvEquation.setText("?");
            correctAnswerStr = "0";
            return;
        }
        typePair = equationTypesList.get(random.nextInt(equationTypesList.size()));
        currentEqType = typePair[0];
        String diff   = typePair[1];

        // Generate equation with no-repeat buffer
        String[] eq;
        int attempts = 0;
        do {
            eq = generateEquation(currentEqType, diff);
            attempts++;
        } while (attempts < 10 && recentEquations.contains(eq[1]));
        recentEquations.add(eq[1]);
        if (recentEquations.size() > RECENT_BUFFER_SIZE) recentEquations.remove(0);

        correctAnswerStr = eq[0];
        tvEquation.setText(eq[1]);
        etAnswer.setText("");
        tvError.setVisibility(View.INVISIBLE);
        etAnswer.requestFocus();

        // Show/hide shape view for geometry types
        drawGeometryShape(currentEqType, eq);

        // Start per-equation timer if enabled
        startEqTimer();
    }

    private void updateProgress() {
        if (equationsTotal <= 1) { tvProgress.setText(""); return; }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < equationsTotal; i++) {
            sb.append(i < equationsSolved - 1 ? "● " : "○ ");
        }
        tvProgress.setText(sb.toString().trim());
    }

    private void checkAnswer() {
        String input = etAnswer.getText().toString().trim();
        if (input.isEmpty()) return;

        boolean correct = false;

        // Normalise both strings: collapse spaces, lowercase
        String normInput  = input.replaceAll("\\s+", "").toLowerCase();
        String normTarget = correctAnswerStr.replaceAll("\\s+", "").toLowerCase();

        // 1. Exact normalised string match (handles "3,2", "143+39i", "2,3" etc.)
        if (normInput.equals(normTarget)) {
            correct = true;
        }

        // 2. Numeric match with tolerance (single number answers)
        if (!correct) {
            try {
                double inputVal  = Double.parseDouble(input);
                double targetVal = Double.parseDouble(correctAnswerStr);
                correct = Math.abs(inputVal - targetVal) < 0.011;
            } catch (NumberFormatException ignored) {}
        }

        // 3. Multi-value match — split by comma, match each part numerically
        // Handles "2, 3" matching "3, 2" (order-independent for root pairs)
        if (!correct && correctAnswerStr.contains(",")) {
            try {
                String[] inParts  = input.split(",");
                String[] tgParts  = correctAnswerStr.split(",");
                if (inParts.length == tgParts.length) {
                    double[] inVals = new double[inParts.length];
                    double[] tgVals = new double[tgParts.length];
                    for (int i = 0; i < inParts.length; i++) {
                        inVals[i] = Double.parseDouble(inParts[i].trim());
                        tgVals[i] = Double.parseDouble(tgParts[i].trim());
                    }
                    // Check both ordered and unordered match
                    boolean ordered = true, unordered = true;
                    java.util.Arrays.sort(inVals); java.util.Arrays.sort(tgVals);
                    for (int i = 0; i < inVals.length; i++) {
                        if (Math.abs(inVals[i] - tgVals[i]) >= 0.011) { ordered = false; unordered = false; break; }
                    }
                    correct = ordered || unordered;
                }
            } catch (NumberFormatException ignored) {}
        }

        if (correct) {
            cancelEqTimer();
            if (equationsSolved >= equationsTotal) {
                dismiss();
            } else {
                showNextEquation();
            }
        } else {
            tvError.setText(s("Wrong answer, try again", "إجابة خاطئة، حاول مجدداً"));
            tvError.setVisibility(View.VISIBLE);
            etAnswer.setText("");
            resetInactivityTimer();
        }
    }

    // ── Per-equation countdown timer ──────────────────────────────────

    private void startEqTimer() {
        cancelEqTimer();
        if (eqTimerSecs <= 0) return;
        if (tvProgress != null) tvProgress.setText(eqTimerSecs + "s");
        eqCountdown = new android.os.CountDownTimer(eqTimerSecs * 1000L, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                int secs = (int)(millisUntilFinished / 1000);
                if (tvProgress != null) {
                    tvProgress.setText(secs + "s");
                    if (secs <= 10) tvProgress.setTextColor(0xFFEF4444);
                    else tvProgress.setTextColor(0xFFCCCCCC);
                }
            }
            @Override
            public void onFinish() {
                // Time's up — discard this equation, show a new one without advancing solved count
                if (tvProgress != null) tvProgress.setTextColor(0xFFCCCCCC);
                tvError.setText(s("Time's up!", "انتهى الوقت!"));
                tvError.setVisibility(View.VISIBLE);
                equationsSolved--; // showNextEquation will increment it back
                resumeSound();
                etAnswer.postDelayed(() -> showNextEquation(), 1200);
            }
        };
        eqCountdown.start();
    }

    private void cancelEqTimer() {
        if (eqCountdown != null) { eqCountdown.cancel(); eqCountdown = null; }
    }

    // ── Dismiss / Snooze ─────────────────────────────────────────────

    private void dismiss() {
        safetyStopHandler.removeCallbacks(safetyStopRunnable);
        if (!isPreviewMode) {
            clearActiveAlarm();
            cancelNotification();
            getSharedPreferences("uwu_alarm_reschedule", MODE_PRIVATE).edit()
                    .putLong("alarm_id", eventId).apply();
            // Record dismissed alarm so JS can chain-schedule the next event occurrence.
            // Written unconditionally — JS checks if a linked alarm exists before acting.
            getSharedPreferences("uwu_prefs", MODE_PRIVATE).edit()
                    .putLong("last_dismissed_event_alarm", eventId).apply();

            // Schedule wake up check: notification fires in 2 min,
            // user has another 2 min to tap "I'm awake" or alarm re-fires
            if (wakeUpCheck) {
                scheduleWakeUpCheck();
            }
        }
        previewHandler.removeCallbacksAndMessages(null);
        stopSound();
        finish();
    }

    private void scheduleWakeUpCheck() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;

        Intent intent = new Intent(this, WakeUpCheckReceiver.class);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,    tvTitle.getText().toString());
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,     tvTime.getText().toString());
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,       eventId);
        // Rebuild equationTypes JSON
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] tp : equationTypesList) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", tp[0]); o.put("difficulty", tp[1]);
                arr.put(o);
            }
            intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, arr.toString());
        } catch (Exception e) { intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, "[]"); }
        intent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       equationsTotal);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     snoozeMins);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,   snoozeLimit);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT,   snoozeCount);
        intent.putExtra(AlarmReceiver.EXTRA_RINGTONE,       ringtoneUri != null ? ringtoneUri : "");
        intent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,    gentleWake);
        intent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,  true);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,    safetyStop);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,       eqTimerSecs);

        int reqCode = (int)(eventId % Integer.MAX_VALUE) + 20000;
        PendingIntent pi = PendingIntent.getBroadcast(this, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        long fireAt = System.currentTimeMillis() + 2 * 60 * 1000L; // 2 minutes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, fireAt, pi);
        }
    }

    private void updateSnoozeButton() {
        if (snoozeMins == 0) { btnSnooze.setVisibility(View.GONE); return; }
        boolean limitReached = snoozeLimit > 0 && snoozeCount >= snoozeLimit;
        if (limitReached) { btnSnooze.setVisibility(View.GONE); return; }
        String label = s("Snooze ", "غفوة ") + snoozeMins + s(" min", " د");
        if (snoozeLimit > 0) label += " (" + snoozeCount + "/" + snoozeLimit + ")";
        btnSnooze.setText(label);
        btnSnooze.setVisibility(View.VISIBLE);
    }

    private void snooze() {
        snoozeCount++;
        safetyStopHandler.removeCallbacks(safetyStopRunnable);
        clearActiveAlarm();
        cancelNotification();
        stopSound();

        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        Intent intent   = new Intent(this, AlarmReceiver.class);
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, tvTitle.getText().toString());
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,  tvTime.getText().toString());
        intent.putExtra(AlarmReceiver.EXTRA_EVENT_ID,    eventId);
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] tp : equationTypesList) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", tp[0]); o.put("difficulty", tp[1]); arr.put(o);
            }
            intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, arr.toString());
        } catch (Exception e) { intent.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, "[]"); }
        intent.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       equationsTotal);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     snoozeMins);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,   snoozeLimit);
        intent.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT,   snoozeCount);
        intent.putExtra(AlarmReceiver.EXTRA_RINGTONE,       ringtoneUri != null ? ringtoneUri : "");
        intent.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,    gentleWake);
        intent.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,  wakeUpCheck);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,    safetyStop);
        intent.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        intent.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,       eqTimerSecs);

        int reqCode = (int)(eventId % Integer.MAX_VALUE) + 10000;
        PendingIntent pi = PendingIntent.getBroadcast(this, reqCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long fireAt = System.currentTimeMillis() + (long) snoozeMins * 60 * 1000;
        if (am != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, fireAt, pi);
            }
        }
        finish();
    }

    private void clearActiveAlarm() {
        getSharedPreferences(PREFS_ALARM, MODE_PRIVATE).edit()
                .putBoolean(PREF_ACTIVE, false).apply();
    }

    private void cancelNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel((int)(eventId % Integer.MAX_VALUE));
    }

    // ── Volume enforcement ────────────────────────────────────────────

    private void playSound() {
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (audioManager != null) {
            originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
        }
        final int maxVolume = audioManager != null
                ? audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM) : 0;
        alarmStartTime = System.currentTimeMillis();

        // Schedule safety stop button to appear after 5 minutes (only if enabled)
        safetyStopHandler.removeCallbacks(safetyStopRunnable);
        if (safetyStop && !isPreviewMode) {
            safetyStopRunnable = () -> {
                if (safetyStopContainer != null) {
                    safetyStopContainer.setVisibility(android.view.View.VISIBLE);
                    android.animation.ObjectAnimator pulse = android.animation.ObjectAnimator
                            .ofFloat(safetyStopContainer, "alpha", 0f, 1f);
                    pulse.setDuration(600);
                    pulse.start();
                }
            };
            safetyStopHandler.postDelayed(safetyStopRunnable, safetyStopMins * 60 * 1000L);
        }
        volumeEnforcer = new Runnable() {
            @Override public void run() {
                if (audioManager != null && mediaPlayer != null && mediaPlayer.isPlaying()) {
                    if (!inChallengePhase) {
                        // Wake phase — gentle ramp or instant max based on setting
                        int targetVol;
                        if (gentleWake) {
                            long elapsed  = System.currentTimeMillis() - alarmStartTime;
                            float progress = Math.min(1f, (float) elapsed / GENTLE_RAMP_MS);
                            targetVol = Math.max(1, Math.round(maxVolume * progress));
                        } else {
                            targetVol = maxVolume;
                        }
                        int current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
                        if (current < targetVol) {
                            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol,
                                    AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
                        }
                    } else {
                        // Challenge phase — sound resumed by inactivity: restore to max
                        int current = audioManager.getStreamVolume(AudioManager.STREAM_ALARM);
                        if (current < maxVolume) {
                            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume,
                                    AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
                        }
                    }
                }
                volumeHandler.postDelayed(this, 500);
            }
        };
        volumeHandler.post(volumeEnforcer);

        try {
            // Start at near-zero volume only when gentle wake is enabled
            if (gentleWake && audioManager != null) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 0,
                        AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
            }
            Uri soundUri = (ringtoneUri != null && !ringtoneUri.isEmpty())
                    ? Uri.parse(ringtoneUri)
                    : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioStreamType(AudioManager.STREAM_ALARM);
            mediaPlayer.setDataSource(this, soundUri);
            mediaPlayer.setLooping(true);
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception e) {
            try {
                Uri def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                mediaPlayer = MediaPlayer.create(this, def);
                if (mediaPlayer != null) { mediaPlayer.setLooping(true); mediaPlayer.start(); }
            } catch (Exception ignored) {}
        }
    }

    private void stopSound() {
        volumeHandler.removeCallbacks(volumeEnforcer);
        inactivityHandler.removeCallbacks(inactivityRunnable);
        if (audioManager != null) {
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, originalVolume,
                        AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
            } catch (Exception ignored) {}
        }
        if (mediaPlayer != null) {
            try { if (mediaPlayer.isPlaying()) mediaPlayer.stop(); mediaPlayer.release(); }
            catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    // ── Equation generator ────────────────────────────────────────────
    // Returns [answerString, expressionString, optional shape data...]
    private String[] generateEquation(String type, String diff) {
        int a, b, c, d;

        switch (type) {

            case "add_sub": {
                boolean neg = shouldBeNeg(diff, 0.0, 0.25, 0.40, 0.50);
                switch (diff) {
                    case "easy": {
                        a = random.nextInt(90)+10; b = random.nextInt(90)+10;
                        if (random.nextBoolean()) return new String[]{String.valueOf(a+b), a+" + "+b};
                        else { b = random.nextInt(a)+1; return new String[]{String.valueOf(a-b), a+" - "+b}; }
                    }
                    case "medium": {
                        a = random.nextInt(900)+10; b = random.nextInt(900)+10;
                        int ans = neg ? a-b : a+b;
                        return new String[]{String.valueOf(ans), neg ? a+" - "+b : a+" + "+b};
                    }
                    case "hard": {
                        a = random.nextInt(9000)+100; b = random.nextInt(9000)+100; c = random.nextInt(5000)+50;
                        int ans = neg ? a-b-c : a+b-c;
                        return new String[]{String.valueOf(ans), neg ? a+" - "+b+" - "+c : a+" + "+b+" - "+c};
                    }
                    default: {
                        a = random.nextInt(90000)+1000; b = random.nextInt(90000)+1000;
                        c = random.nextInt(50000)+500; d = random.nextInt(10000)+100;
                        int ans = a + (neg ? -b : b) - c + d;
                        return new String[]{String.valueOf(ans), a+(neg?" - ":" + ")+b+" - "+c+" + "+d};
                    }
                }
            }

            case "multiply": {
                boolean neg = shouldBeNeg(diff, 0.0, 0.25, 0.40, 0.50);
                switch (diff) {
                    case "easy":    { a=random.nextInt(9)+1; b=random.nextInt(9)+1; return new String[]{String.valueOf(neg?-(a*b):a*b), neg?"-"+a+" × "+b:a+" × "+b}; }
                    case "medium":  { a=random.nextInt(90)+10; b=random.nextInt(9)+2; return new String[]{String.valueOf(neg?-(a*b):a*b), neg?"-"+a+" × "+b:a+" × "+b}; }
                    case "hard":    { a=random.nextInt(90)+10; b=random.nextInt(90)+10; long ans=(long)a*b; return new String[]{String.valueOf(neg?-ans:ans), neg?"-"+a+" × "+b:a+" × "+b}; }
                    default:        { a=random.nextInt(900)+100; b=random.nextInt(90)+10; long ans=(long)a*b; return new String[]{String.valueOf(neg?-ans:ans), neg?"-"+a+" × "+b:a+" × "+b}; }
                }
            }

            case "divide": {
                boolean neg = shouldBeNeg(diff, 0.0, 0.20, 0.40, 0.50);
                switch (diff) {
                    case "medium": {
                        b = random.nextInt(9)+2; a = b*(random.nextInt(20)+2);
                        return new String[]{String.valueOf(neg?-(a/b):a/b), neg?"-"+a+" ÷ "+b:a+" ÷ "+b};
                    }
                    case "hard": {
                        a=random.nextInt(900)+100; b=random.nextInt(18)+2;
                        double ans=Math.round((double)a/b*100.0)/100.0; if(neg) ans=-ans;
                        String s=ans==(long)ans?String.valueOf((long)ans):String.valueOf(ans);
                        return new String[]{s, neg?"-"+a+" ÷ "+b:a+" ÷ "+b};
                    }
                    default: {
                        a=random.nextInt(9)+2; b=random.nextInt(9)+2; c=random.nextInt(20)+2; d=random.nextInt(18)+2;
                        double ans=Math.round((double)a*b/c/d*100.0)/100.0; if(neg) ans=-ans;
                        String s=ans==(long)ans?String.valueOf((long)ans):String.valueOf(ans);
                        return new String[]{s, neg?"-("+a+"×"+b+"÷"+c+"÷"+d+")":a+"×"+b+"÷"+c+"÷"+d};
                    }
                }
            }

            case "mixed_chains": {
                boolean neg = shouldBeNeg(diff, 0.0, 0.25, 0.40, 0.45);
                switch (diff) {
                    case "medium": {
                        a=random.nextInt(20)+2; b=random.nextInt(9)+2; c=random.nextInt(100)+10;
                        int ans=neg?-(a*b)+c:a*b+c;
                        return new String[]{String.valueOf(ans),(neg?"-"+a:String.valueOf(a))+" × "+b+" + "+c};
                    }
                    case "hard": {
                        a=random.nextInt(30)+5; b=random.nextInt(20)+2; c=random.nextInt(20)+2; d=random.nextInt(200)+10;
                        double ans=Math.round((double)a*b/c*100)/100.0+(neg?-d:d);
                        String s=ans==(long)ans?String.valueOf((long)ans):String.valueOf(ans);
                        return new String[]{s, a+" × "+b+" ÷ "+c+(neg?" - ":" + ")+d};
                    }
                    default: {
                        a=random.nextInt(900)+100; b=random.nextInt(90)+10; c=random.nextInt(20)+2; d=random.nextInt(10)+2;
                        long ans=neg?-(long)a*b+(long)c*d:(long)a*b-(long)c*d;
                        return new String[]{String.valueOf(ans),(neg?"-"+a:String.valueOf(a))+" × "+b+(neg?" + ":" - ")+c+" × "+d};
                    }
                }
            }

            case "diff_squares": {
                boolean neg = shouldBeNeg(diff, 0.0, 0.0, 0.40, 0.50);
                a=random.nextInt(diff.equals("hard")?20:40)+10; b=random.nextInt(a-1)+2;
                int ans=neg?b*b-a*a:a*a-b*b;
                return new String[]{String.valueOf(ans),(neg?b:a)+"² - "+(neg?a:b)+"²"};
            }

            case "linear_x": {
                String findX = s("Find x:", "أوجد x:");
                switch (diff) {
                    case "medium":   { a=random.nextInt(7)+2; int x=random.nextInt(10)+1; b=random.nextInt(20)+5; return new String[]{String.valueOf(x), a+"x + "+b+" = "+(a*x+b)+"\n"+findX}; }
                    case "hard":     { a=random.nextInt(10)+2; int x=(random.nextInt(20)+1)*(random.nextBoolean()?1:-1); b=random.nextInt(50)+10; return new String[]{String.valueOf(x), a+"x + "+b+" = "+(a*x+b)+"\n"+findX}; }
                    case "veryhard": { a=random.nextInt(12)+3; int x=random.nextInt(40)-20; if(x==0)x=1; b=random.nextInt(100)+20; return new String[]{String.valueOf(x), a+"x + "+b+" = "+(a*x+b)+"\n"+findX}; }
                    default:         { a=random.nextInt(14)+2; int x=random.nextInt(61)-30; if(x==0)x=1; b=random.nextInt(200)+10; return new String[]{String.valueOf(x), a+"x + "+b+" = "+(a*x+b)+"\n"+findX}; }
                }
            }

            case "ax2": {
                String findXPos = s("Find x (positive):", "أوجد x (موجب):");
                switch (diff) {
                    case "hard":    { int x=random.nextInt(10)+2; return new String[]{String.valueOf(x), "x² = "+(x*x)+"\n"+findXPos}; }
                    case "veryhard":{ a=random.nextInt(5)+2; int x=random.nextInt(12)+2; return new String[]{String.valueOf(x), a+"x² = "+(a*x*x)+"\n"+findXPos}; }
                    default:        { a=random.nextInt(7)+1; int x=random.nextInt(18)+3; return new String[]{String.valueOf(x), a+"x² = "+(a*x*x)+"\n"+findXPos}; }
                }
            }

            case "quad_roots": {
                int r1=random.nextInt(20)+1, r2=random.nextInt(20)+1;
                if (random.nextBoolean()) r1=-r1;
                int bC=-(r1+r2), cC=r1*r2;
                String bs=bC>=0?" + "+bC+"x":" - "+Math.abs(bC)+"x";
                String cs=cC>=0?" + "+cC:" - "+Math.abs(cC);
                return new String[]{String.valueOf(r1+r2), "x²"+bs+cs+" = 0\n"+s("Sum of roots = ?","مجموع الجذور = ؟")};
            }

            case "quad_vertex": {
                int vx=random.nextInt(21)-10, vy=random.nextInt(41)-20;
                int bC=-2*vx, cC=vy+vx*vx;
                String bs=bC>=0?" + "+bC+"x":" - "+Math.abs(bC)+"x";
                String cs=cC>=0?" + "+cC:" - "+Math.abs(cC);
                return new String[]{vx+", "+vy, "y = x²"+bs+cs+"\n"+s("Vertex (x, y) = ?","الرأس (x, y) = ؟")};
            }

            case "expand": {
                a=random.nextBoolean()?(-(random.nextInt(15)+1)):(random.nextInt(15)+1);
                b=random.nextInt(15)+1;
                String aS=a>=0?"x + "+a:"x - "+Math.abs(a);
                return new String[]{String.valueOf(a+b), "("+aS+")(x + "+b+")\n"+s("Coefficient of x = ?","معامل x = ؟")};
            }

            case "cubic": {
                int r1=random.nextInt(8)+1, r2=random.nextInt(8)+1, r3=random.nextInt(8)+1;
                if (random.nextBoolean()) r1=-r1;
                int bC=-(r1+r2+r3), cC=r1*r2+r1*r3+r2*r3, dC=-(r1*r2*r3);
                String bs=bC>=0?" + "+bC+"x²":" - "+Math.abs(bC)+"x²";
                String cs=cC>=0?" + "+cC+"x":" - "+Math.abs(cC)+"x";
                String ds=dC>=0?" + "+dC:" - "+Math.abs(dC);
                int lo=Math.min(r2,r3), hi=Math.max(r2,r3);
                return new String[]{lo+", "+hi, "x³"+bs+cs+ds+" = 0\n"+s("One root: x = ","جذر واحد: x = ")+r1+"\n"+s("Other two roots:","الجذران الآخران:")};
            }

            case "circle_area": {
                switch (diff) {
                    case "medium": a=random.nextInt(5)+2;  break;
                    case "hard":   a=random.nextInt(9)+7;  break;
                    default:       a=random.nextInt(15)+16; break;
                }
                double area=Math.round(3.14*a*a*100.0)/100.0;
                String aS=area==(long)area?String.valueOf((long)area):String.valueOf(area);
                return new String[]{aS, s("Circle r = ","دائرة نصف قطرها ")+a+"\nπ = 3.14\n"+s("Area = ?","المساحة = ؟"), "circle_area", String.valueOf(a)};
            }

            case "arc_length": {
                int r=diff.equals("hard")?random.nextInt(10)+3:random.nextInt(15)+3;
                int theta=diff.equals("hard")?(random.nextBoolean()?90:180):(random.nextInt(11)+1)*30;
                double arc=Math.round((theta/360.0)*2*3.14*r*100.0)/100.0;
                String aS=arc==(long)arc?String.valueOf((long)arc):String.valueOf(arc);
                return new String[]{aS, "r = "+r+", "+s("angle","زاوية")+" = "+theta+"°\nπ = 3.14\n"+s("Arc length = ?","طول القوس = ؟"),
                        "arc_length", String.valueOf(r), String.valueOf(theta)};
            }

            case "sector_area": {
                int r=diff.equals("hard")?random.nextInt(10)+3:random.nextInt(15)+3;
                int theta=diff.equals("hard")?(random.nextBoolean()?90:180):(random.nextInt(11)+1)*30;
                double sector=Math.round((theta/360.0)*3.14*r*r*100.0)/100.0;
                String aS=sector==(long)sector?String.valueOf((long)sector):String.valueOf(sector);
                return new String[]{aS, "r = "+r+", "+s("angle","زاوية")+" = "+theta+"°\nπ = 3.14\n"+s("Sector area = ?","مساحة القطاع = ؟"),
                        "sector_area", String.valueOf(r), String.valueOf(theta)};
            }

            case "chord": {
                int[][] triples={{3,4,5},{5,12,13},{8,15,17},{7,24,25},{6,8,10},{9,12,15},{12,16,20}};
                int[] t=triples[random.nextInt(triples.length)];
                return new String[]{String.valueOf(2*t[1]),
                        s("Circle r = ","دائرة نصف قطرها ")+t[2]+"\n"+s("Chord ","وتر على بُعد ")+t[0]+s(" from centre","من المركز")+"\n"+s("Chord length = ?","طول الوتر = ؟"),
                        "chord", String.valueOf(t[2]), String.valueOf(t[0])};
            }

            case "percentage": {
                // Easy:     X% of N  (nice numbers, whole answer)
                // Medium:   X% of N  (any %, decimal answer ok)
                // Hard:     X% of Y% of N  (two-step)
                // VeryHard: X% of Y% of N  (messy numbers)
                // Expert:   ¼% / ⅓% / fractional % of Y% of N  (three-step possible)
                switch (diff) {
                    case "easy": {
                        int[] niceP = {10,20,25,50,75};
                        int p = niceP[random.nextInt(niceP.length)];
                        int base = (random.nextInt(8)+1)*100;
                        double ans = Math.round(p/100.0*base*10.0)/10.0;
                        String aS = ans==(long)ans ? String.valueOf((long)ans) : String.valueOf(ans);
                        return new String[]{aS, p+"% "+s("of","من")+" "+base+" = ?"};
                    }
                    case "medium": {
                        int p = (random.nextInt(19)+1)*5;
                        int base = (random.nextInt(10)+2)*50;
                        double ans = Math.round(p/100.0*base*100.0)/100.0;
                        String aS = ans==(long)ans ? String.valueOf((long)ans) : String.valueOf(ans);
                        return new String[]{aS, p+"% "+s("of","من")+" "+base+" = ?"};
                    }
                    case "hard": {
                        int p1 = (random.nextInt(9)+1)*10;
                        int p2 = (random.nextInt(9)+1)*10;
                        int base = (random.nextInt(8)+2)*100;
                        double ans = Math.round(p1/100.0*p2/100.0*base*1000.0)/1000.0;
                        String aS = ans==(long)ans ? String.valueOf((long)ans) : String.valueOf(ans);
                        return new String[]{aS, p1+"% "+s("of","من")+" "+p2+"% "+s("of","من")+" "+base+" = ?"};
                    }
                    case "veryhard": {
                        int p1 = random.nextInt(91)+5;
                        int p2 = random.nextInt(91)+5;
                        int base = (random.nextInt(15)+2)*50;
                        double ans = Math.round(p1/100.0*p2/100.0*base*10000.0)/10000.0;
                        String aS = ans==(long)ans ? String.valueOf((long)ans) :
                            String.format("%.2f", Math.round(ans*100.0)/100.0);
                        return new String[]{aS, p1+"% "+s("of","من")+" "+p2+"% "+s("of","من")+" "+base+" = ?"};
                    }
                    default: { // expert — fractional %
                        // Pick a fractional percent: ¼%, ⅓%, ½%, 1½%, 2¼% etc.
                        int[] numers = {1,1,1,3,1,3,1,5};
                        int[] denoms = {4,3,2,4,5,2,8,4};
                        int idx = random.nextInt(numers.length);
                        int fracNum = numers[idx], fracDen = denoms[idx];
                        int p2 = (random.nextInt(9)+1)*10;
                        int base = (random.nextInt(6)+2)*100;
                        // fractional % = (fracNum/fracDen)/100
                        double ans = Math.round(fracNum/((double)fracDen)/100.0*p2/100.0*base*10000.0)/10000.0;
                        String fracStr = fracNum+"/"+fracDen;
                        String aS = ans==(long)ans ? String.valueOf((long)ans) :
                            String.format("%.4f", ans).replaceAll("0+$","").replaceAll("\\.$","");
                        String q = fracStr+"% "+s("of","من")+" "+p2+"% "+s("of","من")+" "+base+" = ?";
                        return new String[]{aS, q};
                    }
                }
            }

            case "complex_add": {
                int ar=random.nextInt(15)+2, ai=random.nextInt(15)+2, br2=random.nextInt(10)+2, bi=random.nextInt(10)+2;
                if (random.nextBoolean()) {
                    int sqR=ar*ar-ai*ai, sqI=2*ar*ai, resR=sqR-br2, resI=sqI-bi;
                    return new String[]{resR+"+"+resI+"i", "("+ar+" + "+ai+"i)² - ("+br2+" + "+bi+"i)\n= ?"};
                } else {
                    return new String[]{(ar+br2)+"+"+(ai+bi)+"i", "("+ar+" + "+ai+"i) + ("+br2+" + "+bi+"i)\n= ?"};
                }
            }

            case "complex_mul": {
                int ar=random.nextInt(12)+2, ai=random.nextInt(12)+2, cr=random.nextInt(12)+2, ci=random.nextInt(12)+2;
                if (random.nextBoolean()) ai=-ai;
                int resR=ar*cr-ai*ci, resI=ar*ci+ai*cr;
                String aiStr=ai>=0?" + "+ai+"i":" - "+Math.abs(ai)+"i";
                return new String[]{resR+(resI>=0?"+":"")+resI+"i", "("+ar+aiStr+")("+cr+" + "+ci+"i)\n= ?"};
            }

            // ── PHYSICS: Motion ──────────────────────────────────────────
            case "phys_motion": {
                // g=10 throughout. All answers are clean integers or 1dp max.
                int variant = random.nextInt(diff.equals("easy") ? 3 : diff.equals("medium") ? 3 : 2);
                switch (diff) {
                    case "easy": {
                        // Single formula, solve for non-obvious variable
                        switch (variant) {
                            case 0: { // v=u+at, solve for t
                                int u = random.nextInt(6)*5; // 0,5,10,15,20,25
                                int v = u + (random.nextInt(5)+2)*5; // always > u
                                a = (random.nextInt(4)+2); // 2-5
                                int t = (v-u)/a;
                                return new String[]{String.valueOf(t),
                                    s("A car accelerates from ","سيارة تتسارع من ")+u+s(" m/s to "," م/ث إلى ")+v+s(" m/s\nAcceleration = "," م/ث\nالتسارع = ")+a+s(" m/s²\nTime = ?"," م/ث²\nالزمن = ؟")};
                            }
                            case 1: { // s=½at² (from rest), solve for s
                                a = (random.nextInt(4)+1)*2; // 2,4,6,8
                                int t = random.nextInt(5)+2; // 2-6
                                int s = a*t*t/2;
                                return new String[]{String.valueOf(s),
                                    s("Object starts from rest\na = ","جسم يبدأ من السكون\nت = ")+a+s(" m/s², t = "," م/ث²، ز = ")+t+s("s\nDistance = ?"," ث\nالمسافة = ؟")};
                            }
                            default: { // v=u+at, solve for a
                                int u = random.nextInt(4)*10; // 0-30
                                int t = random.nextInt(4)+2; // 2-5
                                a = random.nextInt(5)+1; // 1-5
                                int v = u + a*t;
                                return new String[]{String.valueOf(a),
                                    s("Speed changes from ","السرعة تتغير من ")+u+s(" to "," إلى ")+v+s(" m/s in "," م/ث في ")+t+s("s\nAcceleration = ?"," ث\nالتسارع = ؟")};
                            }
                        }
                    }
                    case "medium": {
                        // Two-step: combine two motion equations
                        switch (variant) {
                            case 0: { // Find distance using v²=u²+2as
                                int u = (random.nextInt(4)+1)*5; // 5-20
                                int v = 0; // braking to stop
                                a = (random.nextInt(4)+1)*2; // deceleration 2-8
                                int s = (u*u)/(2*a);
                                return new String[]{String.valueOf(s),
                                    s("A car at ","سيارة بسرعة ")+u+s(" m/s brakes at "," م/ث تكبح بتسارع ")+a+s(" m/s²\nStopping distance = ?"," م/ث²\nمسافة التوقف = ؟")};
                            }
                            case 1: { // Free fall: find v after falling h meters
                                int h = (random.nextInt(6)+1)*5; // 5-30m
                                int v2 = 2*10*h; // v²=2gh
                                int v = (int)Math.round(Math.sqrt(v2));
                                if (v*v != v2) { h = 20; v = 20; } // fallback to clean number
                                return new String[]{String.valueOf(v),
                                    s("A ball is dropped from ","كرة تسقط من ارتفاع ")+h+s("m height\ng = 10\nSpeed at ground = ?"," م\nج = ١٠\nالسرعة عند الأرض = ؟")};
                            }
                            default: { // s=ut+½at², given v and a find s
                                int u = (random.nextInt(3)+1)*10; // 10-30
                                a = (random.nextInt(3)+1)*2; // 2-6
                                int t = random.nextInt(4)+2; // 2-5
                                int s = u*t + a*t*t/2;
                                return new String[]{String.valueOf(s),
                                    s("u = ","ع₀ = ")+u+s(" m/s, a = "," م/ث، ت = ")+a+s(" m/s², t = "," م/ث²، ز = ")+t+s("s\nDistance s = ut + ½at²\ns = ?"," ث\nالمسافة م = ع₀ز + ½تز²\nم = ؟")};
                            }
                        }
                    }
                    case "hard": { // Canvas: v-t graph
                        return generateVtGraphProblem("distance");
                    }
                    case "veryhard": { // Canvas: v-t graph, find acceleration from slope
                        return generateVtGraphProblem("acceleration");
                    }
                    default: { // expert: projectile-like two phase
                        int u = (random.nextInt(4)+2)*10; // 20-50
                        // Throw up: time to top = u/g, max height = u²/2g
                        int tUp = u/10;
                        int hMax = u*u/20;
                        int tTotal = 2*tUp;
                        int pick = random.nextInt(2);
                        if (pick == 0) {
                            return new String[]{String.valueOf(hMax),
                                s("Ball thrown UP at ","كرة تُرمى لأعلى بسرعة ")+u+s(" m/s\ng = 10\nMax height = ?"," م/ث\nج = ١٠\nأقصى ارتفاع = ؟")};
                        } else {
                            return new String[]{String.valueOf(tTotal),
                                s("Ball thrown UP at ","كرة تُرمى لأعلى بسرعة ")+u+s(" m/s\ng = 10\nTotal air time = ?"," م/ث\nج = ١٠\nالزمن الكلي = ؟")};
                        }
                    }
                }
            }

            // ── PHYSICS: Forces ──────────────────────────────────────────
            case "phys_forces": {
                switch (diff) {
                    case "easy": {
                        int pick = random.nextInt(3);
                        if (pick == 0) { // F=ma, solve for m
                            a = random.nextInt(8)+2; int m = random.nextInt(15)+3; int f=m*a;
                            return new String[]{String.valueOf(m),
                                s("Force = ","القوة = ")+f+s("N, acceleration = ","ن، التسارع = ")+a+s(" m/s²\nMass = ?"," م/ث²\nالكتلة = ؟")};
                        } else if (pick == 1) { // W=mg, solve for m
                            int m = random.nextInt(20)+5; int w=m*10;
                            return new String[]{String.valueOf(m),
                                s("An object weighs ","جسم وزنه ")+w+s("N\ng = 10\nMass = ?"," ن\nج = ١٠\nالكتلة = ؟")};
                        } else { // F=ma, solve for a
                            int m = random.nextInt(10)+2; int f=(random.nextInt(8)+2)*m;
                            return new String[]{String.valueOf(f/m),
                                s("A ","كتلة ")+m+s("kg box, force ","كجم، قوة ")+f+s("N\nAcceleration = ?"," ن\nالتسارع = ؟")};
                        }
                    }
                    case "medium": { // Net force with friction
                        int m = random.nextInt(10)+5; // 5-14
                        int push = (random.nextInt(6)+3)*10; // 30-80
                        int friction = (random.nextInt(3)+1)*10; // 10-30
                        int net = push - friction;
                        int acc = net / m;
                        if (net % m != 0) { m = 5; push = 40; friction = 10; net = 30; acc = 6; }
                        return new String[]{String.valueOf(acc),
                            s("Push = ","قوة الدفع = ")+push+s("N, friction = ","ن، الاحتكاك = ")+friction+s("N\nMass = ","ن\nالكتلة = ")+m+s("kg\nAcceleration = ?"," كجم\nالتسارع = ؟")};
                    }
                    case "hard": { // Two forces at right angles, find resultant
                        int[] pairs = {3,4,5, 5,12,13, 6,8,10, 8,15,17};
                        int idx = random.nextInt(4)*3;
                        int f1=pairs[idx]*10, f2=pairs[idx+1]*10, fr=pairs[idx+2]*10;
                        return new String[]{String.valueOf(fr),
                            s("Two forces: ","قوتان: ")+f1+s("N right + ","ن يمين + ")+f2+s("N up\nResultant = ?"," ن أعلى\nالمحصلة = ؟")};
                    }
                    case "veryhard": { // Elevator problem
                        int m = (random.nextInt(6)+5)*10; // 50-100
                        a = random.nextInt(3)+2; // 2-4
                        boolean goingUp = random.nextBoolean();
                        int apparent = goingUp ? m*(10+a) : m*(10-a);
                        return new String[]{String.valueOf(apparent),
                            s("Person ","شخص كتلته ")+m+s("kg in elevator\n"," كجم في مصعد\n")+
                            (goingUp ? s("Accelerating UP at ","يتسارع لأعلى ") : s("Accelerating DOWN at ","يتسارع لأسفل "))+
                            a+s(" m/s², g=10\nScale reading (N) = ?"," م/ث²، ج=١٠\nقراءة الميزان (ن) = ؟")};
                    }
                    default: { // expert: inclined plane
                        int m = random.nextInt(10)+5;
                        // Use 30° or 60° for clean sin values
                        boolean is30 = random.nextBoolean();
                        int angle = is30 ? 30 : 60;
                        // Component along plane = mg sin θ
                        // sin30=0.5, sin60≈0.87 → use 30 for clean answer
                        int mgSin = is30 ? m*10/2 : (int)Math.round(m*10*0.87);
                        if (!is30) { m = 10; mgSin = 87; } // force clean for 60°
                        if (is30) {
                            return new String[]{String.valueOf(mgSin),
                                s("Block ","كتلة ")+m+s("kg on a ","كجم على سطح مائل ")+angle+s("° slope\ng = 10, sin30° = 0.5\nForce along slope = ?"," °\nج = ١٠، جا٣٠° = ٠٫٥\nالقوة على المنحدر = ؟")};
                        } else {
                            return new String[]{String.valueOf(mgSin),
                                s("Block ","كتلة ")+m+s("kg on a ","كجم على سطح مائل ")+angle+s("° slope\ng = 10, sin60° = 0.87\nForce along slope = ?"," °\nج = ١٠، جا٦٠° = ٠٫٨٧\nالقوة على المنحدر = ؟")};
                        }
                    }
                }
            }

            // ── PHYSICS: Energy ──────────────────────────────────────────
            case "phys_energy": {
                switch (diff) {
                    case "easy": {
                        int pick = random.nextInt(3);
                        if (pick == 0) { // KE=½mv², solve for KE
                            int m = random.nextInt(8)+2; int v = (random.nextInt(5)+1)*2; // even for clean ½
                            int ke = m*v*v/2;
                            return new String[]{String.valueOf(ke),
                                s("Mass = ","الكتلة = ")+m+s("kg, speed = ","كجم، السرعة = ")+v+s(" m/s\nKinetic energy = ?"," م/ث\nالطاقة الحركية = ؟")};
                        } else if (pick == 1) { // PE=mgh, solve for h
                            int m = random.nextInt(6)+2; int pe = m*10*(random.nextInt(5)+2);
                            int h = pe/(m*10);
                            return new String[]{String.valueOf(h),
                                s("PE = ","ط.و = ")+pe+s("J, mass = ","ج، الكتلة = ")+m+s("kg, g=10\nHeight = ?"," كجم، ج=١٠\nالارتفاع = ؟")};
                        } else { // W=Fd, solve for d
                            int f = (random.nextInt(8)+2)*10; int w = f*(random.nextInt(8)+2);
                            int dd = w/f;
                            return new String[]{String.valueOf(dd),
                                s("Work = ","الشغل = ")+w+s("J, force = ","ج، القوة = ")+f+s("N\nDistance = ?"," ن\nالمسافة = ؟")};
                        }
                    }
                    case "medium": { // Conservation: PE→KE
                        int m = random.nextInt(5)+2;
                        int h = (random.nextInt(6)+2)*5; // 10-35
                        // v = √(2gh)
                        int v2 = 2*10*h;
                        int v = (int)Math.round(Math.sqrt(v2));
                        if (v*v != v2) { h = 20; v = 20; }
                        return new String[]{String.valueOf(v),
                            s("A ","كتلة ")+m+s("kg ball slides from ","كجم تنزلق من ارتفاع ")+h+s("m\nNo friction, g=10\nSpeed at bottom = ?"," م\nبدون احتكاك، ج=١٠\nالسرعة عند الأسفل = ؟")};
                    }
                    case "hard": { // Find height from KE
                        int m = random.nextInt(4)+2;
                        int v = (random.nextInt(4)+2)*10; // 20-50
                        int h = v*v/(2*10);
                        return new String[]{String.valueOf(h),
                            s("Ball thrown up at ","كرة ألقيت لأعلى بسرعة ")+v+s(" m/s, mass ","م/ث، كتلة ")+m+s("kg\ng=10\nMax height = ?"," كجم\nج=١٠\nأقصى ارتفاع = ؟")};
                    }
                    case "veryhard": { // Work-energy theorem
                        int m = random.nextInt(5)+3; int u = (random.nextInt(3)+1)*10; int v = u + (random.nextInt(3)+1)*10;
                        int work = m*(v*v - u*u)/2;
                        return new String[]{String.valueOf(work),
                            s("Mass ","كتلة ")+m+s("kg speeds up\nfrom ","كجم تتسارع\nمن ")+u+s(" to "," إلى ")+v+s(" m/s\nNet work done = ?"," م/ث\nالشغل المبذول = ؟")};
                    }
                    default: { // expert: ramp with friction
                        int m = 5; int h = 20; int friction = 100; d = 40;
                        // PE = mgh = 5*10*20 = 1000, friction work = 100*40 = 4000... too much
                        // Simpler: PE at top → KE at bottom minus friction
                        m = 4; h = 10; d = 10; friction = 20;
                        int pe = m*10*h; // 400
                        int fWork = friction*d; // 200
                        int ke = pe - fWork; // 200
                        // ½mv² = 200 → v² = 100 → v = 10
                        return new String[]{"10",
                            s("Block ","كتلة ")+m+s("kg slides down ","كجم تنزلق ")+h+s("m ramp (","م على منحدر (")+d+s("m long)\nFriction = ","م طول)\nالاحتكاك = ")+friction+s("N, g=10\nSpeed at bottom = ?"," ن، ج=١٠\nالسرعة عند الأسفل = ؟")};
                    }
                }
            }

            // ── PHYSICS: Electricity ─────────────────────────────────────
            case "phys_electricity": {
                switch (diff) {
                    case "easy": {
                        int pick = random.nextInt(3);
                        if (pick == 0) { // V=IR, solve for I
                            int v = (random.nextInt(10)+1)*12; int r = (random.nextInt(6)+2)*2;
                            if (v % r != 0) { v = 24; r = 4; }
                            return new String[]{String.valueOf(v/r),
                                s("Voltage = ","الجهد = ")+v+s("V, resistance = ","ف، المقاومة = ")+r+s("Ω\nCurrent = ?"," Ω\nالتيار = ؟")};
                        } else if (pick == 1) { // P=IV, solve for P
                            int i = random.nextInt(8)+2; int v = (random.nextInt(10)+1)*10;
                            return new String[]{String.valueOf(i*v),
                                s("Current = ","التيار = ")+i+s("A, voltage = ","أ، الجهد = ")+v+s("V\nPower = ?"," ف\nالقدرة = ؟")};
                        } else { // V=IR, solve for R
                            int i = random.nextInt(5)+2; int r = random.nextInt(10)+3;
                            return new String[]{String.valueOf(r),
                                s("Voltage = ","الجهد = ")+(i*r)+s("V, current = ","ف، التيار = ")+i+s("A\nResistance = ?"," أ\nالمقاومة = ؟")};
                        }
                    }
                    case "medium": { // Series circuit: total R, then find I
                        int r1 = (random.nextInt(5)+1)*2; int r2 = (random.nextInt(5)+1)*2;
                        int v = (r1+r2)*(random.nextInt(3)+2);
                        int i = v/(r1+r2);
                        return new String[]{String.valueOf(i),
                            s("Series: R₁=","توالي: م₁=")+r1+s("Ω, R₂=","Ω، م₂=")+r2+s("Ω\nVoltage = ","Ω\nالجهد = ")+v+s("V\nCurrent = ?"," ف\nالتيار = ؟")};
                    }
                    case "hard": { // Canvas: series circuit diagram
                        int r1 = (random.nextInt(4)+2)*2; // 4-10
                        int r2 = (random.nextInt(4)+2)*2;
                        int rTotal = r1 + r2;
                        int v = rTotal * (random.nextInt(3)+2);
                        int i = v / rTotal;
                        return new String[]{String.valueOf(i),
                            s("Find the current","أوجد التيار")+"\nV = "+v+s("V","ف"),
                            "circuit_series", String.valueOf(r1), String.valueOf(r2), String.valueOf(v)};
                    }
                    case "veryhard": { // Canvas: parallel circuit
                        // Use resistors where parallel R is clean
                        int r1 = 6; int r2 = 3; // parallel = 2Ω
                        int rP = 2;
                        int v = rP * (random.nextInt(4)+3); // 6-12
                        int iTotal = v / rP;
                        return new String[]{String.valueOf(iTotal),
                            s("Find total current","أوجد التيار الكلي")+"\nV = "+v+s("V","ف"),
                            "circuit_parallel", String.valueOf(r1), String.valueOf(r2), String.valueOf(v)};
                    }
                    default: { // expert: power in one resistor of series
                        int r1 = random.nextInt(4)+2; int r2 = random.nextInt(4)+2;
                        int v = (r1+r2)*(random.nextInt(3)+2);
                        int i = v/(r1+r2);
                        int p1 = i*i*r1;
                        return new String[]{String.valueOf(p1),
                            s("Series: R₁=","توالي: م₁=")+r1+s("Ω, R₂=","Ω، م₂=")+r2+s("Ω, V=","Ω، ج=")+v+s("V\nPower in R₁ (W) = ?"," ف\nالقدرة في م₁ (واط) = ؟")};
                    }
                }
            }

            // ── PHYSICS: Motion Graphs (always uses canvas) ──────────────
            case "phys_graphs": {
                switch (diff) {
                    case "easy":
                    case "medium":
                        return generateVtGraphProblem("distance");
                    case "hard":
                    case "veryhard":
                        return generateVtGraphProblem("acceleration");
                    default:
                        return generateVtGraphProblem(random.nextBoolean() ? "distance" : "acceleration");
                }
            }

            // ── PHYSICS: Pressure & Density ──────────────────────────────
            case "phys_pressure": {
                switch (diff) {
                    case "easy": {
                        int pick = random.nextInt(2);
                        if (pick == 0) { // P=F/A, solve for P
                            int f = (random.nextInt(10)+2)*10; a = random.nextInt(5)+2;
                            return new String[]{String.valueOf(f/a),
                                s("Force = ","القوة = ")+f+s("N, area = ","ن، المساحة = ")+a+s("m²\nPressure = ?"," م²\nالضغط = ؟")};
                        } else { // ρ=m/V, solve for ρ
                            int m = (random.nextInt(8)+2)*10; int v = random.nextInt(5)+2;
                            if (m%v!=0) { m=60; v=3; }
                            return new String[]{String.valueOf(m/v),
                                s("Mass = ","الكتلة = ")+m+s("kg, volume = ","كجم، الحجم = ")+v+s("m³\nDensity = ?"," م³\nالكثافة = ؟")};
                        }
                    }
                    case "medium": { // P=F/A, solve for A
                        int p = (random.nextInt(5)+2)*100; int f = p*(random.nextInt(4)+2);
                        return new String[]{String.valueOf(f/p),
                            s("Pressure = ","الضغط = ")+p+s("Pa, force = ","با، القوة = ")+f+s("N\nArea = ?"," ن\nالمساحة = ؟")};
                    }
                    case "hard": { // Fluid pressure: P=ρgh
                        int rho = 1000; int h = random.nextInt(8)+2;
                        int p = rho*10*h;
                        return new String[]{String.valueOf(p),
                            s("Water density = 1000 kg/m³\nDepth = ","كثافة الماء = ١٠٠٠ كجم/م³\nالعمق = ")+h+s("m, g=10\nPressure = ?"," م، ج=١٠\nالضغط = ؟")};
                    }
                    case "veryhard": { // Hydraulic press: F1/A1 = F2/A2
                        int a1 = random.nextInt(3)+2; int a2 = a1*(random.nextInt(4)+3);
                        int f1 = (random.nextInt(5)+2)*10;
                        int f2 = f1*a2/a1;
                        return new String[]{String.valueOf(f2),
                            s("Hydraulic press:\nA₁=","مكبس هيدروليكي:\nم₁=")+a1+s("m², F₁=","م²، ق₁=")+f1+s("N\nA₂=","ن\nم₂=")+a2+s("m²\nF₂ = ?"," م²\nق₂ = ؟")};
                    }
                    default: { // expert: buoyancy
                        int vol = random.nextInt(3)+1; // 1-3 m³
                        int rhoObj = random.nextInt(3)*100+500; // 500-700
                        int rhoW = 1000;
                        int weight = rhoObj*10*vol;
                        int buoyancy = rhoW*10*vol;
                        int net = buoyancy - weight; // positive = floats
                        return new String[]{String.valueOf(net),
                            s("Object: ","جسم: ")+vol+s("m³, density=","م³، كثافة=")+rhoObj+s(" kg/m³\nWater: 1000 kg/m³, g=10\nNet upward force (N) = ?"," كجم/م³\nالماء: ١٠٠٠ كجم/م³، ج=١٠\nالقوة الصافية لأعلى (ن) = ؟")};
                    }
                }
            }

            default: {
                a=random.nextInt(90)+10; b=random.nextInt(90)+10;
                return new String[]{String.valueOf(a+b), a+" + "+b};
            }
        }
    }

    // ── V-T Graph problem generator ────────────────────────────────
    private String[] generateVtGraphProblem(String solveFor) {
        // Generate a 2-segment v-t graph: constant velocity then acceleration (or vice versa)
        int v1 = (random.nextInt(4)+1)*5;  // 5-20 m/s
        int t1 = random.nextInt(3)+2;       // 2-4 seconds (first segment)
        int v2 = (random.nextInt(4)+1)*5 + v1; // higher than v1
        int t2 = random.nextInt(3)+2;       // 2-4 seconds (second segment)

        // Segment 1: constant velocity v1 for t1 seconds → distance = v1*t1
        // Segment 2: accelerate from v1 to v2 over t2 seconds → distance = (v1+v2)*t2/2
        int dist1 = v1 * t1;
        int dist2 = (v1 + v2) * t2 / 2;
        if ((v1 + v2) * t2 % 2 != 0) { v2 = v1 + 10; t2 = 2; dist2 = (v1 + v2) * t2 / 2; }
        int totalDist = dist1 + dist2;
        int acceleration = (v2 - v1) / t2;
        if ((v2 - v1) % t2 != 0) { v2 = v1 + t2 * 5; acceleration = 5; dist2 = (v1 + v2) * t2 / 2; totalDist = dist1 + dist2; }

        if (solveFor.equals("distance")) {
            return new String[]{String.valueOf(totalDist),
                s("From the v-t graph:\nTotal distance = ?", "من الرسم البياني ع-ز:\nالمسافة الكلية = ؟"),
                "vt_graph", String.valueOf(v1), String.valueOf(t1), String.valueOf(v2), String.valueOf(t2)};
        } else {
            return new String[]{String.valueOf(acceleration),
                s("From the v-t graph:\nAcceleration in phase 2 = ?", "من الرسم البياني ع-ز:\nالتسارع في المرحلة ٢ = ؟"),
                "vt_graph", String.valueOf(v1), String.valueOf(t1), String.valueOf(v2), String.valueOf(t2)};
        }
    }

    private boolean shouldBeNeg(String diff, double easy, double medium, double hard, double veryhard) {
        double p;
        switch (diff) {
            case "easy":     p=easy;     break;
            case "medium":   p=medium;   break;
            case "hard":     p=hard;     break;
            case "veryhard": p=veryhard; break;
            default:         p=0.5;      break;
        }
        return random.nextDouble() < p;
    }

    // ── Geometry shape drawing (Bitmap → ImageView) ───────────────────

    private void drawGeometryShape(String type, String[] eqData) {
        boolean isGeometry = type.equals("circle_area") || type.equals("arc_length")
                || type.equals("sector_area") || type.equals("chord")
                || type.equals("vt_graph") || type.equals("circuit_series") || type.equals("circuit_parallel");

        if (shapeView == null || !isGeometry || eqData.length < 4) {
            if (shapeView != null) shapeView.setVisibility(View.GONE);
            return;
        }

        int size = 320;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.TRANSPARENT);

        Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        circlePaint.setStyle(Paint.Style.STROKE);
        circlePaint.setColor(0xFF3B82F6);
        circlePaint.setStrokeWidth(4f);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x443B82F6);

        Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setColor(0xFF888888);
        dashPaint.setStrokeWidth(2f);
        dashPaint.setPathEffect(new DashPathEffect(new float[]{10, 6}, 0));

        Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(Color.WHITE);
        labelPaint.setTextSize(28f);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        Paint smallLabel = new Paint(Paint.ANTI_ALIAS_FLAG);
        smallLabel.setColor(0xFFAAAAAA);
        smallLabel.setTextSize(22f);
        smallLabel.setTextAlign(Paint.Align.CENTER);

        Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        accentPaint.setStyle(Paint.Style.STROKE);
        accentPaint.setColor(0xFFF97316);
        accentPaint.setStrokeWidth(5f);

        Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setColor(0xFF888888);
        dotPaint.setStyle(Paint.Style.FILL);

        float cx = size / 2f, cy = size / 2f, maxR = size * 0.36f;

        switch (type) {
            case "circle_area": {
                canvas.drawCircle(cx, cy, maxR, circlePaint);
                canvas.drawLine(cx, cy, cx + maxR, cy, dashPaint);
                canvas.drawCircle(cx, cy, 5f, dotPaint);
                canvas.drawText("r = " + eqData[3], cx + maxR / 2, cy - 12, smallLabel);
                canvas.drawText(s("Area = ?", "المساحة = ؟"), cx, cy + maxR + 38, labelPaint);
                break;
            }
            case "arc_length": {
                int theta = Integer.parseInt(eqData[4]);
                RectF oval = new RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR);
                canvas.drawOval(oval, circlePaint);
                Paint arcP = new Paint(accentPaint);
                arcP.setStrokeWidth(6f);
                canvas.drawArc(oval, -90, theta, false, arcP);
                canvas.drawText(theta + "°", cx, cy - 12, smallLabel);
                canvas.drawText("r = " + eqData[3], cx, cy + 26, smallLabel);
                canvas.drawText(s("Arc = ?", "القوس = ؟"), cx, cy + maxR + 38, labelPaint);
                break;
            }
            case "sector_area": {
                int theta = Integer.parseInt(eqData[4]);
                RectF oval = new RectF(cx - maxR, cy - maxR, cx + maxR, cy + maxR);
                canvas.drawOval(oval, circlePaint);
                canvas.drawArc(oval, -90, theta, true, fillPaint);
                Paint arcP = new Paint(accentPaint);
                canvas.drawArc(oval, -90, theta, true, arcP);
                canvas.drawText(theta + "°", cx, cy - 12, smallLabel);
                canvas.drawText("r = " + eqData[3], cx, cy + 26, smallLabel);
                canvas.drawText(s("Sector = ?", "القطاع = ؟"), cx, cy + maxR + 38, labelPaint);
                break;
            }
            case "chord": {
                int rVal = Integer.parseInt(eqData[3]);
                int dVal = Integer.parseInt(eqData[4]);
                canvas.drawCircle(cx, cy, maxR, circlePaint);
                float ratio = (float) dVal / rVal;
                float perpY = cy + ratio * maxR;
                float halfChord = (float) Math.sqrt(maxR * maxR - (ratio * maxR) * (ratio * maxR));
                accentPaint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(cx - halfChord, perpY, cx + halfChord, perpY, accentPaint);
                canvas.drawLine(cx, cy, cx, perpY, dashPaint);
                canvas.drawText("d = " + dVal, cx + 22, (cy + perpY) / 2 + 8, smallLabel);
                canvas.drawText(s("chord = ?", "الوتر = ؟"), cx, perpY + 36, labelPaint);
                canvas.drawText("r = " + rVal, cx + maxR / 2 + 10, cy - 10, smallLabel);
                canvas.drawCircle(cx, cy, 5f, dotPaint);
                break;
            }

            // ── Physics: V-T Graph ──────────────────────────────────────
            case "vt_graph": {
                int v1 = Integer.parseInt(eqData[3]);
                int t1 = Integer.parseInt(eqData[4]);
                int v2 = Integer.parseInt(eqData[5]);
                int t2 = Integer.parseInt(eqData[6]);
                int tTotal = t1 + t2;
                int vMax = Math.max(v1, v2);

                // Axes
                float axisL = 50, axisB = size - 50, axisR = size - 30, axisT = 30;
                float graphW = axisR - axisL, graphH = axisB - axisT;

                Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                axisPaint.setColor(0xFF888888);
                axisPaint.setStrokeWidth(2f);
                canvas.drawLine(axisL, axisT, axisL, axisB, axisPaint); // Y axis
                canvas.drawLine(axisL, axisB, axisR, axisB, axisPaint); // X axis

                // Scale
                float xScale = graphW / (tTotal + 1);
                float yScale = graphH / (vMax + 5);

                // Plot points
                float x0 = axisL, y0 = axisB - v1 * yScale;
                float x1 = axisL + t1 * xScale, y1 = axisB - v1 * yScale;
                float x2 = axisL + tTotal * xScale, y2 = axisB - v2 * yScale;

                // Shaded area (distance)
                Paint areaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                areaPaint.setStyle(Paint.Style.FILL);
                areaPaint.setColor(0x223B82F6);
                Path areaPath = new Path();
                areaPath.moveTo(x0, axisB); areaPath.lineTo(x0, y0);
                areaPath.lineTo(x1, y1); areaPath.lineTo(x2, y2);
                areaPath.lineTo(x2, axisB); areaPath.close();
                canvas.drawPath(areaPath, areaPaint);

                // Lines
                Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                linePaint.setStyle(Paint.Style.STROKE);
                linePaint.setColor(0xFF3B82F6);
                linePaint.setStrokeWidth(4f);
                canvas.drawLine(x0, y0, x1, y1, linePaint); // constant v
                linePaint.setColor(0xFFF97316);
                canvas.drawLine(x1, y1, x2, y2, linePaint); // acceleration

                // Labels
                Paint lbl = new Paint(Paint.ANTI_ALIAS_FLAG);
                lbl.setColor(Color.WHITE); lbl.setTextSize(20f);
                canvas.drawText(v1+"", axisL - 40, y0 + 6, lbl);
                canvas.drawText(v2+"", axisL - 40, y2 + 6, lbl);
                lbl.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(t1+"s", x1, axisB + 25, lbl);
                canvas.drawText((tTotal)+"s", x2, axisB + 25, lbl);
                lbl.setColor(0xFF888888); lbl.setTextSize(18f);
                canvas.drawText("v", axisL - 10, axisT + 10, lbl);
                canvas.drawText("t", axisR + 5, axisB + 5, lbl);

                // Dots at vertices
                canvas.drawCircle(x0, y0, 5f, dotPaint);
                canvas.drawCircle(x1, y1, 5f, dotPaint);
                canvas.drawCircle(x2, y2, 5f, dotPaint);
                break;
            }

            // ── Physics: Series Circuit ─────────────────────────────────
            case "circuit_series": {
                int r1 = Integer.parseInt(eqData[3]);
                int r2 = Integer.parseInt(eqData[4]);
                int voltage = Integer.parseInt(eqData[5]);

                Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                wirePaint.setStyle(Paint.Style.STROKE);
                wirePaint.setColor(0xFF3B82F6);
                wirePaint.setStrokeWidth(3f);

                // Battery at top, two resistors at bottom
                float bx = cx, by = 60;
                float ly = size - 80; // resistor line y
                float lx1 = cx - 60, lx2 = cx + 60;

                // Wires: battery → left → R1 → R2 → right → battery
                canvas.drawLine(bx, by, bx - 80, by, wirePaint);
                canvas.drawLine(bx - 80, by, bx - 80, ly, wirePaint);
                canvas.drawLine(bx - 80, ly, lx1 - 20, ly, wirePaint);
                // R1 box
                canvas.drawRect(lx1 - 20, ly - 15, lx1 + 20, ly + 15, accentPaint);
                canvas.drawLine(lx1 + 20, ly, lx2 - 20, ly, wirePaint);
                // R2 box
                canvas.drawRect(lx2 - 20, ly - 15, lx2 + 20, ly + 15, accentPaint);
                canvas.drawLine(lx2 + 20, ly, bx + 80, ly, wirePaint);
                canvas.drawLine(bx + 80, ly, bx + 80, by, wirePaint);
                canvas.drawLine(bx + 80, by, bx, by, wirePaint);

                // Battery symbol
                canvas.drawLine(bx - 8, by - 12, bx - 8, by + 12, labelPaint);
                canvas.drawLine(bx + 8, by - 6, bx + 8, by + 6, labelPaint);

                // Labels
                Paint lbl2 = new Paint(Paint.ANTI_ALIAS_FLAG);
                lbl2.setColor(Color.WHITE); lbl2.setTextSize(22f);
                lbl2.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(r1+"Ω", lx1, ly - 22, lbl2);
                canvas.drawText(r2+"Ω", lx2, ly - 22, lbl2);
                canvas.drawText(voltage+"V", bx, by + 35, lbl2);
                lbl2.setColor(0xFF888888); lbl2.setTextSize(18f);
                canvas.drawText("I = ?", cx, ly + 40, lbl2);
                break;
            }

            // ── Physics: Parallel Circuit ────────────────────────────────
            case "circuit_parallel": {
                int r1 = Integer.parseInt(eqData[3]);
                int r2 = Integer.parseInt(eqData[4]);
                int voltage = Integer.parseInt(eqData[5]);

                Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                wirePaint.setStyle(Paint.Style.STROKE);
                wirePaint.setColor(0xFF3B82F6);
                wirePaint.setStrokeWidth(3f);

                // Two parallel branches
                float topY = 80, botY = size - 80;
                float leftX = cx - 60, rightX = cx + 60;

                // Top wire
                canvas.drawLine(cx - 80, topY, cx + 80, topY, wirePaint);
                // Bottom wire
                canvas.drawLine(cx - 80, botY, cx + 80, botY, wirePaint);
                // Left verticals to branches
                canvas.drawLine(cx - 80, topY, cx - 80, botY, wirePaint);
                canvas.drawLine(cx + 80, topY, cx + 80, botY, wirePaint);

                // Branch 1 (left)
                float b1x = leftX, b1yT = topY + 50, b1yB = botY - 50;
                canvas.drawLine(cx - 80, topY, cx - 80, b1yT - 15, wirePaint);
                canvas.drawRect(cx - 80 - 15, b1yT - 15, cx - 80 + 15, b1yT + 25, accentPaint);
                canvas.drawLine(cx - 80, b1yT + 25, cx - 80, botY, wirePaint);

                // Branch 2 (right)
                canvas.drawLine(cx + 80, topY, cx + 80, b1yT - 15, wirePaint);
                canvas.drawRect(cx + 80 - 15, b1yT - 15, cx + 80 + 15, b1yT + 25, accentPaint);
                canvas.drawLine(cx + 80, b1yT + 25, cx + 80, botY, wirePaint);

                // Battery on left side
                canvas.drawLine(cx - 100, topY, cx - 100, botY, wirePaint);
                canvas.drawLine(cx - 80, topY, cx - 100, topY, wirePaint);
                canvas.drawLine(cx - 80, botY, cx - 100, botY, wirePaint);
                float batY = (topY + botY) / 2;
                canvas.drawLine(cx - 106, batY - 12, cx - 106, batY + 12, labelPaint);
                canvas.drawLine(cx - 94, batY - 6, cx - 94, batY + 6, labelPaint);

                Paint lbl3 = new Paint(Paint.ANTI_ALIAS_FLAG);
                lbl3.setColor(Color.WHITE); lbl3.setTextSize(22f);
                lbl3.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(r1+"Ω", cx - 80, b1yT + 50, lbl3);
                canvas.drawText(r2+"Ω", cx + 80, b1yT + 50, lbl3);
                canvas.drawText(voltage+"V", cx - 120, batY + 6, lbl3);
                lbl3.setColor(0xFF888888); lbl3.setTextSize(18f);
                canvas.drawText("I = ?", cx, botY + 30, lbl3);
                break;
            }
        }

        shapeView.setImageBitmap(bmp);
        shapeView.setVisibility(View.VISIBLE);
    }

    // ── Lifecycle ─────────────────────────────────────────────────────

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (isPreviewMode) { dismiss(); return; }
        startActivity(buildRelaunchIntent());
    }

    @Override public void onBackPressed() {
        if (isPreviewMode) { dismiss(); return; }
        // Real alarm — back is blocked
    }

    /** Returns true if the app language is set to Arabic */
    private boolean isArabic() {
        try {
            String raw = getSharedPreferences("UWUWidget", MODE_PRIVATE)
                    .getString("widget_data", "{}");
            return "ar".equals(new org.json.JSONObject(raw).optString("language", "en"));
        } catch (Exception e) {
            return false;
        }
    }

    /** Returns Arabic string if language is Arabic, English otherwise */
    private String s(String en, String ar) {
        return isArabic() ? ar : en;
    }
    private Intent buildRelaunchIntent() {
        Intent i = new Intent(this, AlarmActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE, tvTitle != null ? tvTitle.getText().toString() : "");
        i.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,  tvTime  != null ? tvTime.getText().toString()  : "");
        i.putExtra(AlarmReceiver.EXTRA_EVENT_ID,    eventId);
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] tp : equationTypesList) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", tp[0]); o.put("difficulty", tp[1]); arr.put(o);
            }
            i.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, arr.toString());
        } catch (Exception e) { i.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, "[]"); }
        i.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,   equationsTotal);
        i.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,  snoozeMins);
        i.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT, snoozeLimit);
        i.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT, snoozeCount);
        i.putExtra(AlarmReceiver.EXTRA_RINGTONE,    ringtoneUri != null ? ringtoneUri : "");
        i.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE, gentleWake);
        i.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK, wakeUpCheck);
        i.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,  safetyStop);
        i.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        i.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,      eqTimerSecs);
        return i;
    }

    /** Schedule an immediate re-fire via AlarmManager (1 second from now) */
    @Override
    protected void onDestroy() {
        super.onDestroy();
        clockHandler.removeCallbacks(clockRunnable);
        previewHandler.removeCallbacksAndMessages(null);
        stopSound();
        if (!isPreviewMode && getSharedPreferences(PREFS_ALARM, MODE_PRIVATE)
                .getBoolean(PREF_ACTIVE, false)) {
            // Try instant relaunch first (works if app still has foreground token)
            try { startActivity(buildRelaunchIntent()); } catch (Exception ignored) {}
            // AlarmManager as guaranteed fallback at 200ms
            scheduleImmediateRefire();
        }
    }

    private void scheduleImmediateRefire() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null) return;
        Intent broadcast = new Intent(this, AlarmReceiver.class);
        broadcast.putExtra(AlarmReceiver.EXTRA_EVENT_TITLE,    tvTitle != null ? tvTitle.getText().toString() : "");
        broadcast.putExtra(AlarmReceiver.EXTRA_EVENT_TIME,     tvTime  != null ? tvTime.getText().toString()  : "");
        broadcast.putExtra(AlarmReceiver.EXTRA_EVENT_ID,       eventId);
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (String[] tp : equationTypesList) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", tp[0]); o.put("difficulty", tp[1]); arr.put(o);
            }
            broadcast.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, arr.toString());
        } catch (Exception e) { broadcast.putExtra(AlarmReceiver.EXTRA_EQUATION_TYPES, "[]"); }
        broadcast.putExtra(AlarmReceiver.EXTRA_EQ_COUNT,       equationsTotal);
        broadcast.putExtra(AlarmReceiver.EXTRA_SNOOZE_MIN,     snoozeMins);
        broadcast.putExtra(AlarmReceiver.EXTRA_SNOOZE_LIMIT,   snoozeLimit);
        broadcast.putExtra(AlarmReceiver.EXTRA_SNOOZE_COUNT,   snoozeCount);
        broadcast.putExtra(AlarmReceiver.EXTRA_RINGTONE,       ringtoneUri != null ? ringtoneUri : "");
        broadcast.putExtra(AlarmReceiver.EXTRA_GENTLE_WAKE,    gentleWake);
        broadcast.putExtra(AlarmReceiver.EXTRA_WAKE_UP_CHECK,  wakeUpCheck);
        broadcast.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP,     safetyStop);
        broadcast.putExtra(AlarmReceiver.EXTRA_SAFETY_STOP_MINS, safetyStopMins);
        broadcast.putExtra(AlarmReceiver.EXTRA_EQ_TIMER,        eqTimerSecs);
        int rc = (int)(eventId % Integer.MAX_VALUE) + 50000;
        PendingIntent pi = PendingIntent.getBroadcast(this, rc, broadcast,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 200L, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 200L, pi);
        }
    }
}
