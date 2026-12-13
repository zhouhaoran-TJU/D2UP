package com.zhouhaoran.d2up;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** 学习进度、答题记录和打卡数据，存在 SharedPreferences。 */
final class Store {
    /** 解锁今日打卡需要的最少答题数（或学完 1 课）。 */
    static final int CHECKIN_MIN_ANSWERS = 5;

    private static final String DONE = "done_lessons";
    private static final String CHECKINS = "checkins";
    private static final String WRONG = "wrong";
    private static final String MASTERED = "mastered";

    private final SharedPreferences prefs;

    Store(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("d2up", Context.MODE_PRIVATE);
    }

    private Set<String> set(String key) {
        return new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
    }

    private void toggle(String key, String value, boolean on) {
        Set<String> values = set(key);
        boolean changed = on ? values.add(value) : values.remove(value);
        if (changed) {
            prefs.edit().putStringSet(key, values).apply();
        }
    }

    // ---- 方向与最近学习 ----
    String selectedTrack() {
        return prefs.getString("track", "");
    }

    void setSelectedTrack(String id) {
        prefs.edit().putString("track", id).apply();
    }

    boolean onboarded() {
        return prefs.getBoolean("onboarded", false);
    }

    void setOnboarded() {
        prefs.edit().putBoolean("onboarded", true).apply();
    }

    String lastLesson(String trackId) {
        return prefs.getString("last_" + trackId, "");
    }

    void setLastLesson(String trackId, String lessonId) {
        prefs.edit().putString("last_" + trackId, lessonId).apply();
    }

    // ---- 课程完成 ----
    boolean isDone(String lessonId) {
        return set(DONE).contains(lessonId);
    }

    Set<String> doneLessons() {
        return set(DONE);
    }

    void markDone(String lessonId) {
        if (!isDone(lessonId)) {
            toggle(DONE, lessonId, true);
            String day = Streaks.today();
            prefs.edit().putInt("lessons_" + day, todayLessons() + 1).apply();
        }
    }

    // ---- 答题 ----
    void recordAnswer(String ref, boolean correct) {
        String day = Streaks.today();
        prefs.edit()
                .putInt("answered", answered() + 1)
                .putInt("correct", correct() + (correct ? 1 : 0))
                .putInt("answers_" + day, todayAnswers() + 1)
                .apply();
        toggle(WRONG, ref, !correct);
        markSeen(ref);
    }

    int answered() {
        return prefs.getInt("answered", 0);
    }

    int correct() {
        return prefs.getInt("correct", 0);
    }

    Set<String> wrong() {
        return set(WRONG);
    }

    void removeWrong(String ref) {
        toggle(WRONG, ref, false);
    }

    int bestScore(String lessonId) {
        return prefs.getInt("best_" + lessonId, -1);
    }

    void recordQuizScore(String lessonId, int percent) {
        if (percent > bestScore(lessonId)) {
            prefs.edit().putInt("best_" + lessonId, percent).apply();
        }
    }

    // ---- 面试题 ----
    Set<String> mastered() {
        return set(MASTERED);
    }

    void setMastered(String ref, boolean on) {
        toggle(MASTERED, ref, on);
    }

    // ---- 打卡 ----
    int todayLessons() {
        return prefs.getInt("lessons_" + Streaks.today(), 0);
    }

    int todayAnswers() {
        return prefs.getInt("answers_" + Streaks.today(), 0);
    }

    int lessonsOn(String day) {
        return prefs.getInt("lessons_" + day, 0);
    }

    int answersOn(String day) {
        return prefs.getInt("answers_" + day, 0);
    }

    boolean canCheckIn() {
        return todayLessons() >= 1 || todayReviews() >= 1 || todayAnswers() >= CHECKIN_MIN_ANSWERS;
    }

    // ---- 每日推荐 ----
    /** 今天给这个方向推荐的课；同一天同一方向固定不变。 */
    String recommendation(String trackId) {
        return prefs.getString("rec_" + Streaks.today() + "_" + trackId, "");
    }

    void setRecommendation(String trackId, String lessonId) {
        prefs.edit().putString("rec_" + Streaks.today() + "_" + trackId, lessonId).apply();
    }

    // ---- 复习 ----
    /** 题目最近一次作答的日期（天数），没答过返回 Long.MIN_VALUE。 */
    long lastSeenDay(String ref) {
        return prefs.getLong("seen_" + ref, Long.MIN_VALUE);
    }

    void markSeen(String ref) {
        prefs.edit().putLong("seen_" + ref, Streaks.dayNumber(Streaks.today())).apply();
    }

    int todayReviews() {
        return prefs.getInt("reviews_" + Streaks.today(), 0);
    }

    void recordReview() {
        prefs.edit().putInt("reviews_" + Streaks.today(), todayReviews() + 1).apply();
    }

    /** 每天启动时最多自动检查一次更新。 */
    boolean shouldAutoCheckUpdate() {
        String today = Streaks.today();
        if (today.equals(prefs.getString("update_checked", ""))) {
            return false;
        }
        prefs.edit().putString("update_checked", today).apply();
        return true;
    }

    void resetOnboarding() {
        prefs.edit().putBoolean("onboarded", false).apply();
    }

    Set<String> checkins() {
        return set(CHECKINS);
    }

    boolean checkedInToday() {
        return checkins().contains(Streaks.today());
    }

    void checkIn() {
        toggle(CHECKINS, Streaks.today(), true);
    }

    int streak() {
        return Streaks.current(checkins(), Streaks.today());
    }
}
