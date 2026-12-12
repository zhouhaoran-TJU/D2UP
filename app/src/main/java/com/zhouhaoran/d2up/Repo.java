package com.zhouhaoran.d2up;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 从 assets/content 加载内容，进程内只解析一次。 */
final class Repo {
    private static final String TAG = "D2UP";
    private static Content content;

    private Repo() {
    }

    static synchronized Content get(Context context) {
        if (content != null) {
            return content;
        }
        Content loaded = new Content();
        for (String id : Content.TRACK_ORDER) {
            try (InputStream input = context.getAssets().open("content/" + id + ".json")) {
                loaded.add(Content.parseTrack(new JSONObject(readAll(input))));
            } catch (Exception exception) {
                Log.w(TAG, "Failed to load track " + id, exception);
            }
        }
        content = loaded;
        return content;
    }

    static String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int count;
        while ((count = input.read(buffer)) >= 0) {
            out.write(buffer, 0, count);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
