package com.ompathstudy.app;

import android.Manifest;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Collections;
import org.json.JSONException;
import org.json.JSONObject;

/** The whole app is one screen: the website's pages, with Android's own tabs, files, sharing, printing, reminders and offline page around them. */
public class MainActivity extends ComponentActivity {
    private static final String[] TABS = {"home", "notes", "practice", "papers", "me"};
    private static final String[] PATHS = {"/", "/blog", "/practice", "/papers", "/me"};
    private static final int[] NAMES = {R.string.tab_home, R.string.tab_notes, R.string.tab_practice, R.string.tab_papers, R.string.tab_me};
    private static final int[] ICONS = {R.drawable.tab_home, R.drawable.tab_notes, R.drawable.tab_practice, R.drawable.tab_papers, R.drawable.tab_me};
    private static final String APK = "https://github.com/2023mkumbchb-source/ompathstudy-mobile/releases/latest/download/OmpathStudy.apk";

    private WebView web;
    private LinearLayout root, tabs;
    private FrameLayout stage;
    private SwipeRefreshLayout pull;
    private ProgressBar bar;
    private View offline, foot, video, saved;
    private WebChromeClient.CustomViewCallback videoDone;
    private JavaScriptReplyProxy page;
    private boolean shown, failed, full, keyboard, dark;
    private String path = "/", tab = "home", wanted = Links.SITE + "/", pendingReminder = "";
    private boolean isRoot = true;
    private ValueCallback<Uri[]> chosen;
    private Uri photo;
    private PermissionRequest micAsked;
    private ConnectivityManager.NetworkCallback network;

