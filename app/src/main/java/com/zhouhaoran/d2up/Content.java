package com.zhouhaoran.d2up;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 学习内容模型与解析。纯 Java + org.json，单元测试可直接使用。 */
public final class Content {
    public static final String[] TRACK_ORDER = {"basics", "core", "llm", "e2e", "embodied"};

    public static final class Track {
        public String id;
        public String title;
        public String subtitle;
        public String color;
        public String intro;
        public final List<Jd> jd = new ArrayList<>();
        public final List<Chapter> chapters = new ArrayList<>();
        public final List<Lesson> lessons = new ArrayList<>();
    }

    public static final class Jd {
        public String role;
        public final List<String> points = new ArrayList<>();
    }

    public static final class Chapter {
        public String id;
        public String title;
        public final List<Lesson> lessons = new ArrayList<>();
    }

    public static final class Lesson {
        public String id;
        public String title;
        public String summary;
        public int minutes;
        public String level;
        public final List<String> tags = new ArrayList<>();
        public final List<String> keypoints = new ArrayList<>();
        public JSONArray blocks;
        public final List<Quiz> quiz = new ArrayList<>();
        public final List<Interview> interview = new ArrayList<>();
        public Track track;
        public Chapter chapter;
        /** 在方向内的序号，从 0 开始。 */
        public int index;
    }

    public static final class Quiz {
        public String q;
        public final List<String> options = new ArrayList<>();
        public int answer;
        public String explain;
    }

    public static final class Interview {
        public String q;
        public String a;
        public String level;
    }

    /** 题目或面试题的引用：lessonId#下标。 */
    public static String ref(Lesson lesson, int index) {
        return lesson.id + "#" + index;
    }

    public final List<Track> tracks = new ArrayList<>();
    public final Map<String, Track> trackById = new LinkedHashMap<>();
    public final Map<String, Lesson> lessonById = new LinkedHashMap<>();

    public void add(Track track) {
        tracks.add(track);
        trackById.put(track.id, track);
        for (Lesson lesson : track.lessons) {
            lessonById.put(lesson.id, lesson);
        }
    }

    public Track track(String id) {
        Track track = trackById.get(id);
        return track != null ? track : (tracks.isEmpty() ? null : tracks.get(0));
    }

    public Lesson lessonByRef(String ref) {
        int hash = ref.lastIndexOf('#');
        return hash < 0 ? null : lessonById.get(ref.substring(0, hash));
    }

    public static int refIndex(String ref) {
        int hash = ref.lastIndexOf('#');
        try {
            return Integer.parseInt(ref.substring(hash + 1));
        } catch (RuntimeException exception) {
            return -1;
        }
    }

    public List<Lesson> allLessons() {
        List<Lesson> result = new ArrayList<>();
        for (Track track : tracks) {
            result.addAll(track.lessons);
        }
        return Collections.unmodifiableList(result);
    }

    public static Track parseTrack(JSONObject json) throws JSONException {
        Track track = new Track();
        track.id = json.getString("id");
        track.title = json.getString("title");
        track.subtitle = json.optString("subtitle", "");
        track.color = json.optString("color", "#4F7CFF");
        track.intro = json.optString("intro", "");
        JSONArray jd = json.optJSONArray("jd");
        if (jd != null) {
            for (int i = 0; i < jd.length(); i++) {
                JSONObject item = jd.getJSONObject(i);
                Jd role = new Jd();
                role.role = item.optString("role", "");
                addStrings(item.optJSONArray("points"), role.points);
                track.jd.add(role);
            }
        }
        JSONArray chapters = json.getJSONArray("chapters");
        for (int c = 0; c < chapters.length(); c++) {
            JSONObject chapterJson = chapters.getJSONObject(c);
            Chapter chapter = new Chapter();
            chapter.id = chapterJson.optString("id", track.id + "_c" + c);
            chapter.title = chapterJson.getString("title");
            JSONArray lessons = chapterJson.getJSONArray("lessons");
            for (int l = 0; l < lessons.length(); l++) {
                Lesson lesson = parseLesson(lessons.getJSONObject(l));
                lesson.track = track;
                lesson.chapter = chapter;
                lesson.index = track.lessons.size();
                chapter.lessons.add(lesson);
                track.lessons.add(lesson);
            }
            track.chapters.add(chapter);
        }
        return track;
    }

    static Lesson parseLesson(JSONObject json) throws JSONException {
        Lesson lesson = new Lesson();
        lesson.id = json.getString("id");
        lesson.title = json.getString("title");
        lesson.summary = json.optString("summary", "");
        lesson.minutes = json.optInt("minutes", 5);
        lesson.level = json.optString("level", "入门");
        addStrings(json.optJSONArray("tags"), lesson.tags);
        addStrings(json.optJSONArray("keypoints"), lesson.keypoints);
        lesson.blocks = json.optJSONArray("blocks");
        if (lesson.blocks == null) {
            lesson.blocks = new JSONArray();
        }
        JSONArray quiz = json.optJSONArray("quiz");
        if (quiz != null) {
            for (int i = 0; i < quiz.length(); i++) {
                JSONObject item = quiz.getJSONObject(i);
                Quiz q = new Quiz();
                q.q = item.getString("q");
                addStrings(item.getJSONArray("options"), q.options);
                q.answer = item.getInt("answer");
                q.explain = item.optString("explain", "");
                if (q.answer >= 0 && q.answer < q.options.size()) {
                    lesson.quiz.add(q);
                }
            }
        }
        JSONArray interview = json.optJSONArray("interview");
        if (interview != null) {
            for (int i = 0; i < interview.length(); i++) {
                JSONObject item = interview.getJSONObject(i);
                Interview iv = new Interview();
                iv.q = item.getString("q");
                iv.a = item.getString("a");
                iv.level = item.optString("level", "基础");
                lesson.interview.add(iv);
            }
        }
        return lesson;
    }

    private static void addStrings(JSONArray array, List<String> out) throws JSONException {
        if (array == null) {
            return;
        }
        for (int i = 0; i < array.length(); i++) {
            out.add(array.getString(i));
        }
    }
}
