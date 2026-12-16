package com.zhouhaoran.d2up;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Supabase 账号登录与数据同步。 */
final class Account {
    static final String URL_BASE = "https://iovsvxbcoktihubvkffg.supabase.co";
    /** publishable key 可以公开，数据靠行级权限保护。 */
    static final String API_KEY = "sb_publishable_T2d0JTqq-SGGOH3t8onh2w_gamQQULB";
    private static final String TAG = "D2UP";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final long MIN_INTERVAL_MS = 30_000;
    private static long lastSync;

    interface Callback {
        void done(String error);
    }

    private final Context context;
    private final SharedPreferences prefs;

    Account(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences("d2up_account", Context.MODE_PRIVATE);
    }

    /** 用户名在 Supabase 里映射成一个内部邮箱，用户看不到也不用收信。 */
    static final String USER_DOMAIN = "@users.d2up.app";

    /** 用户名规则：3-20 位小写字母、数字或下划线；不合法返回 null。 */
    static String normalize(String username) {
        String u = username == null ? "" : username.trim().toLowerCase(java.util.Locale.US);
        return u.matches("[a-z0-9_]{3,20}") ? u : null;
    }

    boolean loggedIn() {
        return !prefs.getString("refresh", "").isEmpty();
    }

    String username() {
        String e = prefs.getString("email", "");
        return e.endsWith(USER_DOMAIN) ? e.substring(0, e.length() - USER_DOMAIN.length()) : e;
    }

    long lastSyncTime() {
        return prefs.getLong("synced_at", 0);
    }

    void logout() {
        prefs.edit().clear().apply();
    }

    // ---- 登录 / 注册 ----
    /** 同步执行；返回 null 表示成功。注册成功但需邮箱确认时返回提示文字。 */
    String signIn(String username, String password, boolean signUp) {
        String user = normalize(username);
        if (user == null) {
            return "用户名需 3-20 位，只能用字母、数字和下划线";
        }
        String email = user + USER_DOMAIN;
        try {
            JSONObject body = new JSONObject().put("email", email).put("password", password);
            JSONObject r = request("POST", signUp ? "/auth/v1/signup" : "/auth/v1/token?grant_type=password",
                    body, null);
            if (!r.has("access_token")) {
                return signUp ? "注册成功，但服务器开着邮箱确认，暂时无法登录，请联系管理员关闭" : "登录失败";
            }
            saveSession(r, email);
            return null;
        } catch (IOException exception) {
            return friendly(exception.getMessage());
        } catch (JSONException exception) {
            return "返回格式无法解析";
        }
    }

    private void saveSession(JSONObject r, String email) {
        JSONObject user = r.optJSONObject("user");
        SharedPreferences.Editor e = prefs.edit()
                .putString("access", r.optString("access_token"))
                .putString("refresh", r.optString("refresh_token"))
                .putLong("expires", System.currentTimeMillis() / 1000 + r.optLong("expires_in", 3600));
        if (user != null) {
            e.putString("uid", user.optString("id")).putString("email", user.optString("email", email));
        }
        e.apply();
    }

    private String token() throws IOException, JSONException {
        if (System.currentTimeMillis() / 1000 > prefs.getLong("expires", 0) - 60) {
            JSONObject r = request("POST", "/auth/v1/token?grant_type=refresh_token",
                    new JSONObject().put("refresh_token", prefs.getString("refresh", "")), null);
            saveSession(r, prefs.getString("email", ""));
        }
        return prefs.getString("access", "");
    }

    private static String friendly(String message) {
        String m = message == null ? "" : message;
        if (m.contains("Invalid login credentials")) {
            return "用户名或密码不对";
        }
        if (m.contains("Email not confirmed")) {
            return "账号未激活：服务器开着邮箱确认，请联系管理员关闭";
        }
        if (m.contains("already registered") || m.contains("already exists")) {
            return "这个用户名已被注册，换一个或直接登录";
        }
        if (m.contains("rate limit")) {
            return "操作太频繁，请稍后再试";
        }
        if (m.contains("Password should be")) {
            return "密码至少 6 位";
        }
        return m.isEmpty() ? "网络错误" : m;
    }

