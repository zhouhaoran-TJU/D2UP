package com.zhouhaoran.d2up;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

public class PlannerTest {
    private static Content.Track track(int lessons, int quizPerLesson) {
        Content.Track track = new Content.Track();
        track.id = "t";
        for (int i = 0; i < lessons; i++) {
            Content.Lesson lesson = new Content.Lesson();
            lesson.id = "t_" + i;
            lesson.track = track;
            lesson.index = i;
            for (int q = 0; q < quizPerLesson; q++) {
                lesson.quiz.add(new Content.Quiz());
            }
            track.lessons.add(lesson);
        }
        return track;
    }

    @Test
    public void recommendFirstUnfinished() {
        Content.Track t = track(4, 1);
        Set<String> done = new HashSet<>(Arrays.asList("t_0", "t_1"));
        assertEquals("t_2", Planner.recommend(t, done, "", id -> -1).id);
    }

    @Test
    public void recommendPrefersLastOpenedUnfinished() {
        Content.Track t = track(4, 1);
        assertEquals("t_3", Planner.recommend(t, Collections.singleton("t_0"), "t_3", id -> -1).id);
        // 上次打开的已学完，回到顺序
        assertEquals("t_1", Planner.recommend(t, Collections.singleton("t_0"), "t_0", id -> -1).id);
    }

    @Test
    public void recommendWeakestWhenAllDone() {
        Content.Track t = track(3, 1);
        Set<String> done = new HashSet<>(Arrays.asList("t_0", "t_1", "t_2"));
        Map<String, Integer> scores = new HashMap<>();
        scores.put("t_0", 90);
        scores.put("t_1", 40);
        scores.put("t_2", 70);
        assertEquals("t_1", Planner.recommend(t, done, "", scores::get).id);
        assertNull(Planner.recommend(null, done, "", id -> 0));
    }

    @Test
    public void reviewOnlyFromLearnedAndCapsWrongShare() {
        Content.Track t = track(3, 5);
        List<Content.Lesson> learned = Arrays.asList(t.lessons.get(0), t.lessons.get(1));
        Set<String> wrong = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            wrong.add("t_0#" + i);
        }
        wrong.add("t_2#0"); // 未学课程的错题不参与
        List<String> refs = Planner.reviewRefs(learned, wrong, ref -> Long.MIN_VALUE, 10, new Random(1));
        assertEquals(10, refs.size());
        assertEquals(10, new HashSet<>(refs).size());
        int wrongCount = 0;
        for (String ref : refs) {
            assertTrue(ref, ref.startsWith("t_0#") || ref.startsWith("t_1#"));
            if (wrong.contains(ref)) {
                wrongCount++;
            }
        }
        // 非错题只有 5 道，错题补足到 10
        assertEquals(5, wrongCount);

        List<String> small = Planner.reviewRefs(learned, wrong, ref -> Long.MIN_VALUE, 5, new Random(2));
        int smallWrong = 0;
        for (String ref : small) {
            if (wrong.contains(ref)) {
                smallWrong++;
            }
        }
        assertEquals(2, smallWrong);
    }

    @Test
    public void reviewPrefersLeastRecentlySeen() {
        Content.Track t = track(2, 4);
        Map<String, Long> seen = new HashMap<>();
        for (int i = 0; i < 4; i++) {
            seen.put("t_0#" + i, 100L);
            seen.put("t_1#" + i, 5L);
        }
        List<String> refs = Planner.reviewRefs(t.lessons, Collections.emptySet(), seen::get, 4, new Random(3));
        for (String ref : refs) {
            assertTrue(ref, ref.startsWith("t_1#"));
        }
    }
}
