package com.zhouhaoran.d2up;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 应用内检查更新：读取 version.json，下载 APK，校验 sha256 后调起安装。 */
final class Updater {
    private static final String TAG = "D2UP";
    static final String UPDATE_INFO_URL =
            "https://raw.githubusercontent.com/zhouhaoran-TJU/D2UP/main/dist/version.json";
    static final String WEB_URL = "https://zhouhaoran-tju.github.io/D2UP/web/";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    private Updater() {
    }

    @SuppressWarnings("deprecation")
    static PackageInfo packageInfo(Activity activity) {
        try {
            return activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
        } catch (Exception exception) {
            return new PackageInfo();
        }
    }

    static String versionName(Activity activity) {
        String name = packageInfo(activity).versionName;
        return name == null ? "?" : name;
    }

    @SuppressWarnings("deprecation")
    static void check(Activity activity, boolean manual) {
        if (manual) {
            Toast.makeText(activity, "正在检查更新", Toast.LENGTH_SHORT).show();
        }
        IO.execute(() -> {
            try {
                JSONObject info = new JSONObject(readUrl(UPDATE_INFO_URL));
                int latest = info.optInt("versionCode", 0);
                String name = info.optString("versionName", "");
                String apkUrl = info.optString("apkUrl", "");
                String notes = info.optString("notes", "");
                long size = info.optLong("apkSize", 0L);
                String sha = info.optString("sha256", "");
                int current = packageInfo(activity).versionCode;
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing()) {
                        return;
                    }
                    if (latest > current && !apkUrl.isEmpty()) {
                        String message = "发现新版本 " + name;
                        if (size > 0) {
                            message += String.format(Locale.US, "\n大小：%.1f MB", size / 1048576.0);
                        }
                        if (!notes.trim().isEmpty()) {
                            message += "\n\n" + notes.trim();
                        }
                        new AlertDialog.Builder(activity)
                                .setTitle("D2UP 更新")
                                .setMessage(message)
                                .setNegativeButton("稍后", null)
                                .setPositiveButton("下载并安装", (d, w) -> download(activity, apkUrl, sha))
                                .show();
                    } else if (manual) {
                        Toast.makeText(activity, "当前已是最新版本", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception exception) {
                Log.w(TAG, "Update check failed", exception);
                if (manual) {
                    activity.runOnUiThread(() -> Toast.makeText(activity, "更新检查失败", Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    @SuppressWarnings("deprecation")
    private static void download(Activity activity, String apkUrl, String sha) {
        ProgressDialog dialog = new ProgressDialog(activity);
        dialog.setMessage("正在下载更新包");
        dialog.setIndeterminate(true);
        dialog.setCancelable(false);
        dialog.show();
        IO.execute(() -> {
            try {
                File apk = new File(activity.getExternalFilesDir(null), ApkProvider.APK_NAME);
                downloadFile(apkUrl, apk);
                if (!sha.trim().isEmpty() && !sha.equalsIgnoreCase(sha256(apk))) {
                    throw new IOException("APK 校验失败");
                }
                activity.runOnUiThread(() -> {
                    dialog.dismiss();
                    install(activity);
                });
            } catch (IOException exception) {
                Log.w(TAG, "Update download failed", exception);
                activity.runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(activity, "更新包下载失败", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private static void install(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(activity, "请允许 D2UP 安装更新", Toast.LENGTH_LONG).show();
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }
        Uri uri = Uri.parse("content://" + activity.getPackageName() + ".apkprovider/" + ApkProvider.APK_NAME);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
    }

    private static String readUrl(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        try (InputStream input = connection.getInputStream()) {
            return Repo.readAll(input);
        } finally {
            connection.disconnect();
        }
    }

    private static void downloadFile(String url, File output) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        try (InputStream input = connection.getInputStream(); FileOutputStream out = new FileOutputStream(output)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                out.write(buffer, 0, count);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) >= 0) {
                    digest.update(buffer, 0, count);
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 不可用", exception);
        }
    }
}
