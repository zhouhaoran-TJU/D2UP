package com.zhouhaoran.d2up;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 课程内 AI 问答：OpenAI 兼容接口配置、按课程保存的问答记录、请求。 */
final class Ask {
    static final String DEFAULT_BASE = "https://api.deepseek.com/v1";
    static final String DEFAULT_MODEL = "deepseek-chat";
    private static final int CONTEXT_CHARS = 12000;
    private static final int HISTORY_TURNS = 4;

    static final class Item {
        String q;
        String id = "";
        String a;
        long time;
        /** 提问时引用的课程原文，没有引用为空。 */
        String quote = "";
        /** 引用所在的内容块下标，没有引用为 -1。 */
        int block = -1;
    }

    private final SharedPreferences prefs;

    Ask(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("d2up_ask", Context.MODE_PRIVATE);
    }

    // ---- 配置 ----
    String base() {
        return prefs.getString("base", DEFAULT_BASE);
    }

    String model() {
        return prefs.getString("model", DEFAULT_MODEL);
    }

    String key() {
        return prefs.getString("key", "");
    }

    boolean configured() {
        return !key().trim().isEmpty();
    }

    void save(String base, String model, String key) {
        prefs.edit().putString("base", base.trim().isEmpty() ? DEFAULT_BASE : base.trim())
                .putString("model", model.trim().isEmpty() ? DEFAULT_MODEL : model.trim())
                .putString("key", key.trim()).apply();
    }

