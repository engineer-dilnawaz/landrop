package io.github.engineerdilnawaz.landrop;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * LANDrop for Android: the LANDrop page from the computer that hosts it, in an app that finds that
 * computer on the Wi-Fi by itself (so a new address after a router restart doesn't matter) and gives
 * the page an identity fixed to this phone (so it is always the same device, even after a reinstall).
 */
public class MainActivity extends Activity {
    private static final int PORT = 4545;
    private static final String HEALTH = "/api/v1/health";
    private static final int PICK_FILES = 1;
    private static final int MICROPHONE = 2;
    private static final int NOTIFICATIONS = 3;
    /** On the intent from a tapped notification: where in the app to go, like "#/chat/<id>". */
    static final String LINK = "link";
    /** Where each computer serves the app, and its version beside it. */
    private static final String VERSION_FILE = "/LANDrop-version.json";
    /** What this version keeps; older saved data is cleared once (see cleanStart). Matches the computers' data-version. */
    private static final int DATA_VERSION = 2;
    private static final String APK_FILE = "/LANDrop.apk";

    /**
     * Runs before the page's own code: brings back the page's saved data (identity, settings, drafts),
     * which the browser keeps per address and so would lose when the computer's address changes, and
     * hands every later change to the app to keep.
     */
    private static final String KEEP_STORAGE = "(function () {"
            + "var app = window.LANDropApp; if (!app || window.__landropKept) return; window.__landropKept = true;"
            + "var ls = window.localStorage, proto = Storage.prototype, saved = {};"
            + "try { saved = JSON.parse(app.storage() || '{}'); } catch (e) {}"
            + "var keys = Object.keys(saved);"
            // Always replaced: a new Wi-Fi's space starts empty, even at an address another network used.
            + "ls.clear(); keys.forEach(function (k) { ls.setItem(k, saved[k]); });"
            + "var timer;"
            + "function save() { timer = undefined; var o = {}; for (var i = 0; i < ls.length; i++) { var k = ls.key(i); o[k] = ls.getItem(k); } app.setStorage(location.origin, JSON.stringify(o)); }"
            + "function soon() { if (!timer) timer = setTimeout(save, 500); }"
            + "function now() { if (timer) { clearTimeout(timer); save(); } }"
            + "['setItem', 'removeItem', 'clear'].forEach(function (name) { var original = proto[name];"
            + "  proto[name] = function () { var result = original.apply(this, arguments); if (this === ls) soon(); return result; }; });"
            + "addEventListener('pagehide', now);"
            + "document.addEventListener('visibilitychange', function () { if (document.hidden) now(); });"
            + "})();";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private WebView web;
    private LinearLayout status;
    private TextView statusText;
    private Button retry;
    /** The computer the page comes from, e.g. http://192.168.0.153:4545, once found. Read by the page's bridge. */
    private volatile String host;
    private boolean finding;
    private ValueCallback<Uri[]> pickedFiles;
    private PermissionRequest microphoneRequest;
    /** The version this run already offered, so "Later" isn't asked again until the app is next opened. */
    private long offeredVersion;
    /** An update waiting for the user to allow LANDrop to install apps, carried on when they come back. */
    private String updateFrom;
    /** Where a tapped notification goes, waiting for the page to be open. */
    private String pendingLink;

    /** A LANDrop host that answered, and the network it's serving ("" from a LANDrop too old to say). */
    record Found(String url, String name, String network) {}

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("landrop", MODE_PRIVATE);
        cleanStart();
        pendingLink = getIntent().getStringExtra(LINK);

        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web);
        root.addView(buildStatus());
        setContentView(root);
        keepClearOfSystemBars(root);
        setUpWebView();
        handleBack();
        find();
    }

    /**
     * Pairing replaced how computers link, and the computers start their history over: the first start of this
     * version forgets the computer it used, the page's saved data and each Wi-Fi's space, once. The page then says so
     * (Bridge.takeResetNote), if there was anything to forget.
     */
    private void cleanStart() {
        if (prefs.getInt("dataVersion", 0) >= DATA_VERSION) return;
        boolean had = prefs.contains("host") || prefs.contains("spaces");
        prefs.edit().remove("host").remove("hostName").remove("storage").remove("spaces").remove("space")
                .putInt("dataVersion", DATA_VERSION).putBoolean("resetNote", had).apply();
        WebStorage.getInstance().deleteAllData();
    }

    /** A notification was tapped while LANDrop was already running: go where it points. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String link = intent.getStringExtra(LINK);
        if (link == null || !link.startsWith("#/")) return;
        if (host != null && status.getVisibility() == View.GONE) web.evaluateJavascript("location.hash = " + JSONObject.quote(link), null);
        else pendingLink = link;
    }

    @Override
    protected void onPause() {
        NotifyService.appVisible = false;
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotifyService.appVisible = true;
        NotifyService.clearShown(this);
        if (updateFrom != null && getPackageManager().canRequestPackageInstalls()) {
            String from = updateFrom;
            updateFrom = null;
            update(from);
        }
        // Back after a while: the computer may have a new address by now (router restarted, other Wi-Fi).
        String current = host;
        if (current == null || finding) return;
        String name = prefs.getString("hostName", null);
        background.execute(() -> {
            Found found = probe(current, 1500);
            if (found == null || (name != null && !name.equals(found.name())) || !inSpace(prefs, found.network())) main.post(this::find);
        });
    }

    // ---------- A space for each Wi-Fi ----------

    /*
     * Each Wi-Fi network gets its own space: the computer used there and the page's saved data (pins, drafts,
     * settings), so nothing from one router's devices shows on another's. The space in use is kept under "host",
     * "hostName" and "storage", where the page and the notification service read it; the others wait in "spaces",
     * by the network id the computer reports. This phone stays the same device everywhere (see Bridge.deviceKey).
     */

    /** Whether `network` is the one this phone's space is for: true when either can't say. */
    static boolean inSpace(SharedPreferences prefs, String network) {
        String space = prefs.getString("space", null);
        return network == null || network.isEmpty() || space == null || space.equals(network);
    }

    /** The computer last used on `network`, if this phone has been there. */
    static String savedName(SharedPreferences prefs, String network) {
        if (network == null || network.isEmpty()) return null;
        if (network.equals(prefs.getString("space", null))) return prefs.getString("hostName", null);
        try {
            JSONObject saved = new JSONObject(prefs.getString("spaces", "{}")).optJSONObject(network);
            return saved == null ? null : saved.optString("hostName", null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Moves to `network`'s space: puts the current one away and brings that one back, or starts it empty. The first
     * time, the data from before there were spaces becomes this network's. A LANDrop too old to say its network
     * leaves the space as it is.
     */
    static synchronized void switchSpace(SharedPreferences prefs, String network) {
        if (network == null || network.isEmpty()) return;
        String current = prefs.getString("space", null);
        if (network.equals(current)) return;
        SharedPreferences.Editor edit = prefs.edit().putString("space", network);
        if (current != null) {
            try {
                JSONObject spaces = new JSONObject(prefs.getString("spaces", "{}"));
                spaces.put(current, new JSONObject()
                        .put("host", prefs.getString("host", ""))
                        .put("hostName", prefs.getString("hostName", ""))
                        .put("storage", prefs.getString("storage", "{}")));
                JSONObject next = spaces.optJSONObject(network);
                spaces.remove(network);
                edit.putString("spaces", spaces.toString());
                if (next != null) {
                    edit.putString("host", next.optString("host")).putString("hostName", next.optString("hostName")).putString("storage", next.optString("storage", "{}"));
                } else {
                    edit.remove("host").remove("hostName").putString("storage", "{}");
                }
            } catch (Exception e) {
                return;
            }
        }
        // Synchronous: the page that loads next reads it straight away.
        edit.commit();
    }

    // ---------- Finding the computer ----------

    /** Tries the computer used last, then every address on this phone's networks, and opens what answers. */
    private void find() {
        if (finding) return;
        finding = true;
        showStatus("Looking for LANDrop on this Wi-Fi…", false);
        String last = prefs.getString("host", null);
        String lastName = prefs.getString("hostName", null);
        background.execute(() -> {
            Found found = last == null ? null : probe(last, 1500);
            List<Found> all = found != null && (lastName == null || lastName.equals(found.name())) ? Collections.singletonList(found) : scan();
            main.post(() -> {
                finding = false;
                choose(all, lastName);
            });
        });
    }

    private void choose(List<Found> all, String lastName) {
        if (all.isEmpty()) {
            showStatus("LANDrop isn't answering on this Wi-Fi.\n\nCheck that the computer running LANDrop is on, "
                    + "and that this phone is on the same Wi-Fi.", true);
            return;
        }
        // The computer used last on the network each one serves: back on a Wi-Fi, its own computer opens.
        for (Found found : all) {
            if (found.name().equals(savedName(prefs, found.network()))) {
                open(found);
                return;
            }
        }
        for (Found found : all) {
            if (found.name().equals(lastName)) {
                open(found);
                return;
            }
        }
        if (all.size() == 1) {
            open(all.get(0));
            return;
        }
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) labels[i] = all.get(i).name() + "  ·  " + Uri.parse(all.get(i).url()).getHost();
        new AlertDialog.Builder(this)
                .setTitle("Which computer?")
                .setItems(labels, (dialog, which) -> open(all.get(which)))
                .setOnCancelListener(dialog -> showStatus("Choose the computer running LANDrop.", true))
                .show();
    }

    private void open(Found found) {
        switchSpace(prefs, found.network());
        prefs.edit().putString("host", found.url()).putString("hostName", found.name()).apply();
        host = found.url();
        status.setVisibility(View.GONE);
        String link = pendingLink != null && pendingLink.startsWith("#/") ? pendingLink : "";
        pendingLink = null;
        web.loadUrl(found.url() + "/" + link);
        checkForUpdate(found.url());
        listenInBackground();
    }

    // ---------- Notifications ----------

    /** Notifications while LANDrop is closed: Android 13 and later ask the user first, once. */
    private void listenInBackground() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            if (!prefs.getBoolean("askedNotifications", false)) {
                prefs.edit().putBoolean("askedNotifications", true).apply();
                requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);
            }
            return;
        }
        NotifyService.start(this);
    }

    // ---------- Updates ----------

    /**
     * Each computer serves the app from its own release, with its version beside it. When that is newer
     * than this app, offer it: the page inside updates with the computer, but this app itself only this way.
     */
    private void checkForUpdate(String from) {
        background.execute(() -> {
            long offered = offeredVersion(from);
            if (offered <= installedVersion() || offered == offeredVersion) return;
            main.post(() -> {
                if (isFinishing() || offered == offeredVersion) return;
                offeredVersion = offered;
                new AlertDialog.Builder(this)
                        .setTitle("Update LANDrop")
                        .setMessage("A newer version of the LANDrop app is on " + prefs.getString("hostName", "the computer") + ".")
                        .setPositiveButton("Update", (dialog, which) -> update(from))
                        .setNegativeButton("Later", null)
                        .show();
            });
        });
    }

    private static long offeredVersion(String from) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(from + VERSION_FILE).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(3000);
            if (c.getResponseCode() != 200) return -1;
            return new JSONObject(read(c.getInputStream())).optLong("versionCode", -1);
        } catch (Exception e) {
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private long installedVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return Long.MAX_VALUE;
        }
    }

    /** Downloads the computer's app into Android's installer, which then asks the user to confirm. */
    private void update(String from) {
        // Android asks once to allow LANDrop to install apps; the update carries on when the user comes back.
        if (!getPackageManager().canRequestPackageInstalls()) {
            updateFrom = from;
            Toast.makeText(this, "Allow LANDrop to install the update, then go back", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
            return;
        }
        Toast.makeText(this, "Downloading the update…", Toast.LENGTH_SHORT).show();
        background.execute(() -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(getPackageName());
            HttpURLConnection c = null;
            try {
                int id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    c = (HttpURLConnection) new URL(from + APK_FILE).openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(30000);
                    if (c.getResponseCode() != 200) throw new IllegalStateException("The computer has no app to send");
                    try (InputStream in = c.getInputStream(); OutputStream out = session.openWrite("LANDrop.apk", 0, c.getContentLengthLong())) {
                        byte[] buffer = new byte[64 * 1024];
                        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
                        session.fsync(out);
                    }
                    Intent answer = new Intent(this, InstallResult.class);
                    PendingIntent pending = PendingIntent.getBroadcast(this, 0, answer, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                    session.commit(pending.getIntentSender());
                }
            } catch (Exception e) {
                main.post(() -> Toast.makeText(this, "Couldn't download the update. Try again later.", Toast.LENGTH_LONG).show());
            } finally {
                if (c != null) c.disconnect();
            }
        });
    }

    /**
     * The installer's answer: it needs the user to confirm (shown now), or it failed; success restarts the app.
     * Not exported, so only the installer's own reply reaches it and no other app can make LANDrop open things.
     */
    public static class InstallResult extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            int result = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (result == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : legacyExtraIntent(intent);
                if (confirm != null) context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (result != PackageInstaller.STATUS_SUCCESS && result != PackageInstaller.STATUS_FAILURE_ABORTED) {
                Toast.makeText(context, "The update didn't install. Try again later.", Toast.LENGTH_LONG).show();
            }
        }

        @SuppressWarnings("deprecation")
        private static Intent legacyExtraIntent(Intent intent) {
            return intent.getParcelableExtra(Intent.EXTRA_INTENT);
        }
    }

    /** Asks every address on this phone's networks (Wi-Fi, or its own hotspot) whether LANDrop is there. */
    static List<Found> scan() {
        Set<String> targets = new LinkedHashSet<>();
        try {
            for (NetworkInterface face : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!face.isUp() || face.isLoopback()) continue;
                for (InterfaceAddress a : face.getInterfaceAddresses()) {
                    InetAddress address = a.getAddress();
                    if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) continue;
                    byte[] b = address.getAddress();
                    String prefix = (b[0] & 255) + "." + (b[1] & 255) + "." + (b[2] & 255) + ".";
                    for (int i = 1; i < 255; i++) {
                        if (i != (b[3] & 255)) targets.add("http://" + prefix + i + ":" + PORT);
                    }
                }
            }
        } catch (Exception e) {
            return Collections.emptyList();
        }
        List<Found> found = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(64);
        for (String url : targets) {
            pool.execute(() -> {
                Found f = probe(url, 800);
                if (f != null) found.add(f);
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(30, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return new ArrayList<>(found);
    }

    /** The LANDrop host at this address, if one answers in time. */
    static Found probe(String url, int timeoutMs) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url + HEALTH).openConnection();
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            if (c.getResponseCode() != 200) return null;
            JSONObject body = new JSONObject(read(c.getInputStream()));
            if (!body.optBoolean("ok") || !body.has("protocolVersion")) return null;
            return new Found(url, body.optString("host", Uri.parse(url).getHost()), body.optString("network", ""));
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static String read(InputStream in) throws Exception {
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0 && out.size() < 64 * 1024; ) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }

    // ---------- The page ----------

    private void setUpWebView() {
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(), "LANDropApp");
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, KEEP_STORAGE, Collections.singleton("*"));
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (host != null && url.startsWith(host)) return false;
                // Links in messages open in the phone's browser, not in place of LANDrop.
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (ActivityNotFoundException ignored) {
                    // Nothing on the phone opens it.
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) find();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (pickedFiles != null) pickedFiles.onReceiveValue(null);
                pickedFiles = callback;
                Intent intent = params.createIntent();
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(intent, PICK_FILES);
                } catch (ActivityNotFoundException e) {
                    pickedFiles = null;
                    callback.onReceiveValue(null);
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                boolean microphoneOnly = request.getResources().length == 1
                        && PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(request.getResources()[0]);
                if (!microphoneOnly) {
                    request.deny();
                } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(request.getResources());
                } else {
                    microphoneRequest = request;
                    requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, MICROPHONE);
                }
            }
        });

        // Saved files go to Downloads, with the phone's own progress notification.
        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, length) -> {
            String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimeType)
                    .addRequestHeader("User-Agent", userAgent)
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            getSystemService(DownloadManager.class).enqueue(request);
            Toast.makeText(this, "Saving " + name + " to Downloads", Toast.LENGTH_SHORT).show();
        });
    }

    /** What the page can ask the app. */
    private class Bridge {
        /**
         * This phone's LANDrop identity, worked out from Android's id for this app, which stays the same through
         * reinstalls and only changes on a factory reset. Shaped like the identity the page makes up in a browser.
         */
        @JavascriptInterface
        @android.annotation.SuppressLint("HardwareIds") // On purpose: it's what keeps this phone the same device.
        public String deviceKey() {
            String androidId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
            try {
                return new JSONObject()
                        .put("deviceId", sha256("landrop-device:" + androidId).substring(0, 32))
                        .put("deviceSecret", sha256("landrop-secret:" + androidId))
                        .toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        /** True once, after cleanStart forgot an older version's data, so the page tells its user. */
        @JavascriptInterface
        public boolean takeResetNote() {
            boolean note = prefs.getBoolean("resetNote", false);
            if (note) prefs.edit().remove("resetNote").apply();
            return note;
        }

        /** The page's saved data, kept by the app so it survives the computer's address changing. */
        @JavascriptInterface
        public String storage() {
            return prefs.getString("storage", "{}");
        }

        /** Kept only from the page of the computer open now: one left behind while switching Wi-Fi can't write into the new space. */
        @JavascriptInterface
        public void setStorage(String origin, String json) {
            String current = host;
            if (current != null && current.equals(origin)) prefs.edit().putString("storage", json).apply();
        }
    }

    private static String sha256(String text) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(String.format("%02x", b));
        return hex.toString();
    }

    // ---------- Results from the phone ----------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FILES || pickedFiles == null) return;
        Uri[] uris = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                uris = new Uri[clip.getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = clip.getItemAt(i).getUri();
            } else if (data.getData() != null) {
                uris = new Uri[] {data.getData()};
            }
        }
        pickedFiles.onReceiveValue(uris);
        pickedFiles = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATIONS) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) NotifyService.start(this);
            return;
        }
        if (requestCode != MICROPHONE || microphoneRequest == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) microphoneRequest.grant(microphoneRequest.getResources());
        else microphoneRequest.deny();
        microphoneRequest = null;
    }

    // ---------- Screen ----------

    private View buildStatus() {
        status = new LinearLayout(this);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setGravity(Gravity.CENTER);
        int pad = (int) (32 * getResources().getDisplayMetrics().density);
        status.setPadding(pad, pad, pad, pad);
        status.setBackgroundColor(getColor(isDark() ? android.R.color.background_dark : android.R.color.background_light));
        statusText = new TextView(this);
        statusText.setGravity(Gravity.CENTER);
        statusText.setTextSize(17);
        statusText.setTextColor(getColor(isDark() ? android.R.color.primary_text_dark : android.R.color.primary_text_light));
        retry = new Button(this);
        retry.setText("Try again");
        retry.setOnClickListener(v -> find());
        status.addView(statusText);
        status.addView(retry);
        return status;
    }

    private void showStatus(String text, boolean canRetry) {
        statusText.setText(text);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
        status.setVisibility(View.VISIBLE);
    }

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** Android draws apps under the status bar, navigation bar and keyboard; keep the page clear of them. */
    private void keepClearOfSystemBars(View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            }
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
    }

    /** Back goes back in the page first, then leaves the app. */
    private void handleBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
    }

    /** Back before Android 13, which has no back callback. */
    @Override
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        if (keyCode != android.view.KeyEvent.KEYCODE_BACK || Build.VERSION.SDK_INT >= 33) return super.onKeyDown(keyCode, event);
        goBack();
        return true;
    }

    private void goBack() {
        if (web.canGoBack()) web.goBack();
        else finish();
    }

    @Override
    protected void onDestroy() {
        background.shutdownNow();
        web.destroy();
        super.onDestroy();
    }
}
