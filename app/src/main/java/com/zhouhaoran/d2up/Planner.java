package com.zhouhaoran.d2up;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/** 每日推荐和复习抽题。纯 Java，便于单元测试。 */
public final class Planner {
    /** 复习考试里错题最多占的比例。 */
    static final double WRONG_SHARE = 0.4;

    private Planner() {
    }

    /**
     * 推荐今天学的课：优先上次打开但没学完的课，其次按顺序第一节没学完的课；
     * 全部学完时推荐考试分数最低的课重学。
     */
    public static Content.Lesson recommend(Content.Track track, Set<String> done, String lastLessonId,
            ToIntFunction<String> bestScore) {
        if (track == null || track.lessons.isEmpty()) {
            return null;
        }
        for (Content.Lesson lesson : track.lessons) {
            if (lesson.id.equals(lastLessonId) && !done.contains(lesson.id)) {
                return lesson;
            }
        }
        for (Content.Lesson lesson : track.lessons) {
            if (!done.contains(lesson.id)) {
                return lesson;
            }
        }
        Content.Lesson weakest = track.lessons.get(0);
        int lowest = Integer.MAX_VALUE;
        for (Content.Lesson lesson : track.lessons) {
            int score = bestScore.applyAsInt(lesson.id);
            if (score < lowest) {
                lowest = score;
                weakest = lesson;
            }
        }
        return weakest;
    }

    /**
     * 复习考试抽题：只从已学完的课里抽。先放错题（最多 WRONG_SHARE），
     * 其余按「最久没复习」优先，同一天的随机打散。返回顺序已打乱。
     */
    public static List<String> reviewRefs(List<Content.Lesson> learned, Set<String> wrong,
            ToLongFunction<String> lastSeenDay, int count, Random random) {
        List<String> wrongRefs = new ArrayList<>();
        List<String> others = new ArrayList<>();
        for (Content.Lesson lesson : learned) {
            for (int i = 0; i < lesson.quiz.size(); i++) {
                String ref = Content.ref(lesson, i);
                (wrong.contains(ref) ? wrongRefs : others).add(ref);
            }
        }
        Collections.shuffle(wrongRefs, random);
        List<String> picked = new ArrayList<>();
        int wrongLimit = (int) Math.ceil(count * WRONG_SHARE);
        for (int i = 0; i < wrongRefs.size() && picked.size() < wrongLimit; i++) {
            picked.add(wrongRefs.get(i));
        }
        Map<String, Double> tieBreak = new HashMap<>();
        for (String ref : others) {
            tieBreak.put(ref, random.nextDouble());
        }
        others.sort(Comparator.<String>comparingLong(lastSeenDay::applyAsLong)
                .thenComparingDouble(tieBreak::get));
        for (int i = 0; i < others.size() && picked.size() < count; i++) {
            picked.add(others.get(i));
        }
        // 已学题目不够时，用剩下的错题补足
        for (int i = wrongLimit; i < wrongRefs.size() && picked.size() < count; i++) {
            picked.add(wrongRefs.get(i));
        }
        Collections.shuffle(picked, random);
        return picked;
    }
}
