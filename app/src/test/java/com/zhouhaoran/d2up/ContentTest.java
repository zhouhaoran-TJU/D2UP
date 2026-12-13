package com.zhouhaoran.d2up;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/** 用 App 的解析代码加载 assets 里的全部内容，并检查图表参数能被绘制。 */
public class ContentTest {
    private static final String[] BLOCK_TYPES = {"heading", "text", "bullets", "steps", "formula", "code", "tip",
            "table", "diagram", "plot", "bars"};

    private static File contentDir() {
        File dir = new File("src/main/assets/content");
        return dir.isDirectory() ? dir : new File("app/src/main/assets/content");
    }

    @Test
    public void allTracksParse() throws Exception {
        Content content = new Content();
        for (String id : Content.TRACK_ORDER) {
            File file = new File(contentDir(), id + ".json");
            assertTrue("missing " + file, file.isFile());
            try (InputStream input = new FileInputStream(file)) {
                content.add(Content.parseTrack(new JSONObject(Repo.readAll(input))));
            }
        }
        assertEquals(Content.TRACK_ORDER.length, content.tracks.size());
        Set<String> types = new HashSet<>();
        for (String t : BLOCK_TYPES) {
            types.add(t);
        }
        int lessons = 0;
        for (Content.Track track : content.tracks) {
            assertFalse(track.id + " has no lessons", track.lessons.isEmpty());
            for (Content.Lesson lesson : track.lessons) {
                lessons++;
                assertNotNull(content.lessonByRef(Content.ref(lesson, 0)));
                assertFalse(lesson.id + " has no quiz", lesson.quiz.isEmpty());
                assertFalse(lesson.id + " has no keypoints", lesson.keypoints.isEmpty());
                JSONArray blocks = lesson.blocks;
                for (int i = 0; i < blocks.length(); i++) {
                    JSONObject block = blocks.getJSONObject(i);
                    String type = block.getString("type");
                    assertTrue(lesson.id + " unknown block " + type, types.contains(type));
                    if ("plot".equals(type)) {
                        JSONArray curves = block.getJSONArray("curves");
                        for (int c = 0; c < curves.length(); c++) {
                            String fn = curves.getJSONObject(c).getString("fn");
                            double mid = (block.getDouble("xmin") + block.getDouble("xmax")) / 2;
                            double y = PlotFunctions.eval(fn, mid);
                            assertTrue(lesson.id + " fn " + fn + " not finite at mid", !Double.isInfinite(y));
                        }
                    }
                }
            }
        }
        assertEquals(lessons, content.lessonById.size());
    }

    @Test
    public void plotFunctionsKnownValues() {
        assertEquals(0.0, PlotFunctions.eval("relu", -1), 1e-9);
        assertEquals(0.5, PlotFunctions.eval("sigmoid", 0), 1e-9);
        assertEquals(1.0, PlotFunctions.eval("cosine_lr", 0), 1e-9);
        assertEquals(0.0, PlotFunctions.eval("cosine_lr", 1), 1e-9);
        assertEquals(1.0, PlotFunctions.eval("alpha_bar_cosine", 0), 1e-9);
        assertTrue(PlotFunctions.eval("alpha_bar_linear", 1) < 1e-3);
        assertTrue(Double.isNaN(PlotFunctions.eval("log", -1)));
        assertTrue(Double.isNaN(PlotFunctions.eval("unknown", 0)));
    }
}
