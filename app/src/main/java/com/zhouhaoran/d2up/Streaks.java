package com.zhouhaoran.d2up;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** 打卡日期计算。日期统一用 yyyy-MM-dd 字符串。纯 Java，便于单元测试。 */
public final class Streaks {
    private static final long DAY_MS = 86_400_000L;

    private Streaks() {
    }

    public static String format(Calendar calendar) {
        return String.format(Locale.US, "%04d-%02d-%02d", calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH));
    }

    public static String today() {
        return format(Calendar.getInstance());
    }

    /** 日期转为距 1970-01-01 的天数，格式错误返回 Long.MIN_VALUE。 */
    public static long dayNumber(String date) {
        try {
            String[] parts = date.split("-");
            Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            utc.clear();
            utc.set(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2]));
            return utc.getTimeInMillis() / DAY_MS;
        } catch (RuntimeException exception) {
            return Long.MIN_VALUE;
        }
    }

    public static String fromDayNumber(long day) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(day * DAY_MS);
        return format(utc);
    }

    /** 当前连续打卡天数：今天没打卡时从昨天往前数，昨天也没打卡则为 0。 */
    public static int current(Collection<String> dates, String today) {
        java.util.Set<Long> days = toDays(dates);
        long cursor = dayNumber(today);
        if (!days.contains(cursor)) {
            cursor -= 1;
        }
        int count = 0;
        while (days.contains(cursor)) {
            count++;
            cursor--;
        }
        return count;
    }

    public static int longest(Collection<String> dates) {
        List<Long> sorted = new ArrayList<>(toDays(dates));
        Collections.sort(sorted);
        int best = 0;
        int run = 0;
        long previous = Long.MIN_VALUE;
        for (long day : sorted) {
            run = (previous != Long.MIN_VALUE && day == previous + 1) ? run + 1 : 1;
            best = Math.max(best, run);
            previous = day;
        }
        return best;
    }

    private static java.util.Set<Long> toDays(Collection<String> dates) {
        java.util.Set<Long> days = new java.util.HashSet<>();
        for (String date : dates) {
            long day = dayNumber(date);
            if (day != Long.MIN_VALUE) {
                days.add(day);
            }
        }
        return days;
    }
}