    // ---- 同步 ----
    /** 后台同步；force=false 时 30 秒内最多一次。 */
    void syncAsync(boolean force, Callback callback) {
        if (!loggedIn() || (!force && System.currentTimeMillis() - lastSync < MIN_INTERVAL_MS)) {
            return;
        }
        lastSync = System.currentTimeMillis();
        IO.execute(() -> {
            String error = sync();
            if (callback != null) {
                callback.done(error);
            }
        });
    }

    /** 拉取 -> 合并 -> 写回本地 -> 有变化时上传。返回 null 表示成功。 */
    synchronized String sync() {
        try {
            String access = token();
            String uid = prefs.getString("uid", "");
            JSONObject local = new Store(context).exportSync();
            new Ask(context).exportSync(local);
            local.put("v", 1);
            JSONObject remote = new JSONObject();
            JSONObject r = request("GET", "/rest/v1/user_data?select=data&user_id=eq." + uid, null, access);
            JSONArray rows = r.optJSONArray("rows");
            if (rows != null && rows.length() > 0) {
                remote = rows.getJSONObject(0).optJSONObject("data");
                if (remote == null) {
                    remote = new JSONObject();
                }
            }
            JSONObject merged = SyncMerge.merge(local, remote);
            new Store(context).importSync(merged);
            new Ask(context).importSync(merged);
            if (!same(merged, remote)) {
                JSONObject row = new JSONObject().put("user_id", uid).put("data", merged)
                        .put("updated_at", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",
                                java.util.Locale.US).format(new java.util.Date()));
                request("POST", "/rest/v1/user_data?on_conflict=user_id", row, access);
            }
            prefs.edit().putLong("synced_at", System.currentTimeMillis()).apply();
            return null;
        } catch (IOException exception) {
            Log.w(TAG, "sync failed", exception);
            String m = exception.getMessage() == null ? "" : exception.getMessage();
            if (m.contains("PGRST205")) {
                return "服务器还没建表，请先运行 docs/supabase.sql";
            }
            if (m.contains("refresh_token") || m.contains("Invalid Refresh Token")) {
                logout();
                return "登录已过期，请重新登录";
            }
            return friendly(m);
        } catch (JSONException exception) {
            return "同步数据格式错误";
        }
    }

    private static boolean same(JSONObject a, JSONObject b) {
        try {
            return SyncMerge.merge(a, new JSONObject()).toString().equals(SyncMerge.merge(b, new JSONObject()).toString());
        } catch (JSONException exception) {
            return false;
        }
    }

    // ---- HTTP ----
    private static JSONObject request(String method, String path, JSONObject body, String bearer)
            throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(URL_BASE + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestMethod(method);
        c.setRequestProperty("apikey", API_KEY);
        c.setRequestProperty("Content-Type", "application/json");
        if (bearer != null) {
            c.setRequestProperty("Authorization", "Bearer " + bearer);
        }
        if (path.startsWith("/rest/") && "POST".equals(method)) {
            c.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
        }
        if (body != null) {
            c.setDoOutput(true);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        String text = in == null ? "" : Repo.readAll(in);
        c.disconnect();
        if (code >= 400) {
            String msg = text;
            try {
                JSONObject err = new JSONObject(text);
                msg = err.optString("code", "") + " " + err.optString("msg", err.optString("message",
                        err.optString("error_description", text)));
            } catch (JSONException ignored) {
            }
            throw new IOException(msg.trim());
        }
        text = text.trim();
        if (text.startsWith("[")) {
            return new JSONObject().put("rows", new JSONArray(text));
        }
        return text.isEmpty() ? new JSONObject() : new JSONObject(text);
    }
}
