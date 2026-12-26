package com.sujyoth.ultron;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONObject;

/**
 * Posts the dashboard's alerts (agenda blocks, focus timer, low battery) as real
 * Android system notifications. The page talks to it through window.AndroidNotify.
 */
class NativeNotify {
    static final int REQ_NOTIF = 4202;

    private static final String CHANNEL_ID = "ultron_alerts";
    private static final String CHANNEL_NAME = "ULTRON alerts";
    private static final String CHANNEL_DESC = "Agenda reminders, focus timer and battery alerts";
    private static final int ACCENT = Color.parseColor("#ff3b3b");
    private static final String DEFAULT_TITLE = "ULTRON";
    private static final String PREFS = "ultron_native_bridge";

    private final Activity activity;
    private final WebView webView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private final Bridge bridge = new Bridge();
    private volatile String permState = "default";

    NativeNotify(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        createChannel();
        refreshPermissionState();
    }

    Object getBridge() {
        return bridge;
    }

    private final class Bridge {
        @JavascriptInterface
        public String permission() {
            return permState;
        }

        @JavascriptInterface
        public boolean isSupported() {
            return true;
        }

        @JavascriptInterface
        public void requestPermission() {
            main.post(new Runnable() {
                @Override public void run() {
                    requestPermissionInternal();
                }
            });
        }

        @JavascriptInterface
        public void notify(final String title, final String body, final String tag) {
            main.post(new Runnable() {
                @Override public void run() {
                    notifyInternal(title, body, tag);
                }
            });
        }

        @JavascriptInterface
        public void cancelAll() {
            main.post(new Runnable() {
                @Override public void run() {
                    cancelAllInternal();
                }
            });
        }
    }

    private void createChannel() {
        NotificationManager nm = activity.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(CHANNEL_DESC);
        channel.enableVibration(true);
        channel.setShowBadge(true);
        try { nm.createNotificationChannel(channel); } catch (Exception ignored) {}
    }

    private void refreshPermissionState() {
        if (Build.VERSION.SDK_INT < 33) {
            permState = "granted";
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            permState = "granted";
            return;
        }
        boolean asked = prefs.getBoolean("notif_asked", false);
        boolean canAsk = !asked || activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS);
        permState = canAsk ? "default" : "denied";
    }

    private void requestPermissionInternal() {
        refreshPermissionState();
        if (!"default".equals(permState)) {
            // Already allowed or permanently blocked - just report the current state.
            pushPermissionToJs();
            return;
        }
        prefs.edit().putBoolean("notif_asked", true).apply();
        if (Build.VERSION.SDK_INT >= 33) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } else {
            permState = "granted";
            pushPermissionToJs();
        }
    }

    /** Called by MainActivity after the notification permission dialog closes. */
    void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (requestCode != REQ_NOTIF) return;
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        prefs.edit().putBoolean("notif_asked", true).apply();
        if (granted) {
            permState = "granted";
        } else if (Build.VERSION.SDK_INT >= 33) {
            boolean canAsk = activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS);
            permState = canAsk ? "default" : "denied";
        } else {
            permState = "denied";
        }
        pushPermissionToJs();
    }

    /** Called by MainActivity on resume, so the page learns if the user changed the setting. */
    void onResume() {
        refreshPermissionState();
        pushPermissionToJs();
    }

    private void pushPermissionToJs() {
        final String js = "window.__androidNotify && window.__androidNotify('permission', "
                + JSONObject.quote(permState) + ");";
        webView.post(new Runnable() {
            @Override public void run() {
                try { webView.evaluateJavascript(js, null); } catch (Exception ignored) {}
            }
        });
    }

    private void notifyInternal(String title, String body, String tag) {
        if (!"granted".equals(permState)) {
            refreshPermissionState();
            if (!"granted".equals(permState)) return;
        }
        String safeTitle = (title == null || title.trim().isEmpty()) ? DEFAULT_TITLE : title.trim();
        String safeBody = body == null ? "" : body.trim();
        Intent intent = new Intent(activity, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                activity, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = new Notification.Builder(activity, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(safeTitle)
                .setContentText(safeBody)
                .setStyle(new Notification.BigTextStyle().bigText(safeBody))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(ACCENT);

        NotificationManager nm = activity.getSystemService(NotificationManager.class);
        if (nm == null) return;
        try { nm.notify(notificationId(tag, safeTitle), builder.build()); } catch (Exception ignored) {}
    }

    private void cancelAllInternal() {
        NotificationManager nm = activity.getSystemService(NotificationManager.class);
        if (nm != null) {
            try { nm.cancelAll(); } catch (Exception ignored) {}
        }
    }

    private static int notificationId(String tag, String title) {
        String key = (tag == null || tag.isEmpty()) ? title : tag;
        int hash = key.hashCode();
        return hash == Integer.MIN_VALUE ? 1 : Math.abs(hash);
    }
}