    // ---- 记录 ----
    List<Item> history(String lessonId) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString("h_" + lessonId, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                Item item = new Item();
                item.q = o.optString("q");
                item.a = o.optString("a");
                item.time = o.optLong("t");
                item.id = SyncMerge.itemId(o);
                item.quote = o.optString("quote", "");
                item.block = o.optInt("block", -1);
                out.add(item);
            }
        } catch (JSONException ignored) {
        }
        return out;
    }

    void add(String lessonId, String q, String a, String quote, int block) {
        try {
            JSONArray array = new JSONArray(prefs.getString("h_" + lessonId, "[]"));
            long now = System.currentTimeMillis();
            JSONObject o = new JSONObject().put("id", now + "-" + Integer.toHexString((int) (Math.random() * 0xFFFF)))
                    .put("q", q).put("a", a).put("t", now);
            if (quote != null && !quote.isEmpty() && block >= 0) {
                o.put("quote", quote).put("block", block);
            }
            array.put(o);
            prefs.edit().putString("h_" + lessonId, array.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    void remove(String lessonId, int index) {
        try {
            JSONArray array = new JSONArray(prefs.getString("h_" + lessonId, "[]"));
            JSONArray kept = new JSONArray();
            JSONArray deleted = new JSONArray(prefs.getString("deleted", "[]"));
            for (int i = 0; i < array.length(); i++) {
                if (i != index) {
                    kept.put(array.get(i));
                } else {
                    deleted.put(SyncMerge.itemId(array.getJSONObject(i)));
                }
            }
            prefs.edit().putString("h_" + lessonId, kept.toString()).putString("deleted", deleted.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    // ---- 同步 ----
    void exportSync(JSONObject out) throws JSONException {
        JSONObject asks = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            if (e.getKey().startsWith("h_") && e.getValue() instanceof String) {
                asks.put(e.getKey().substring(2), new JSONArray((String) e.getValue()));
            }
        }
        out.put("asks", asks);
        out.put("askDel", new JSONArray(prefs.getString("deleted", "[]")));
    }

    void importSync(JSONObject in) throws JSONException {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : prefs.getAll().keySet()) {
            if (k.startsWith("h_")) {
                e.remove(k);
            }
        }
        JSONObject asks = in.optJSONObject("asks");
        for (java.util.Iterator<String> it = asks == null ? null : asks.keys(); it != null && it.hasNext(); ) {
            String lesson = it.next();
            e.putString("h_" + lesson, asks.getJSONArray(lesson).toString());
        }
        JSONArray del = in.optJSONArray("askDel");
        e.putString("deleted", del == null ? "[]" : del.toString());
        e.apply();
    }

    // ---- 请求 ----
    /** 把课程正文拍平成纯文本，作为回答依据。 */
    /** 本课各小节标题，用于提问页的快捷话题。 */
    static List<String> headings(Content.Lesson lesson) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lesson.blocks.length(); i++) {
            JSONObject b = lesson.blocks.optJSONObject(i);
            if (b != null && "heading".equals(b.optString("type"))) {
                out.add(b.optString("text"));
            }
        }
        return out;
    }

    /** 内容块显示出来的纯文本（与界面上看到的一致），用于选取引用。 */
    static String blockText(JSONObject b) {
        StringBuilder sb = new StringBuilder();
        String type = b.optString("type");
        if (b.has("title")) {
            sb.append(b.optString("title"));
        }
        if (b.has("text")) {
            appendLine(sb, "text".equals(type) || "tip".equals(type)
                    ? Ui.rich(b.optString("text"), 0).toString() : b.optString("text"));
        }
        for (String key : new String[]{"items", "explain", "headers"}) {
            JSONArray a = b.optJSONArray(key);
            for (int i = 0; a != null && i < a.length(); i++) {
                appendLine(sb, Ui.rich(a.optString(i), 0).toString());
            }
        }
        JSONArray rows = b.optJSONArray("rows");
        for (int r = 0; rows != null && r < rows.length(); r++) {
            JSONArray row = rows.optJSONArray(r);
            List<String> cells = new ArrayList<>();
            for (int c = 0; row != null && c < row.length(); c++) {
                cells.add(row.optString(c));
            }
            appendLine(sb, android.text.TextUtils.join(" | ", cells));
        }
        if (b.has("caption")) {
            appendLine(sb, b.optString("caption"));
        }
        return sb.toString().trim();
    }

    private static void appendLine(StringBuilder sb, String s) {
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(s);
    }

    /** 引用原文的简短显示。 */
    static String shortQuote(String quote) {
        String s = quote.replace('\n', ' ').trim();
        return s.length() > 60 ? s.substring(0, 60) + "…" : s;
    }

    /** 长按某个内容块时引用的原文。 */
    static String snippet(JSONObject b) {
        String s = b.optString("text", "");
        if (s.isEmpty()) {
            s = b.optString("title", "");
        }
        if (s.isEmpty()) {
            JSONArray items = b.optJSONArray("items");
            if (items == null) {
                items = b.optJSONArray("headers");
            }
            if (items != null) {
                List<String> parts = new ArrayList<>();
                for (int i = 0; i < items.length(); i++) {
                    parts.add(items.optString(i));
                }
                s = android.text.TextUtils.join("；", parts);
            }
        }
        s = s.replace("**", "").replace("`", "").replace('\n', ' ').trim();
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }

    static String lessonText(Content.Lesson lesson) {
        StringBuilder sb = new StringBuilder();
        sb.append("课程：").append(lesson.track.title).append(" / ").append(lesson.title).append('\n');
        sb.append(lesson.summary).append('\n');
        JSONArray blocks = lesson.blocks;
        for (int i = 0; i < blocks.length() && sb.length() < CONTEXT_CHARS; i++) {
            JSONObject b = blocks.optJSONObject(i);
            if (b == null) {
                continue;
            }
            String type = b.optString("type");
            if ("heading".equals(type)) {
                sb.append("\n## ").append(b.optString("text")).append('\n');
                continue;
            }
            if ("diagram".equals(type) || "plot".equals(type) || "bars".equals(type)) {
                sb.append("[图] ");
            }
            append(sb, b.optString("title"));
            append(sb, b.optString("text"));
            append(sb, b.optString("caption"));
            JSONArray nodes = b.optJSONArray("nodes");
            if (nodes != null) {
                List<String> labels = new ArrayList<>();
                for (int n = 0; n < nodes.length(); n++) {
                    JSONObject node = nodes.optJSONObject(n);
                    if (node != null) {
                        labels.add(node.optString("label").replace('\n', ' '));
                    }
                }
                sb.append("节点：").append(android.text.TextUtils.join(" → ", labels)).append('\n');
            }
            appendArray(sb, b.optJSONArray("items"));
            appendArray(sb, b.optJSONArray("explain"));
            JSONArray rows = b.optJSONArray("rows");
            if (rows != null) {
                appendArray(sb, b.optJSONArray("headers"));
                for (int r = 0; r < rows.length(); r++) {
                    appendArray(sb, rows.optJSONArray(r));
                }
            }
        }
        if (!lesson.keypoints.isEmpty()) {
            sb.append("要点：").append(android.text.TextUtils.join("；", lesson.keypoints));
        }
        return sb.length() > CONTEXT_CHARS ? sb.substring(0, CONTEXT_CHARS) : sb.toString();
    }

    private static void append(StringBuilder sb, String s) {
        if (s != null && !s.isEmpty()) {
            sb.append(s).append('\n');
        }
    }

    private static void appendArray(StringBuilder sb, JSONArray a) {
        if (a == null) {
            return;
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            parts.add(a.optString(i));
        }
        sb.append(android.text.TextUtils.join(" | ", parts)).append('\n');
    }

    /** 同步调用，需在后台线程执行。 */
    String ask(Content.Lesson lesson, List<Item> past, String question) throws IOException {
        try {
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content",
                    "你是一位耐心的 AI 算法导师，帮助学习者准备大模型、自动驾驶端到端、具身智能方向的算法岗。"
                            + "学习者正在学下面这节课，已经读过课程内容。问题里的「这里」「这个公式」「上面」等都指本课内容，"
                            + "引号里的文字是从课程中引用的原文。请紧扣本课内容，用中文简明地回答：先给直觉，再讲关键公式和符号含义，"
                            + "必要时举小例子；课程里没有的内容可以补充，但要说明。不要复述课程背景。"
                            + "回答控制在 400 字以内，用短段落或要点，不要使用 LaTeX。\n\n=== 本课内容 ===\n"
                            + lessonText(lesson)));
            for (int i = Math.max(0, past.size() - HISTORY_TURNS); i < past.size(); i++) {
                messages.put(new JSONObject().put("role", "user").put("content", past.get(i).q));
                messages.put(new JSONObject().put("role", "assistant").put("content", past.get(i).a));
            }
            messages.put(new JSONObject().put("role", "user").put("content", question));
            JSONObject body = new JSONObject().put("model", model()).put("messages", messages)
                    .put("temperature", 0.3);
            String url = base().replaceAll("/+$", "") + "/chat/completions";
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(90000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Authorization", "Bearer " + key());
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            String text = in == null ? "" : Repo.readAll(in);
            c.disconnect();
            if (code >= 400) {
                String msg = text;
                try {
                    msg = new JSONObject(text).getJSONObject("error").optString("message", text);
                } catch (JSONException ignored) {
                }
                throw new IOException("HTTP " + code + "：" + (msg.length() > 160 ? msg.substring(0, 160) : msg));
            }
            return new JSONObject(text).getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content").trim();
        } catch (JSONException exception) {
            throw new IOException("返回格式无法解析", exception);
        }
    }

    // ---- 设置对话框 ----
    static void showConfig(Activity activity, Runnable onSaved) {
        Ask ask = new Ask(activity);
        LinearLayout box = Ui.vertical(activity);
        int pad = Ui.dp(activity, 20);
        box.setPadding(pad, Ui.dp(activity, 4), pad, 0);
        box.addView(Ui.text(activity, "支持 OpenAI 兼容接口，如 DeepSeek、通义千问、火山方舟、Kimi。"
                + "Key 只存在本机。", 12.5f, Ui.SUB, false));
        EditText base = field(activity, box, "接口地址", ask.base(), false);
        EditText model = field(activity, box, "模型名", ask.model(), false);
        EditText key = field(activity, box, "API Key", ask.key(), true);
        new AlertDialog.Builder(activity)
                .setTitle("AI 问答设置")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    ask.save(base.getText().toString(), model.getText().toString(), key.getText().toString());
                    if (onSaved != null) {
                        onSaved.run();
                    }
                })
                .show();
    }

    private static EditText field(Activity activity, LinearLayout box, String label, String value, boolean secret) {
        box.addView(Ui.text(activity, label, 12, Ui.SUB, true), Ui.matchWrap(activity, 12));
        EditText edit = new EditText(activity);
        edit.setText(value);
        edit.setSingleLine(true);
        edit.setTextSize(14);
        edit.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(edit, Ui.matchWrap(activity, 0));
        return edit;
    }
}
