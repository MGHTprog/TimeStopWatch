package com.mght.timestopwatch;

import android.app.UiAutomation;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.Assert.*;

/** Uses the system accessibility bridge rather than Espresso's legacy input injection. */
@RunWith(AndroidJUnit4.class)
public class DailyTimerDeviceTest {
    private final UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();

    @Test public void stopwatchRunsPausesSurvivesRecreationAndResets() {
        try (ActivityScenario<DailyTimerActivity> scenario = ActivityScenario.launch(DailyTimerActivity.class)) {
            assertEquals("00:00.00", text(scenario, R.id.daily_clock));
            click("daily_primary");
            SystemClock.sleep(250);
            click("daily_primary");
            String paused = text(scenario, R.id.daily_clock);
            assertNotEquals("00:00.00", paused);
            scenario.recreate();
            assertEquals("继续", text(scenario, R.id.daily_primary));
            assertEquals(paused, text(scenario, R.id.daily_clock));
            click("daily_primary");
            SystemClock.sleep(250);
            click("daily_primary");
            assertNotEquals(paused, text(scenario, R.id.daily_clock));
            click("daily_reset");
            assertEquals("00:00.00", text(scenario, R.id.daily_clock));
        }
    }

    @Test public void countdownFinishesAndRingsWhileStopwatchRunsIndependently() {
        try (ActivityScenario<DailyTimerActivity> scenario = ActivityScenario.launch(DailyTimerActivity.class)) {
            click("daily_primary");
            click("daily_countdown_tab");
            assertEquals("05:00", text(scenario, R.id.daily_clock));
            click("daily_duration");
            setInput("daily_custom_minutes", "0");
            setInput("daily_custom_seconds", "3");
            clickText("确定");
            assertEquals("00:03", text(scenario, R.id.daily_clock));
            click("daily_primary");
            long deadline = SystemClock.elapsedRealtime() + 6000;
            while (!"倒计时结束".equals(text(scenario, R.id.daily_status))) {
                assertTrue("Countdown did not finish before timeout", SystemClock.elapsedRealtime() < deadline);
                SystemClock.sleep(50);
            }
            scenario.onActivity(activity -> {
                try {
                    Field field = DailyTimerActivity.class.getDeclaredField("bell");
                    field.setAccessible(true);
                    MediaPlayer player = (MediaPlayer) field.get(activity);
                    assertNotNull("Alarm player was created", player);
                    assertTrue("Alarm player is playing", player.isPlaying());
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            assertEquals("00:00", text(scenario, R.id.daily_clock));
            assertEquals("再计一次", text(scenario, R.id.daily_primary));
            click("daily_stopwatch_tab");
            assertEquals("暂停", text(scenario, R.id.daily_primary));
            assertTrue(text(scenario, R.id.daily_clock).compareTo("00:03.00") >= 0);
        }
    }

    @Test public void meetingHasItsOwnScreenAndReturnsToSameDailyTimer() {
        try (ActivityScenario<DailyTimerActivity> scenario = ActivityScenario.launch(DailyTimerActivity.class)) {
            click("daily_countdown_tab");
            clickText("1 分钟");
            click("daily_meeting");
            awaitNode(node -> "头马时间官".contentEquals(safeText(node)));
            clickText("‹  返回日常计时");
            awaitNode(node -> "01:00".contentEquals(safeText(node)));
            assertEquals("01:00", text(scenario, R.id.daily_clock));
        }
    }

    private void click(String id) { clickNode(byId(id), id); }
    private void clickText(String text) { clickNode(node -> text.contentEquals(safeText(node)), text); }

    private void clickNode(Predicate<AccessibilityNodeInfo> match, String description) {
        AccessibilityNodeInfo node = awaitNode(match);
        assertTrue("Could not click " + description, node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    private void setInput(String id, String value) {
        AccessibilityNodeInfo node = awaitNode(byId(id));
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
        assertTrue("Could not edit " + id, node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args));
    }

    private AccessibilityNodeInfo awaitNode(Predicate<AccessibilityNodeInfo> match) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        do {
            AccessibilityNodeInfo node = find(ui.getRootInActiveWindow(), match);
            if (node != null) return node;
            SystemClock.sleep(80);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Expected control was not visible");
    }

    private static Predicate<AccessibilityNodeInfo> byId(String id) {
        return node -> ("com.mght.timestopwatch:id/" + id).equals(node.getViewIdResourceName());
    }

    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, Predicate<AccessibilityNodeInfo> match) {
        if (node == null) return null;
        if (node.isVisibleToUser() && match.test(node)) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo result = find(node.getChild(i), match);
            if (result != null) return result;
        }
        return null;
    }

    private static CharSequence safeText(AccessibilityNodeInfo node) {
        CharSequence text = node.getText();
        return text == null ? "" : text;
    }

    private static String text(ActivityScenario<DailyTimerActivity> scenario, int id) {
        AtomicReference<String> value = new AtomicReference<>();
        scenario.onActivity(activity -> value.set(((TextView) activity.findViewById(id)).getText().toString()));
        return value.get();
    }
}
