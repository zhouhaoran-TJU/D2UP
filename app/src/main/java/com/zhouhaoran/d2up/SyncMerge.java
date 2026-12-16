package com.zhouhaoran.d2up;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** 同步文档合并，规则见 docs/SYNC.md。纯 Java，便于单元测试。 */
public final class SyncMerge {
    private SyncMerge() {
    }

    public static JSONObject merge(JSONObject a, JSONObject b) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("v", 1);
        out.put("done", union(a.optJSONArray("done"), b.optJSONArray("done")));
        out.put("checkins", union(a.optJSONArray("checkins"), b.optJSONArray("checkins")));
        JSONArray askDel = union(a.optJSONArray("askDel"), b.optJSONArray("askDel"));
        out.put("askDel", askDel);
        out.put("best", maxMap(a.optJSONObject("best"), b.optJSONObject("best")));
        out.put("seen", maxMap(a.optJSONObject("seen"), b.optJSONObject("seen")));
        out.put("answered", Math.max(a.optLong("answered"), b.optLong("answered")));
        out.put("correct", Math.max(a.optLong("correct"), b.optLong("correct")));

        JSONObject daily = new JSONObject();
        for (JSONObject src : new JSONObject[]{a.optJSONObject("daily"), b.optJSONObject("daily")}) {
            if (src == null) {
                continue;
            }
            for (Iterator<String> it = src.keys(); it.hasNext(); ) {
                String day = it.next();
                JSONObject d = src.optJSONObject(day);
                if (d == null) {
                    continue;
                }
                JSONObject cur = daily.optJSONObject(day);
                if (cur == null) {
                    cur = new JSONObject();
                    daily.put(day, cur);
                }
                for (String k : new String[]{"lessons", "answers", "reviews"}) {
                    cur.put(k, Math.max(cur.optLong(k), d.optLong(k)));
                }
            }
        }
        out.put("daily", daily);

        JSONObject flags = new JSONObject();
        for (JSONObject src : new JSONObject[]{a.optJSONObject("flags"), b.optJSONObject("flags")}) {
            if (src == null) {
                continue;
            }
            for (Iterator<String> it = src.keys(); it.hasNext(); ) {
                String k = it.next();
                JSONArray v = src.optJSONArray(k);
                if (v == null || v.length() < 2) {
                    continue;
                }
                JSONArray cur = flags.optJSONArray(k);
                if (cur == null || v.optLong(1) > cur.optLong(1)) {
                    flags.put(k, v);
                }
            }
        }
        out.put("flags", flags);

        TreeSet<String> deleted = new TreeSet<>();
        for (int i = 0; i < askDel.length(); i++) {
            deleted.add(askDel.getString(i));
        }
        JSONObject asks = new JSONObject();
        Map<String, Map<String, JSONObject>> byLesson = new LinkedHashMap<>();
        for (JSONObject src : new JSONObject[]{a.optJSONObject("asks"), b.optJSONObject("asks")}) {
            if (src == null) {
                continue;
            }
            for (Iterator<String> it = src.keys(); it.hasNext(); ) {
                String lesson = it.next();
                JSONArray items = src.optJSONArray(lesson);
                Map<String, JSONObject> m = byLesson.get(lesson);
                if (m == null) {
                    m = new LinkedHashMap<>();
                    byLesson.put(lesson, m);
                }
                for (int i = 0; items != null && i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String id = itemId(item);
                    if (!deleted.contains(id) && !m.containsKey(id)) {
                        m.put(id, item);
                    }
                }
            }
        }
        for (Map.Entry<String, Map<String, JSONObject>> e : byLesson.entrySet()) {
            List<JSONObject> list = new ArrayList<>(e.getValue().values());
            list.sort((x, y) -> Long.compare(x.optLong("t"), y.optLong("t")));
            if (!list.isEmpty()) {
                asks.put(e.getKey(), new JSONArray(list));
            }
        }
        out.put("asks", asks);
        return out;
    }

    static String itemId(JSONObject item) {
        String id = item.optString("id", "");
        return id.isEmpty() ? String.valueOf(item.optLong("t")) : id;
    }

    private static JSONArray union(JSONArray a, JSONArray b) throws JSONException {
        TreeSet<String> set = new TreeSet<>();
        for (JSONArray src : new JSONArray[]{a, b}) {
            for (int i = 0; src != null && i < src.length(); i++) {
                set.add(src.getString(i));
            }
        }
        return new JSONArray(set);
    }

    private static JSONObject maxMap(JSONObject a, JSONObject b) throws JSONException {
        JSONObject out = new JSONObject();
        for (JSONObject src : new JSONObject[]{a, b}) {
            if (src == null) {
                continue;
            }
            for (Iterator<String> it = src.keys(); it.hasNext(); ) {
                String k = it.next();
                long v = src.optLong(k);
                if (!out.has(k) || v > out.getLong(k)) {
                    out.put(k, v);
                }
            }
        }
        return out;
    }
}
