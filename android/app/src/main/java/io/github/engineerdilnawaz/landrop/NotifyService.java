package io.github.engineerdilnawaz.landrop;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Shows new messages and alerts while LANDrop isn't open, with no internet and no Google services: it keeps a quiet
 * connection to the computer on the Wi-Fi, which doesn't make this phone look online. Android requires a small
 * ongoing notification while it listens. Tapping a notification opens that chat, or what the alert is about.
 */
public class NotifyService extends Service {
    private static final String LISTENING = "listening";
    private static final String MESSAGES = "messages";
    private static final String ALERTS = "alerts";
    private static final int LISTENING_ID = 1;
    private static final String DEFAULT_LOUNGE_NAME = "Wi-Fi Lounge";

    /** LANDrop is on screen: its page shows what arrives, so no notifications. */
    static volatile boolean appVisible;
    /** Each chat's unseen lines, by notification id; cleared once LANDrop is opened. */
    private static final Map<Integer, List<String>> unseen = new HashMap<>();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private final OkHttpClient client = new OkHttpClient.Builder().pingInterval(30, TimeUnit.SECONDS).build();
    private SharedPreferences prefs;
    private WebSocket socket;
    private boolean stopped;
    private int failures;
    private String selfId;
    private String loungeName = DEFAULT_LOUNGE_NAME;
    private final Map<String, String> names = new HashMap<>();
    private final Map<String, String> groups = new HashMap<>();

