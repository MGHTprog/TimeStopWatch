package com.mght.timestopwatch;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.TextViewCompat;

import java.util.Locale;

public final class DailyTimerActivity extends AppCompatActivity {
    private static final int BACKGROUND = 0xFF101827;
    private static final int SURFACE = 0xFF1D293B;
    private static final int SELECTED = 0xFF32495A;
    private static final int MUTED = 0xFFAFBED0;
    private static final int ACCENT = 0xFF87E4CE;
    private static final int FINISHED = 0xFFFFD67E;

    private final TimerSession stopwatch = new TimerSession();
    private final CountdownTimer countdown = new CountdownTimer();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::refresh;
    private boolean showCountdown;
    private boolean resumed;
    private MediaPlayer bell;
    private Button stopwatchTab, countdownTab, primary, reset;
    private TextView clock, status, otherTimer, durationLabel;
    private LinearLayout durationControls;
    private final int[] presets = {60, 300, 600};
    private final Button[] durationButtons = new Button[presets.length + 1];

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            showCountdown = state.getBoolean("showCountdown");
            stopwatch.restore(state.getLong("watchAccumulated"), state.getLong("watchStarted"),
                    state.getBoolean("watchRunning"));
            countdown.restore(state.getInt("countdownDuration", CountdownTimer.DEFAULT_SECONDS),
                    state.getLong("countdownAccumulated"), state.getLong("countdownStarted"),
                    state.getBoolean("countdownRunning"), state.getBoolean("countdownFinished"));
        }
        EdgeToEdge.enable(this);
        buildScreen();
        render(SystemClock.elapsedRealtime());
    }

    private void buildScreen() {
        ScrollView root = new ScrollView(this);
        root.setFillViewport(true);
        root.setBackgroundColor(BACKGROUND);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        setContentView(root);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightNavigationBars(false);

        LinearLayout content = column();
        content.setPadding(dp(20), dp(22), dp(20), dp(20));
        root.addView(content);
        TextView title = label(30, Color.WHITE);
        title.setTypeface(null, Typeface.BOLD);
        title.setText(R.string.daily_timers_title);
        ViewCompat.setAccessibilityHeading(title, true);
        add(content, title, 0);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.setBackground(shape(SURFACE, 18));
        stopwatchTab = button(R.id.daily_stopwatch_tab, R.string.daily_stopwatch);
        countdownTab = button(R.id.daily_countdown_tab, R.string.daily_countdown);
        stopwatchTab.setOnClickListener(v -> selectMode(false));
        countdownTab.setOnClickListener(v -> selectMode(true));
        addWeighted(tabs, stopwatchTab, 0);
        addWeighted(tabs, countdownTab, 4);
        add(content, tabs, 20);

        LinearLayout face = column();
        face.setPadding(dp(12), dp(20), dp(12), dp(20));
        face.setBackground(shape(SURFACE, 24));
        status = label(14, MUTED);
        status.setId(R.id.daily_status);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(face, status, 0);
        clock = label(58, Color.WHITE);
        clock.setId(R.id.daily_clock);
        clock.setGravity(Gravity.CENTER);
        clock.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        clock.setMaxLines(1);
        clock.setMinHeight(dp(80));
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(clock, 18, 58, 1,
                TypedValue.COMPLEX_UNIT_SP);
        add(face, clock, 6);
        add(content, face, 16);

        LinearLayout actions = new LinearLayout(this);
        primary = button(R.id.daily_primary, R.string.daily_start);
        applyButtonStyle(primary, ACCENT, BACKGROUND);
        primary.setOnClickListener(v -> toggleTimer());
        addWeighted(actions, primary, 0);
        reset = button(R.id.daily_reset, R.string.daily_reset);
        reset.setOnClickListener(v -> {
            if (showCountdown) { countdown.reset(); releaseBell(); }
            else stopwatch.reset();
            refresh();
        });
        addWeighted(actions, reset, 8);
        add(content, actions, 12);

        otherTimer = label(14, MUTED);
        otherTimer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(content, otherTimer, 12);

        durationControls = column();
        durationLabel = label(14, MUTED);
        add(durationControls, durationLabel, 0);
        LinearLayout quick = new LinearLayout(this);
        for (int i = 0; i < presets.length; i++) {
            int seconds = presets[i];
            Button option = button(View.NO_ID, 0);
            option.setText(getString(R.string.daily_duration_minutes, seconds / 60));
            option.setOnClickListener(v -> setDuration(seconds));
            durationButtons[i] = option;
            addWeighted(quick, option, i == 0 ? 0 : 6);
        }
        Button custom = button(R.id.daily_duration, R.string.daily_custom);
        custom.setOnClickListener(v -> editDuration());
        durationButtons[presets.length] = custom;
        addWeighted(quick, custom, 6);
        add(durationControls, quick, 8);
        TextView hint = label(13, MUTED);
        hint.setText(R.string.daily_countdown_hint);
        add(durationControls, hint, 8);
        add(content, durationControls, 16);

        Button meeting = button(R.id.daily_meeting, R.string.daily_meeting);
        meeting.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        meeting.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        add(content, meeting, 28);
        TextView meetingDescription = label(13, MUTED);
        meetingDescription.setText(R.string.daily_meeting_description);
        add(content, meetingDescription, 6);
    }

    private void selectMode(boolean countdownMode) {
        showCountdown = countdownMode;
        refresh();
    }

    private void toggleTimer() {
        long now = SystemClock.elapsedRealtime();
        if (showCountdown) {
            // Resolve a deadline first if a tap lands between the last tick and expiry.
            if (countdown.finishIfDue(now)) playBell();
            else if (countdown.isRunning()) countdown.pause(now);
            else { releaseBell(); countdown.start(now); }
        } else if (stopwatch.isRunning()) stopwatch.pause(now);
        else stopwatch.start(now);
        refresh();
    }

    private void setDuration(int seconds) {
        releaseBell();
        countdown.setDuration(seconds);
        refresh();
    }

    private void editDuration() {
        int current = countdown.durationSeconds();
        LinearLayout inputs = new LinearLayout(this);
        inputs.setPadding(dp(20), dp(8), dp(20), 0);
        EditText hours = durationInput(inputs, R.string.daily_hours, current / 3600, View.NO_ID, 0);
        EditText minutes = durationInput(inputs, R.string.daily_minutes, current / 60 % 60,
                R.id.daily_custom_minutes, 8);
        EditText seconds = durationInput(inputs, R.string.daily_seconds, current % 60,
                R.id.daily_custom_seconds, 8);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.daily_custom_title)
                .setView(inputs).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.daily_apply, null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int h = inputValue(hours), m = inputValue(minutes), s = inputValue(seconds);
            int total = h * 3600 + m * 60 + s;
            if (m > 59 || s > 59 || total == 0) {
                (m > 59 ? minutes : seconds).setError(getString(R.string.daily_invalid_duration));
                return;
            }
            setDuration(total);
            dialog.dismiss();
        });
    }

    private EditText durationInput(LinearLayout inputs, int units, int value, int id, int margin) {
        LinearLayout field = column();
        TextView unit = new TextView(this);
        unit.setText(units);
        EditText input = new EditText(this);
        input.setId(id == View.NO_ID ? View.generateViewId() : id);
        unit.setLabelFor(input.getId());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setText(String.valueOf(value));
        add(field, unit, 0);
        add(field, input, 2);
        addWeighted(inputs, field, margin);
        return input;
    }

    private static int inputValue(EditText input) {
        String text = input.getText().toString();
        return text.isEmpty() ? 0 : Integer.parseInt(text);
    }

    private void refresh() {
        handler.removeCallbacks(tick);
        long now = SystemClock.elapsedRealtime();
        if (resumed && countdown.finishIfDue(now)) playBell();
        render(now);
        if (resumed && (stopwatch.isRunning() || countdown.isRunning())) {
            handler.postDelayed(tick, !showCountdown && stopwatch.isRunning() ? 40 : 100);
        }
    }

    private void render(long now) {
        boolean running = showCountdown ? countdown.isRunning() : stopwatch.isRunning();
        boolean finished = showCountdown && countdown.isFinished();
        boolean paused = showCountdown ? countdown.isPaused() : !running && stopwatch.getAccumulated() > 0;
        long elapsed = stopwatch.elapsed(now);
        setText(clock, showCountdown ? format(countdown.remainingSeconds(now)) :
                format(elapsed / 1000) + String.format(Locale.ROOT, ".%02d", elapsed / 10 % 100));
        int clockColor = finished ? FINISHED : Color.WHITE;
        if (clock.getCurrentTextColor() != clockColor) clock.setTextColor(clockColor);
        setText(status, getString(finished ? R.string.daily_finished : running ? R.string.daily_running
                : paused ? R.string.daily_paused : R.string.daily_ready));
        setText(primary, getString(running ? R.string.daily_pause : paused ? R.string.daily_resume
                : finished ? R.string.daily_restart : R.string.daily_start));
        setEnabled(reset, running || paused || finished);

        setSelected(stopwatchTab, !showCountdown);
        setSelected(countdownTab, showCountdown);
        String secondary = "";
        if (showCountdown && stopwatch.isRunning()) secondary = getString(R.string.daily_stopwatch_running);
        else if (!showCountdown && countdown.isFinished()) secondary = getString(R.string.daily_finished);
        else if (!showCountdown && countdown.isRunning()) secondary = getString(R.string.daily_countdown_running,
                format(countdown.remainingSeconds(now)));
        // Don't announce each second over TalkBack while the stopwatch is visible.
        otherTimer.setAccessibilityLiveRegion(!showCountdown && countdown.isFinished()
                ? View.ACCESSIBILITY_LIVE_REGION_POLITE : View.ACCESSIBILITY_LIVE_REGION_NONE);
        otherTimer.setVisibility(secondary.isEmpty() ? View.GONE : View.VISIBLE);
        setText(otherTimer, secondary);

        durationControls.setVisibility(showCountdown ? View.VISIBLE : View.GONE);
        if (showCountdown) {
            boolean editable = !running && !paused;
            setText(durationLabel, getString(editable ? R.string.daily_duration : R.string.daily_duration_locked));
            int current = countdown.durationSeconds();
            boolean custom = true;
            for (int i = 0; i < presets.length; i++) {
                boolean selected = current == presets[i];
                setSelected(durationButtons[i], selected);
                setEnabled(durationButtons[i], editable);
                custom &= !selected;
            }
            setSelected(durationButtons[presets.length], custom);
            setEnabled(durationButtons[presets.length], editable);
        }
        boolean keepScreenOn = stopwatch.isRunning() || countdown.isRunning();
        int flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (keepScreenOn != ((getWindow().getAttributes().flags & flag) != 0)) {
            if (keepScreenOn) getWindow().addFlags(flag);
            else getWindow().clearFlags(flag);
        }
    }

    private void playBell() {
        releaseBell();
        bell = MediaPlayer.create(this, R.raw.bell);
        if (bell == null) return;
        bell.setOnCompletionListener(player -> { if (bell == player) releaseBell(); });
        bell.setOnErrorListener((player, what, extra) -> {
            if (bell == player) releaseBell();
            return true;
        });
        bell.start();
    }

    private void releaseBell() {
        if (bell != null) { bell.release(); bell = null; }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
    }

    @Override protected void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override protected void onDestroy() {
        releaseBell();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("showCountdown", showCountdown);
        state.putLong("watchAccumulated", stopwatch.getAccumulated());
        state.putLong("watchStarted", stopwatch.getStartedAt());
        state.putBoolean("watchRunning", stopwatch.isRunning());
        state.putInt("countdownDuration", countdown.durationSeconds());
        state.putLong("countdownAccumulated", countdown.accumulated());
        state.putLong("countdownStarted", countdown.startedAt());
        state.putBoolean("countdownRunning", countdown.isRunning());
        state.putBoolean("countdownFinished", countdown.isFinished());
        super.onSaveInstanceState(state);
    }

    private static String format(long seconds) {
        return seconds < 3600 ? String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
                : String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private static void setText(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    private static void setEnabled(View view, boolean enabled) {
        if (enabled != view.isEnabled()) { view.setEnabled(enabled); view.setAlpha(enabled ? 1f : 0.5f); }
    }

    private void setSelected(Button button, boolean selected) {
        if (selected != button.isSelected()) {
            button.setSelected(selected);
            applyButtonStyle(button, selected ? SELECTED : SURFACE, selected ? ACCENT : Color.WHITE);
        }
    }

    private Button button(int id, int text) {
        Button view = new Button(this);
        view.setId(id);
        if (text != 0) view.setText(text);
        view.setTextSize(15);
        view.setAllCaps(false);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setMinHeight(dp(52));
        view.setMinimumHeight(dp(52));
        view.setPadding(dp(4), dp(8), dp(4), dp(8));
        applyButtonStyle(view, SURFACE, Color.WHITE);
        return view;
    }

    private void applyButtonStyle(Button button, int fill, int foreground) {
        button.setBackgroundTintList(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape(fill, 14), null));
        button.setTextColor(foreground);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private TextView label(int size, int color) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private void add(LinearLayout parent, View view, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(view, params);
    }

    private void addWeighted(LinearLayout parent, View view, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        params.setMarginStart(dp(margin));
        parent.addView(view, params);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