    private final ActivityResultLauncher<Intent> files = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (chosen == null) return;
        Uri[] picked = null;
        if (result.getResultCode() == RESULT_OK) {
            Intent data = result.getData();
            if (data != null && data.getClipData() != null) {
                picked = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < picked.length; i++) picked[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data != null && data.getData() != null) picked = new Uri[]{data.getData()};
            else if (photo != null) picked = new Uri[]{photo};
        }
        chosen.onReceiveValue(picked);
        chosen = null;
    });
    private final ActivityResultLauncher<String> notify = registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
        if (ok) Reminder.set(this, pendingReminder);
        tellReminder(!ok);
    });
    private final ActivityResultLauncher<String> microphone = registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
        if (micAsked == null) return;
        if (ok) micAsked.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); else micAsked.deny();
        micAsked = null;
    });

    @Override protected void onCreate(Bundle state) {
        SplashScreen splash = SplashScreen.installSplashScreen(this);
        super.onCreate(state);
        dark = Reminder.store(this).getBoolean("dark", false);
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, r -> dark));
        long opened = System.currentTimeMillis();
        splash.setKeepOnScreenCondition(() -> !shown && System.currentTimeMillis() - opened < 7000);
        build();
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        String start = target(getIntent());
        if (state != null) { String last = state.getString("url"); if (last != null && Links.ours(last)) start = last; }
        open(start == null ? Links.SITE + "/" : start);
        checkWebView();
        network = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(@NonNull Network n) { runOnUiThread(() -> { if (failed) web.postDelayed(MainActivity.this::again, 800); }); }
        };
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(network);
    }

    /** The pages are drawn by "Android System WebView". A phone that never updated it cannot show them, so say what to do. */
    private void checkWebView() {
        android.content.pm.PackageInfo info = WebViewCompat.getCurrentWebViewPackage(this);
        if (info == null || info.versionName == null) return;
        try { if (Integer.parseInt(info.versionName.split("\\.")[0]) >= 90) return; } catch (NumberFormatException e) { return; }
        shown = true;
        new android.app.AlertDialog.Builder(this).setTitle(R.string.old_title).setMessage(R.string.old_text)
            .setPositiveButton(R.string.update, (d, w) -> inOtherApp("market://details?id=" + info.packageName)).setNegativeButton(R.string.go_on, null).show();
    }

    // ---------------- the screen ----------------
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void build() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand));
        stage = new FrameLayout(this);
        web = new WebView(this);
        pull = new SwipeRefreshLayout(this);
        pull.setColorSchemeColors(getColor(R.color.brand));
        pull.setEnabled(false);
        pull.setOnRefreshListener(() -> { web.reload(); web.postDelayed(() -> pull.setRefreshing(false), 6000); });
        pull.addView(web, new ViewGroup.LayoutParams(-1, -1));
        stage.addView(pull, new FrameLayout.LayoutParams(-1, -1));
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
        bar.setVisibility(View.GONE);
        stage.addView(bar, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        offline = offlinePage();
        offline.setVisibility(View.GONE);
        stage.addView(offline, new FrameLayout.LayoutParams(-1, -1));
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
        tabs = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) tabs.addView(tabButton(i), new LinearLayout.LayoutParams(0, dp(60), 1));
        root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        foot = new View(this);
        root.addView(foot, new LinearLayout.LayoutParams(-1, 0));
        paint();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, all) -> {
            Insets bars = all.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()), keys = all.getInsets(WindowInsetsCompat.Type.ime());
            keyboard = all.isVisible(WindowInsetsCompat.Type.ime()) && keys.bottom > bars.bottom;
            root.setPadding(bars.left, video == null ? bars.top : 0, bars.right, 0);
            foot.getLayoutParams().height = video != null ? 0 : keyboard ? keys.bottom : bars.bottom;
            foot.requestLayout();
            showTabs();
            return WindowInsetsCompat.CONSUMED;
        });
        setUpWeb();
    }

    private View tabButton(int i) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageResource(ICONS[i]);
        box.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView name = new TextView(this);
        name.setText(NAMES[i]);
        name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        name.setPadding(0, dp(3), 0, 0);
        box.addView(name, new LinearLayout.LayoutParams(-2, -2));
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true);
        box.setBackgroundResource(ripple.resourceId);
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(getString(NAMES[i]));
        box.setOnClickListener(v -> { tab = TABS[i]; paint(); go(PATHS[i]); });
        return box;
    }

    /** Colours of the tabs, for light and dark and for the chosen tab. */
    private void paint() {
        int back = getColor(dark ? R.color.night : R.color.day), on = getColor(dark ? R.color.accent : R.color.brand), off = getColor(dark ? R.color.off_night : R.color.off_day);
        tabs.setBackgroundColor(back);
        foot.setBackgroundColor(back);
        web.setBackgroundColor(back);
        for (int i = 0; i < TABS.length; i++) {
            LinearLayout box = (LinearLayout) tabs.getChildAt(i);
            boolean chosenTab = TABS[i].equals(tab);
            ((ImageView) box.getChildAt(0)).setColorFilter(chosenTab ? on : off);
            TextView name = (TextView) box.getChildAt(1);
            name.setTextColor(chosenTab ? on : off);
            name.setTypeface(Typeface.DEFAULT, chosenTab ? Typeface.BOLD : Typeface.NORMAL);
            box.setSelected(chosenTab);
        }
    }
    private void showTabs() { tabs.setVisibility(keyboard || full || video != null ? View.GONE : View.VISIBLE); }

    private View offlinePage() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(32), 0, dp(32), 0);
        box.setBackgroundColor(getColor(R.color.night));
        box.setClickable(true);
        TextView title = new TextView(this), text = new TextView(this);
        title.setText(R.string.offline_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.SERIF, Typeface.BOLD);
        text.setText(R.string.offline_text);
        text.setTextColor(getColor(R.color.off_night));
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, dp(10), 0, dp(24));
        Button retry = new Button(this);
        retry.setText(R.string.try_again);
        retry.setAllCaps(false);
        retry.setTextSize(16);
        retry.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        retry.setTextColor(getColor(R.color.night));
        retry.setBackgroundResource(R.drawable.button);
        retry.setOnClickListener(v -> again());
        box.addView(title);
        box.addView(text);
        box.addView(retry, new LinearLayout.LayoutParams(dp(220), dp(52)));
        return box;
    }

    // ---------------- moving around ----------------
    private void open(String url) { wanted = url; page = null; failed = false; web.loadUrl(url); }
    private void again() { failed = false; web.loadUrl(wanted); }

    private void go(String to) {
        if (page != null && !failed && web.getUrl() != null && Links.ours(web.getUrl())) tell("go", "path", to);
        else open(Links.SITE + to);
    }

    private void back() {
        if (video != null) { closeVideo(); return; }
        if (failed) { if (web.canGoBack()) { failed = false; web.goBack(); } else moveTaskToBack(true); return; }
        if (page != null && path.equals("/")) { moveTaskToBack(true); return; }
        if (page != null && isRoot) { tab = "home"; paint(); go("/"); return; }
        if (web.canGoBack()) web.goBack();
        else if (!path.equals("/")) go("/");
        else moveTaskToBack(true);
    }

    /** Where a tapped link, a finished sign-in or a reminder should lead. */
    private String target(Intent intent) {
        if (intent == null) return null;
        String asked = intent.getStringExtra("path");
        if (asked != null && asked.startsWith("/") && !asked.startsWith("//")) return Links.SITE + asked;
        Uri uri = intent.getData();
        if (uri == null) return null;
        if ("ompathstudy".equals(uri.getScheme())) return Links.SITE + "/auth/callback" + (uri.getEncodedQuery() == null ? "" : "?" + uri.getEncodedQuery());
        return Links.ours(uri.toString()) ? uri.toString() : null;
    }
    @Override protected void onNewIntent(@NonNull Intent intent) { super.onNewIntent(intent); setIntent(intent); String to = target(intent); if (to != null) { tab = "home"; paint(); open(to); } }

    private void inBrowser(String url) {
        try { new CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url)); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show(); }
    }
    private void inOtherApp(String url) {
        try {
            Intent intent = url.startsWith("intent:") ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE).setComponent(null);
            intent.setSelector(null);
            startActivity(intent);
        } catch (Exception e) { Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show(); }
    }
    /** True when the address was opened somewhere else than in the page. */
    private boolean elsewhere(String url) {
        switch (Links.where(url, web.getUrl())) {
            case APP: return false;
            case BROWSER: inBrowser(url); return true;
            case OTHER_APP: inOtherApp(url); return true;
            default: return true;
        }
    }

    // ---------------- the web page ----------------
    private void setUpWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUserAgentString(s.getUserAgentString() + " OmpathApp/" + BuildConfig.VERSION_NAME);
        // the sign-in service lives on its own address and keeps the session in a cookie there
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))
            WebViewCompat.addWebMessageListener(web, "OmpathNative", Collections.singleton(Links.SITE), (view, message, origin, mainFrame, reply) -> { if (mainFrame && message.getData() != null) heard(message.getData(), reply); });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && elsewhere(r.getUrl().toString()); }
            @Override public void onPageStarted(WebView v, String url, Bitmap icon) { page = null; bar.setVisibility(shown ? View.VISIBLE : View.GONE); if (Links.ours(url)) wanted = url; }
            @Override public void onPageCommitVisible(WebView v, String url) { if (!failed) { offline.setVisibility(View.GONE); shown = true; } }
            @Override public void onPageFinished(WebView v, String url) { bar.setVisibility(View.GONE); pull.setRefreshing(false); if (!failed) offline.setVisibility(View.GONE); shown = true; CookieManager.getInstance().flush(); }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                failed = true; shown = true;
                offline.setVisibility(View.VISIBLE);
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { // the phone ran out of memory: start the page again instead of closing the app
                pull.removeView(web); web.destroy(); recreate(); return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int done) { bar.setProgress(done); if (done >= 95) bar.setVisibility(View.GONE); }
            @Override public boolean onCreateWindow(WebView v, boolean dialog, boolean tapped, Message result) {
                if (!tapped) return false;
                WebView peek = new WebView(MainActivity.this); // only to learn the address of the new window
                peek.setWebViewClient(new WebViewClient() {
                    boolean done;
                    private void take(String url) { if (done || url == null || url.startsWith("about:")) return; done = true; if (!elsewhere(url)) open(url); peek.stopLoading(); peek.post(peek::destroy); }
                    @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { take(r.getUrl().toString()); return true; }
                    @Override public void onPageStarted(WebView w, String url, Bitmap icon) { take(url); }
                });
                ((WebView.WebViewTransport) result.obj).setWebView(peek);
                result.sendToTarget();
                return true;
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> done, FileChooserParams ask) { return choose(done, ask); }
            @Override public void onPermissionRequest(PermissionRequest ask) {
                boolean wantsMic = java.util.Arrays.asList(ask.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
                if (!wantsMic || !Links.HOST.equals(ask.getOrigin().getHost())) { ask.deny(); return; }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ask.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                else { micAsked = ask; microphone.launch(Manifest.permission.RECORD_AUDIO); }
            }
            @Override public void onShowCustomView(View view, CustomViewCallback done) { video = view; videoDone = done; stage.addView(view, new FrameLayout.LayoutParams(-1, -1)); ViewCompat.requestApplyInsets(root); }
            @Override public void onHideCustomView() { if (video != null) { stage.removeView(video); video = null; videoDone = null; ViewCompat.requestApplyInsets(root); } }
            @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
        });
        web.setDownloadListener((url, agent, disposition, mime, size) -> download(url, agent, disposition, mime));
    }
    private void closeVideo() { if (videoDone != null) videoDone.onCustomViewHidden(); }

    // ---------------- messages from the page ----------------
    private void heard(String text, JavaScriptReplyProxy reply) {
        try {
            JSONObject m = new JSONObject(text);
            page = reply;
            switch (m.getString("type")) {
                case "page":
                    path = m.optString("path", "/"); full = m.optBoolean("full"); isRoot = m.optBoolean("root");
                    if (!m.optString("tab").isEmpty()) tab = m.optString("tab");
                    pull.setEnabled(m.optBoolean("pull"));
                    wanted = Links.SITE + path;
                    paint(); showTabs();
                    break;
                case "theme": dark = m.optBoolean("dark"); Reminder.store(this).edit().putBoolean("dark", dark).apply(); paint();
                    EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT, r -> dark)); break;
                case "share": share(m.optString("title"), (m.optString("text") + " " + m.optString("url")).trim()); break;
                case "print": print(web, m.optString("title", "OmpathStudy")); break;
                case "print-html": printHtml(m.optString("title", "OmpathStudy"), m.optString("html")); break;
                case "save": save(m.optString("name"), m.optString("mime"), m.optString("data")); break;
                case "reminder-ask": tellReminder(false); break;
                case "reminder-set": reminder(m.optString("time")); break;
                case "update": inBrowser(APK); break;
                case "clear": clear(); break;
                default: break;
            }
        } catch (JSONException ignored) { /* not a message for the app */ }
    }
    private void tell(String type, String key, String value) {
        if (page == null) return;
        try { page.postMessage(new JSONObject().put("type", type).put(key, value).toString()); } catch (JSONException ignored) { /* cannot happen */ }
    }

    private void tellReminder(boolean refused) {
        if (page == null) return;
        try { page.postMessage(new JSONObject().put("type", "reminder").put("time", Reminder.time(this)).put("refused", refused).toString()); } catch (JSONException ignored) { /* cannot happen */ }
    }
    private void reminder(String time) {
        if (!time.isEmpty() && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) { pendingReminder = time; notify.launch(Manifest.permission.POST_NOTIFICATIONS); return; }
        Reminder.set(this, time);
        tellReminder(false);
    }
    private void share(String title, String text) {
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text), null));
    }
    private void print(WebView from, String title) {
        String name = Links.safeName(title);
        getSystemService(PrintManager.class).print(name, from.createPrintDocumentAdapter(name), new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
    }
    private WebView printing;
    private void printHtml(String title, String html) {
        printing = new WebView(this);
        printing.setWebViewClient(new WebViewClient() { @Override public void onPageFinished(WebView v, String url) { print(v, title); } });
        printing.loadDataWithBaseURL(Links.SITE, html, "text/html", "UTF-8", null);
    }
    private void clear() {
        web.evaluateJavascript("caches.keys().then(function(k){return Promise.all(k.map(function(n){return caches.delete(n)}))})", v -> { web.clearCache(true); Toast.makeText(this, R.string.cleared, Toast.LENGTH_SHORT).show(); });
    }

    // ---------------- files ----------------
    private boolean choose(ValueCallback<Uri[]> done, WebChromeClient.FileChooserParams ask) {
        if (chosen != null) chosen.onReceiveValue(null);
        chosen = done;
        photo = null;
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        java.util.List<String> kinds = new java.util.ArrayList<>();
        boolean pictures = false;
        for (String kind : ask.getAcceptTypes()) for (String one : kind.split(",")) {
            String t = one.trim().toLowerCase(java.util.Locale.ROOT);
            if (t.startsWith(".")) t = MimeTypeMap.getSingleton().getMimeTypeFromExtension(t.substring(1));
            if (t == null || !t.contains("/")) continue;
            kinds.add(t);
            pictures |= t.startsWith("image/");
        }
        if (!kinds.isEmpty()) pick.putExtra(Intent.EXTRA_MIME_TYPES, kinds.toArray(new String[0]));
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, ask.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE);
        Intent all = Intent.createChooser(pick, getString(R.string.choose));
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if ((pictures || kinds.isEmpty()) && camera.resolveActivity(getPackageManager()) != null) {
            File dir = new File(getCacheDir(), "photos");
            if (dir.isDirectory() || dir.mkdirs()) {
                photo = FileProvider.getUriForFile(this, getPackageName() + ".files", new File(dir, "photo-" + System.currentTimeMillis() + ".jpg"));
                camera.putExtra(MediaStore.EXTRA_OUTPUT, photo).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                all.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
            }
        }
        try { files.launch(all); return true; } catch (ActivityNotFoundException e) { chosen = null; return false; }
    }

    private void download(String url, String agent, String disposition, String mime) {
        if (!url.startsWith("https://")) return;
        String name = Links.safeName(URLUtil.guessFileName(url, disposition, mime));
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url)).setMimeType(mime).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        String cookies = CookieManager.getInstance().getCookie(url);
        if (cookies != null) r.addRequestHeader("Cookie", cookies);
        r.addRequestHeader("User-Agent", agent);
        if (Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
        else r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
        try { getSystemService(DownloadManager.class).enqueue(r); Toast.makeText(this, R.string.downloading, Toast.LENGTH_SHORT).show(); }
        catch (RuntimeException e) { inBrowser(url); }
    }

    /** A file the page made itself, such as a PDF of flashcards. */
    private void save(String asked, String mime, String data) {
        String name = Links.safeName(asked);
        new Thread(() -> {
            Uri at = null;
            try {
                byte[] bytes = Base64.decode(data, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    at = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (at == null) throw new java.io.IOException("no place to save");
                    try (OutputStream o = getContentResolver().openOutputStream(at)) { if (o == null) throw new java.io.IOException("no place to save"); o.write(bytes); }
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), file = new File(dir, name);
                    try (OutputStream o = new FileOutputStream(file)) { o.write(bytes); }
                    at = FileProvider.getUriForFile(this, getPackageName() + ".files", file);
                }
            } catch (Exception e) { at = null; }
            Uri done = at;
            runOnUiThread(() -> { if (done == null) Toast.makeText(this, R.string.not_saved, Toast.LENGTH_LONG).show(); else savedBar(name, mime, done); });
        }).start();
    }
    private void savedBar(String name, String mime, Uri at) {
        if (saved != null) stage.removeView(saved);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(16), 0, dp(4), 0);
        box.setBackgroundColor(getColor(R.color.night));
        TextView text = new TextView(this), openIt = new TextView(this);
        text.setText(getString(R.string.saved, name));
        text.setTextColor(Color.WHITE);
        text.setTextSize(15);
        text.setMaxLines(2);
        openIt.setText(R.string.open);
        openIt.setTextColor(getColor(R.color.accent));
        openIt.setTextSize(16);
        openIt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        openIt.setGravity(Gravity.CENTER);
        openIt.setPadding(dp(16), 0, dp(16), 0);
        openIt.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(at, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
            catch (ActivityNotFoundException e) { Toast.makeText(this, R.string.no_app, Toast.LENGTH_LONG).show(); }
        });
        box.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(openIt, new LinearLayout.LayoutParams(-2, -1));
        saved = box;
        stage.addView(box, new FrameLayout.LayoutParams(-1, dp(60), Gravity.BOTTOM));
        box.postDelayed(() -> { if (saved == box) { stage.removeView(box); saved = null; } }, 7000);
    }

    // ---------------- life of the screen ----------------
    @Override protected void onSaveInstanceState(@NonNull Bundle state) { super.onSaveInstanceState(state); state.putString("url", wanted); }
    @Override protected void onPause() { super.onPause(); CookieManager.getInstance().flush(); web.onPause(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onDestroy() { getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network); super.onDestroy(); }
}
