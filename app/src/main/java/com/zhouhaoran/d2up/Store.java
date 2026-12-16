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
            SharedPreferences.Editor e = prefs.edit().putStringSet(key, values);
            if (WRONG.equals(key) || MASTERED.equals(key)) {
                // 记录改动时间，多设备同步时新的赢
                e.putLong("flagts_" + (WRONG.equals(key) ? "w:" : "m:") + value, System.currentTimeMillis());
            }
            e.apply();
        }
    }

    // ---- 同步 ----
    /** 导出同步文档里由 Store 负责的部分。 */
    org.json.JSONObject exportSync() throws org.json.JSONException {
        org.json.JSONObject o = new org.json.JSONObject();
        o.put("done", new org.json.JSONArray(set(DONE)));
        o.put("checkins", new org.json.JSONArray(set(CHECKINS)));
        o.put("answered", answered());
        o.put("correct", correct());
        org.json.JSONObject best = new org.json.JSONObject();
        org.json.JSONObject seen = new org.json.JSONObject();
        org.json.JSONObject daily = new org.json.JSONObject();
        org.json.JSONObject flags = new org.json.JSONObject();
        for (java.util.Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (k.startsWith("best_") && v instanceof Integer) {
                best.put(k.substring(5), v);
            } else if (k.startsWith("seen_") && v instanceof Long) {
                seen.put(k.substring(5), v);
            } else if (v instanceof Integer && (k.startsWith("lessons_") || k.startsWith("answers_")
                    || k.startsWith("reviews_"))) {
                int cut = k.indexOf('_');
                String day = k.substring(cut + 1);
                org.json.JSONObject d = daily.optJSONObject(day);
                if (d == null) {
                    d = new org.json.JSONObject();
                    daily.put(day, d);
                }
                d.put(k.substring(0, cut), v);
            } else if (k.startsWith("flagts_") && v instanceof Long) {
                String fk = k.substring(7);
                String ref = fk.substring(2);
                boolean on = set(fk.startsWith("w:") ? WRONG : MASTERED).contains(ref);
                flags.put(fk, new org.json.JSONArray().put(on ? 1 : 0).put(v));
            }
        }
        // 老数据没有时间戳，按 0 处理
        for (String ref : set(WRONG)) {
            if (!flags.has("w:" + ref)) {
                flags.put("w:" + ref, new org.json.JSONArray().put(1).put(0));
            }
        }
        for (String ref : set(MASTERED)) {
            if (!flags.has("m:" + ref)) {
                flags.put("m:" + ref, new org.json.JSONArray().put(1).put(0));
            }
        }
        o.put("best", best).put("seen", seen).put("daily", daily).put("flags", flags);
        return o;
    }

    /** 用合并后的同步文档覆盖本地进度。 */
    void importSync(org.json.JSONObject o) {
        SharedPreferences.Editor e = prefs.edit();
        e.putStringSet(DONE, strings(o.optJSONArray("done")));
        e.putStringSet(CHECKINS, strings(o.optJSONArray("checkins")));
        e.putInt("answered", (int) o.optLong("answered"));
        e.putInt("correct", (int) o.optLong("correct"));
        org.json.JSONObject best = o.optJSONObject("best");
        for (java.util.Iterator<String> it = best == null ? null : best.keys(); it != null && it.hasNext(); ) {
            String k = it.next();
            e.putInt("best_" + k, (int) best.optLong(k));
        }
        org.json.JSONObject seen = o.optJSONObject("seen");
        for (java.util.Iterator<String> it = seen == null ? null : seen.keys(); it != null && it.hasNext(); ) {
            String k = it.next();
            e.putLong("seen_" + k, seen.optLong(k));
        }
        org.json.JSONObject daily = o.optJSONObject("daily");
        for (java.util.Iterator<String> it = daily == null ? null : daily.keys(); it != null && it.hasNext(); ) {
            String day = it.next();
            org.json.JSONObject d = daily.optJSONObject(day);
            for (String k : new String[]{"lessons", "answers", "reviews"}) {
                if (d != null && d.optLong(k) > 0) {
                    e.putInt(k + "_" + day, (int) d.optLong(k));
                }
            }
        }
        Set<String> wrong = new HashSet<>();
        Set<String> mastered = new HashSet<>();
        org.json.JSONObject flags = o.optJSONObject("flags");
        for (java.util.Iterator<String> it = flags == null ? null : flags.keys(); it != null && it.hasNext(); ) {
            String k = it.next();
            org.json.JSONArray v = flags.optJSONArray(k);
            if (v == null) {
                continue;
            }
            if (v.optInt(0) == 1) {
                (k.startsWith("w:") ? wrong : mastered).add(k.substring(2));
            }
            if (v.optLong(1) > 0) {
                e.putLong("flagts_" + k, v.optLong(1));
            }
        }
        e.putStringSet(WRONG, wrong);
        e.putStringSet(MASTERED, mastered);
        e.apply();
    }

    private static Set<String> strings(org.json.JSONArray a) {
        Set<String> out = new HashSet<>();
        for (int i = 0; a != null && i < a.length(); i++) {
            out.add(a.optString(i));
        }
        return out;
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