    /** Starts listening, if the user lets LANDrop show notifications. */
    static void start(Context context) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        try {
            context.startForegroundService(new Intent(context, NotifyService.class));
        } catch (Exception ignored) {
            // Android refused to start it from here (the app is in the background): it starts next time LANDrop opens.
        }
    }

    /** LANDrop was opened: what it would show is on screen now. */
    static void clearShown(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        synchronized (unseen) {
            for (int id : unseen.keySet()) manager.cancel(id);
            unseen.clear();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("landrop", MODE_PRIVATE);
        NotificationManager manager = getSystemService(NotificationManager.class);
        NotificationChannel listening = new NotificationChannel(LISTENING, "Listening for messages", NotificationManager.IMPORTANCE_MIN);
        listening.setDescription("Shown while LANDrop listens for messages in the background. You can hide it.");
        manager.createNotificationChannel(listening);
        manager.createNotificationChannel(new NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH));
        NotificationChannel alerts = new NotificationChannel(ALERTS, "Alerts", NotificationManager.IMPORTANCE_DEFAULT);
        alerts.setDescription("New devices, and who copied what you shared");
        manager.createNotificationChannel(alerts);
        showListening("Looking for your computer…");
        connect();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        stopped = true;
        if (socket != null) socket.close(1000, "Stopped");
        background.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---------- Connecting ----------

    private void connect() {
        if (stopped) return;
        background.execute(() -> {
            String host = prefs.getString("host", null);
            String name = prefs.getString("hostName", null);
            JSONObject identity = identity();
            JSONObject health = host == null ? null : health(host);
            // Answering at that address on another Wi-Fi is another network's computer: not this space's.
            if (health != null && !MainActivity.inSpace(prefs, health.optString("network", ""))) health = null;
            // The computer moved (router restarted): look for it on the Wi-Fi, as the app does.
            if (health == null && failures >= 2) {
                for (MainActivity.Found found : MainActivity.scan()) {
                    if ((name == null || name.equals(found.name())) && MainActivity.inSpace(prefs, found.network())) {
                        host = found.url();
                        prefs.edit().putString("host", host).apply();
                        health = health(host);
                        break;
                    }
                }
            }
            if (health == null || identity == null) {
                retry();
                return;
            }
            String url = host.replaceFirst("^http", "ws") + "/api/v1/ws";
            int version = health.optInt("protocolVersion");
            String label = name != null ? name.replaceFirst("\\.local$", "") : Uri.parse(host).getHost();
            main.post(() -> {
                if (stopped) return;
                socket = client.newWebSocket(new Request.Builder().url(url).build(), new Listener(identity, version, label));
            });
        });
    }

    private void retry() {
        failures++;
        if (!stopped) main.postDelayed(this::connect, Math.min(60_000, 5_000L * failures));
    }

    private class Listener extends WebSocketListener {
        private final JSONObject identity;
        private final int version;
        private final String hostName;

        Listener(JSONObject identity, int version, String hostName) {
            this.identity = identity;
            this.version = version;
            this.hostName = hostName;
        }

        @Override
        public void onOpen(WebSocket ws, Response response) {
            try {
                byte[] tab = new byte[16];
                new SecureRandom().nextBytes(tab);
                StringBuilder tabId = new StringBuilder();
                for (byte b : tab) tabId.append(String.format("%02x", b));
                ws.send(new JSONObject()
                        .put("type", "hello")
                        .put("protocolVersion", version)
                        .put("deviceId", identity.getString("deviceId"))
                        .put("deviceSecret", identity.getString("deviceSecret"))
                        .put("tabId", tabId.toString())
                        .put("name", identity.optString("name", "Android"))
                        .put("background", true)
                        .toString());
            } catch (Exception e) {
                ws.close(1000, "No identity");
            }
        }

        @Override
        public void onMessage(WebSocket ws, String text) {
            try {
                JSONObject event = new JSONObject(text);
                main.post(() -> handle(event, hostName));
            } catch (Exception ignored) {
                // Not something to show.
            }
        }

        @Override
        public void onClosed(WebSocket ws, int code, String reason) {
            lost(ws);
        }

        @Override
        public void onFailure(WebSocket ws, Throwable t, Response response) {
            lost(ws);
        }

        private void lost(WebSocket ws) {
            main.post(() -> {
                if (socket != ws || stopped) return;
                socket = null;
                showListening("Looking for your computer…");
                retry();
            });
        }
    }

    /** The page's identity for this phone, from the data the app keeps for it. */
    private JSONObject identity() {
        try {
            JSONObject storage = new JSONObject(prefs.getString("storage", "{}"));
            String saved = storage.optString("landrop.identity", null);
            if (saved == null) return null;
            JSONObject identity = new JSONObject(saved);
            return identity.has("deviceId") && identity.has("deviceSecret") ? identity : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static JSONObject health(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url + "/api/v1/health").openConnection();
            c.setConnectTimeout(2000);
            c.setReadTimeout(2000);
            if (c.getResponseCode() != 200) return null;
            JSONObject body = new JSONObject(MainActivity.read(c.getInputStream()));
            return body.optBoolean("ok") ? body : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---------- What arrives ----------

    private void handle(JSONObject event, String hostName) {
        switch (event.optString("type")) {
            case "session:welcome": {
                failures = 0;
                selfId = event.optJSONObject("self") != null ? event.optJSONObject("self").optString("id") : null;
                JSONArray directory = event.optJSONArray("directory");
                for (int i = 0; directory != null && i < directory.length(); i++) remember(directory.optJSONObject(i));
                JSONArray list = event.optJSONArray("groups");
                for (int i = 0; list != null && i < list.length(); i++) group(list.optJSONObject(i));
                JSONArray meta = event.optJSONArray("chatMeta");
                for (int i = 0; meta != null && i < meta.length(); i++) meta(meta.optJSONObject(i));
                showListening("Listening for messages from " + hostName);
                break;
            }
            case "presence:update": {
                JSONArray online = event.optJSONArray("online");
                for (int i = 0; online != null && i < online.length(); i++) remember(online.optJSONObject(i));
                break;
            }
            case "device:updated":
                remember(event.optJSONObject("device"));
                break;
            case "group:updated":
                group(event.optJSONObject("group"));
                break;
            case "chat:meta":
                meta(event.optJSONObject("meta"));
                break;
            case "message:created":
                message(event.optJSONObject("message"));
                break;
            case "notification:created":
                alert(event.optJSONObject("notification"));
                break;
            default:
                break;
        }
    }

    private void remember(JSONObject device) {
        if (device != null && device.has("id")) names.put(device.optString("id"), device.optString("name"));
    }

    private void group(JSONObject group) {
        if (group != null && group.has("id")) groups.put(group.optString("id"), group.optString("name"));
    }

    private void meta(JSONObject meta) {
        if (meta != null && "group".equals(meta.optString("chatId"))) loungeName = meta.optString("name", DEFAULT_LOUNGE_NAME);
    }

    private String nameOf(String deviceId, String fallback) {
        String name = names.get(deviceId);
        return name == null || name.isEmpty() ? fallback : name;
    }

    private void message(JSONObject message) {
        if (message == null || appVisible || message.optString("senderId").equals(selfId)) return;
        String chatId = message.optString("chatId");
        String sender = nameOf(message.optString("senderId"), message.optString("senderName", "Someone"));
        String title = "group".equals(chatId) ? loungeName : groups.containsKey(chatId) ? groups.get(chatId) : sender;
        boolean shared = "group".equals(chatId) || groups.containsKey(chatId);
        String body = message.has("text") ? message.optString("text") : describe(message.optJSONObject("attachment"));
        String line = shared ? sender + ": " + body : body;
        int id = ("chat:" + chatId).hashCode();
        List<String> lines;
        synchronized (unseen) {
            lines = unseen.computeIfAbsent(id, k -> new ArrayList<>());
            lines.add(line);
            while (lines.size() > 6) lines.remove(0);
            lines = new ArrayList<>(lines);
        }
        Notification.InboxStyle inbox = new Notification.InboxStyle();
        for (String l : lines) inbox.addLine(l);
        String link = "#/chat/" + Uri.encode(chatId) + "/" + message.optString("id");
        Notification notification = new Notification.Builder(this, MESSAGES)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(line)
                .setStyle(lines.size() > 1 ? inbox : new Notification.BigTextStyle().bigText(line))
                .setNumber(lines.size())
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setAutoCancel(true)
                .setContentIntent(opening(link, id))
                .build();
        show(id, notification);
    }

    private static String describe(JSONObject attachment) {
        if (attachment == null) return "Message";
        String type = attachment.optString("mimeType");
        if (type.startsWith("image/")) return "Photo";
        if (type.startsWith("video/")) return "Video";
        if (type.startsWith("audio/")) return "Voice message";
        return attachment.optString("name", "File");
    }

    /** The same words as the Alerts tab (describeNotification in the web app). */
    private void alert(JSONObject n) {
        if (n == null || appVisible) return;
        String who = nameOf(n.optString("deviceId"), "A device");
        String excerpt = n.optString("excerpt", "");
        String text;
        switch (n.optString("kind")) {
            case "joined":
                text = who + " joined LANDrop";
                break;
            case "clip-copied":
                text = who + " copied " + (excerpt.isEmpty() ? "your shared entry" : "“" + excerpt + "”");
                break;
            case "clip-unshared":
                text = who + " stopped sharing " + (excerpt.isEmpty() ? "a clipboard entry" : "“" + excerpt + "”");
                break;
            default:
                return;
        }
        int id = ("alert:" + n.optString("id")).hashCode();
        synchronized (unseen) {
            unseen.put(id, new ArrayList<>());
        }
        show(id, new Notification.Builder(this, ALERTS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("LANDrop")
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(opening(n.optString("link", "#/alerts"), id))
                .build());
    }

    private PendingIntent opening(String link, int requestCode) {
        Intent intent = new Intent(this, MainActivity.class)
                .putExtra(MainActivity.LINK, link)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, requestCode, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void show(int id, Notification notification) {
        try {
            getSystemService(NotificationManager.class).notify(id, notification);
        } catch (SecurityException ignored) {
            // Notifications were turned off for LANDrop.
        }
    }

    private void showListening(String text) {
        Notification notification = new Notification.Builder(this, LISTENING)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle("LANDrop")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(LISTENING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
        else startForeground(LISTENING_ID, notification);
    }
}
