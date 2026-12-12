package com.zhouhaoran.d2up;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class StreaksTest {
    @Test
    public void currentCountsBackFromToday() {
        assertEquals(3, Streaks.current(Arrays.asList("2026-12-10", "2026-12-11", "2026-12-12"), "2026-12-12"));
    }

    @Test
    public void currentKeepsStreakWhenTodayNotYetChecked() {
        assertEquals(2, Streaks.current(Arrays.asList("2026-12-10", "2026-12-11"), "2026-12-12"));
    }

    @Test
    public void currentIsZeroAfterMissedDay() {
        assertEquals(0, Streaks.current(Arrays.asList("2026-12-09", "2026-12-10"), "2026-12-12"));
        assertEquals(0, Streaks.current(Collections.emptyList(), "2026-12-12"));
    }

    @Test
    public void currentCrossesMonthAndYear() {
        assertEquals(3, Streaks.current(Arrays.asList("2026-12-31", "2027-01-01", "2027-01-02"), "2027-01-02"));
        assertEquals(2, Streaks.current(Arrays.asList("2027-02-28", "2027-03-01"), "2027-03-01"));
    }

    @Test
    public void longestFindsBestRun() {
        assertEquals(4, Streaks.longest(Arrays.asList("2026-11-01", "2026-11-02", "2026-11-05", "2026-11-06",
                "2026-11-07", "2026-11-08", "bad")));
        assertEquals(0, Streaks.longest(Collections.emptyList()));
    }

    @Test
    public void dayNumberRoundTrips() {
        long day = Streaks.dayNumber("2026-12-12");
        assertEquals("2026-12-12", Streaks.fromDayNumber(day));
        assertEquals(day + 1, Streaks.dayNumber("2026-12-13"));
    }
}
