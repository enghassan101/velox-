package com.hassanahmad.velox;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.location.GnssStatus;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.util.Rational;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Hosts the bundled Velox web app offline and lends it Android location, trip recording and wake lock. */
public final class MainActivity extends Activity {
    private static final String HOST = "velox.local";
    private static final int LOCATION_REQUEST = 41, RECORD_REQUEST = 42, NOTIFY_REQUEST = 43, SAVE_REQUEST = 44;
    private String pendingFile;
    private volatile String insets = "";
    private WebView web;
    private boolean webGone;
    private boolean wantPip, hudOn, lightBars;
    private volatile boolean ready;
    private String pendingOrigin;
    private GeolocationPermissions.Callback pendingCallback;
    private LocationManager locations;
    private GnssStatus.Callback gnssCallback;
    private volatile String gnssJson = null;
    private Vibrator vibrator;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        String theme = getPreferences(MODE_PRIVATE).getString("theme", "system");
        lightBars = "light".equals(theme) || ("system".equals(theme) && !night());
        web.setBackgroundColor(lightBars ? Color.WHITE : Color.BLACK);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setGeolocationEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !isLocal(request.getUrl());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String path = uri.getPath();
                if (isLocal(uri) && path != null && path.matches("/[a-zA-Z0-9_./-]+") && !path.contains("..")) {
                    try {
                        return new WebResourceResponse(mime(path), null, getAssets().open(path.substring(1)));
                    } catch (IOException ignored) { }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Missing", null, new ByteArrayInputStream(new byte[0]));
            }
            /** The system can kill the page's process to free memory. Reload it: the service has kept recording. */
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                TripService.onFix = null;
                webGone = true;
                if (view.getParent() != null) ((ViewGroup) view.getParent()).removeView(view);
                view.destroy();
                recreate();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!isLocal(Uri.parse(origin + "/"))) { callback.invoke(origin, false, false); return; }
                if (hasLocation()) { callback.invoke(origin, true, false); return; }
                pendingOrigin = origin;
                pendingCallback = callback;
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_REQUEST);
            }
        });
        locations = (LocationManager) getSystemService(LOCATION_SERVICE);
        web.addJavascriptInterface(new Bridge(), "VeloxAndroid");
        setContentView(web);
        holdFirstFrame();
        web.setHapticFeedbackEnabled(true);
        vibrator = Build.VERSION.SDK_INT >= 31
            ? ((VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
            : (Vibrator) getSystemService(VIBRATOR_SERVICE);
        // The page draws behind both bars; the navigation bar is see-through
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        // The status bar is hidden but its space stays free: it comes back on a swipe, and the camera sits there
        web.setOnApplyWindowInsetsListener((v, in) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = i.left; top = i.top; right = i.right; bottom = i.bottom;
            } else {
                left = in.getStableInsetLeft(); top = in.getStableInsetTop(); right = in.getStableInsetRight(); bottom = in.getStableInsetBottom();
            }
            float d = getResources().getDisplayMetrics().density;
            insets = Math.round(top / d) + "," + Math.round(right / d) + "," + Math.round(bottom / d) + "," + Math.round(left / d);
            web.evaluateJavascript("window.veloxInsets && veloxInsets(" + insets + ")", null);
            return in;
        });
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        applySystemBars();
        if (Build.VERSION.SDK_INT >= 33) registerBack();
        web.loadUrl("https://" + HOST + "/index.html");
    }

    /** Keeps the launch screen up until the page is ready, so its animation starts whole. */
    private void holdFirstFrame() {
        long limit = SystemClock.uptimeMillis() + 2500;
        web.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (!ready && SystemClock.uptimeMillis() < limit) return false;
                web.getViewTreeObserver().removeOnPreDrawListener(this);
                return true;
            }
        });
        if (Build.VERSION.SDK_INT >= 31) getSplashScreen().setOnExitAnimationListener(v -> v.remove());
    }

    private void registerBack() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
    }
    /** Back closes the open page or sheet first; on the drive screen it leaves the app running. */
    private void goBack() {
        web.evaluateJavascript("!!(window.veloxBack && veloxBack())", handled -> {
            if (!"true".equals(handled) && !(wantPip && enterPip())) moveTaskToBack(true);
        });
    }

    private boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (!webGone) web.evaluateJavascript("window.veloxTheme && veloxTheme()", null);
    }

    /* Picture in picture keeps the speed over other apps without a special permission. */
    private PictureInPictureParams pipParams() {
        PictureInPictureParams.Builder b = new PictureInPictureParams.Builder().setAspectRatio(new Rational(2, 1));
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(wantPip).setSeamlessResizeEnabled(false);
        return b.build();
    }
    private boolean enterPip() {
        try { return enterPictureInPictureMode(pipParams()); } catch (RuntimeException e) { return false; }
    }
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (wantPip && Build.VERSION.SDK_INT < 31) enterPip(); // newer versions enter on their own
    }
    @Override public void onPictureInPictureModeChanged(boolean on, Configuration config) {
        super.onPictureInPictureModeChanged(on, config);
        if (!webGone) web.evaluateJavascript("window.veloxPip && veloxPip(" + on + ")", null);
    }
    private void open(Intent intent) {
        try { startActivity(intent); } catch (RuntimeException e) { toast("This phone has no such settings page"); }
    }
    private void pull() { if (!webGone) web.evaluateJavascript("window.veloxPull && veloxPull()", null); }

    /** Hides the status bar. The navigation bar stays, or going home would take two swipes; only HUD hides it too. */
    private void applySystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.statusBars());
            if (hudOn) c.hide(WindowInsets.Type.navigationBars()); else c.show(WindowInsets.Type.navigationBars());
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(lightBars && !hudOn ? light : 0, light);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | (hudOn ? View.SYSTEM_UI_FLAG_HIDE_NAVIGATION : 0)
                | (lightBars && !hudOn ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0)
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applySystemBars();
    }

    /** Plays a named moment on the phone's haptic engine. Newer phones get their tuned primitives. */
    private void playHaptic(String name, float strength) {
        float s = Math.max(0.05f, Math.min(1f, strength));
        int sdk = Build.VERSION.SDK_INT;
        switch (name) {
            case "tap": feedback(HapticFeedbackConstants.CLOCK_TICK); break;
            case "select": feedback(sdk >= 34 ? HapticFeedbackConstants.SEGMENT_TICK : HapticFeedbackConstants.CLOCK_TICK); break;
            case "detent":
                if (!compose(new int[]{VibrationEffect.Composition.PRIMITIVE_TICK}, new float[]{s * 0.7f}, new int[]{0}))
                    feedback(sdk >= 34 ? HapticFeedbackConstants.SEGMENT_FREQUENT_TICK : HapticFeedbackConstants.CLOCK_TICK);
                break;
            case "hold":
                if (!compose(new int[]{lowTick()}, new float[]{s}, new int[]{0}))
                    feedback(HapticFeedbackConstants.CLOCK_TICK);
                break;
            case "on": feedback(sdk >= 34 ? HapticFeedbackConstants.TOGGLE_ON : sdk >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY); break;
            case "off": feedback(sdk >= 34 ? HapticFeedbackConstants.TOGGLE_OFF : HapticFeedbackConstants.CLOCK_TICK); break;
            case "open": feedback(sdk >= 30 ? HapticFeedbackConstants.GESTURE_START : HapticFeedbackConstants.CLOCK_TICK); break;
            case "close": feedback(sdk >= 30 ? HapticFeedbackConstants.GESTURE_END : HapticFeedbackConstants.CLOCK_TICK); break;
            case "start":
                if (!compose(new int[]{VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, VibrationEffect.Composition.PRIMITIVE_CLICK},
                        new float[]{0.5f, 1f}, new int[]{0, 40}))
                    feedback(sdk >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS);
                break;
            case "stop":
                if (!compose(new int[]{VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, thud()},
                        new float[]{0.6f, 1f}, new int[]{0, 30}))
                    feedback(HapticFeedbackConstants.LONG_PRESS);
                break;
            case "lock": feedback(sdk >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY); break;
            case "alert":
                if (!compose(new int[]{thud(), thud()}, new float[]{1f, 1f}, new int[]{0, 110}))
                    feedback(sdk >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS);
                break;
            case "error": feedback(sdk >= 30 ? HapticFeedbackConstants.REJECT : HapticFeedbackConstants.LONG_PRESS); break;
            default: feedback(HapticFeedbackConstants.CLOCK_TICK);
        }
    }
    private static int lowTick() {
        return Build.VERSION.SDK_INT >= 31 ? VibrationEffect.Composition.PRIMITIVE_LOW_TICK : VibrationEffect.Composition.PRIMITIVE_TICK;
    }
    private static int thud() {
        return Build.VERSION.SDK_INT >= 31 ? VibrationEffect.Composition.PRIMITIVE_THUD : VibrationEffect.Composition.PRIMITIVE_CLICK;
    }
    private void feedback(int constant) {
        web.performHapticFeedback(constant);
    }
    /** Plays primitives if this phone's motor supports all of them; returns false so callers can fall back. */
    private boolean compose(int[] primitives, float[] scales, int[] delays) {
        if (Build.VERSION.SDK_INT < 30 || vibrator == null || !vibrator.hasVibrator()) return false;
        if (!vibrator.areAllPrimitivesSupported(primitives)) return false;
        VibrationEffect.Composition c = VibrationEffect.startComposition();
        for (int i = 0; i < primitives.length; i++) c.addPrimitive(primitives[i], scales[i], delays[i]);
        try { vibrator.vibrate(c.compose()); } catch (RuntimeException e) { return false; }
        return true;
    }

    private static String mime(String path) {
        if (path.endsWith(".css")) return "text/css";
        if (path.endsWith(".js")) return "text/javascript";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".woff2")) return "font/woff2";
        if (path.endsWith(".json")) return "application/json";
        return "text/html";
    }
    private static boolean isLocal(Uri uri) {
        return "https".equals(uri.getScheme()) && HOST.equals(uri.getAuthority());
    }
    private boolean hasPrecise() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean hasLocation() {
        return hasPrecise()
            || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Listens to the GNSS chip so the GPS panel can show satellites. Needs precise location. */
    private void watchSatellites() {
        if (gnssCallback != null || locations == null) return;
        if (!hasPrecise()) return;
        gnssCallback = new GnssStatus.Callback() {
            @Override public void onSatelliteStatusChanged(GnssStatus status) {
                try {
                    int seen = status.getSatelliteCount(), used = 0;
                    double sum = 0;
                    JSONArray sats = new JSONArray();
                    JSONObject groups = new JSONObject();
                    for (int i = 0; i < seen; i++) {
                        boolean inFix = status.usedInFix(i);
                        double cn0 = status.getCn0DbHz(i);
                        sats.put(new JSONArray().put(cn0).put(inFix));
                        if (inFix) {
                            used++;
                            sum += cn0;
                            String key = String.valueOf(status.getConstellationType(i));
                            groups.put(key, groups.optInt(key) + 1);
                        }
                    }
                    gnssJson = new JSONObject().put("inView", seen).put("used", used)
                        .put("avg", used > 0 ? sum / used : 0).put("groups", groups).put("sats", sats).toString();
                } catch (JSONException ignored) { }
            }
            @Override public void onStopped() { gnssJson = null; }
        };
        try {
            locations.registerGnssStatusCallback(gnssCallback, new Handler(Looper.getMainLooper()));
        } catch (SecurityException e) { gnssCallback = null; }
    }
    private void stopSatellites() {
        if (gnssCallback != null && locations != null) locations.unregisterGnssStatusCallback(gnssCallback);
        gnssCallback = null;
        gnssJson = null;
    }

    private final class Bridge {
        @JavascriptInterface public void haptic(String name, float strength) {
            runOnUiThread(() -> playHaptic(name == null ? "tap" : name, strength));
        }
        @JavascriptInterface public String gnss() {
            runOnUiThread(MainActivity.this::watchSatellites);
            return gnssJson;
        }
        /** "ok", "ask" (veloxPermission follows) or "unsupported" (the page uses web location). */
        @JavascriptInterface public String startRecording(String startMs) {
            if (locations == null || !locations.getAllProviders().contains(LocationManager.GPS_PROVIDER)) return "unsupported";
            if (!hasPrecise()) {
                String[] wanted = Build.VERSION.SDK_INT >= 33
                    ? new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS}
                    : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
                runOnUiThread(() -> requestPermissions(wanted, RECORD_REQUEST));
                return "ask";
            }
            try {
                TripService.begin(MainActivity.this, Long.parseLong(startMs));
                startForegroundService(new Intent(MainActivity.this, TripService.class));
            } catch (IOException | RuntimeException e) { return "unsupported"; }
            askNotificationsOnce();
            return "ok";
        }
        @JavascriptInterface public String insets() { return insets; }
        @JavascriptInterface public void ready() { ready = true; }
        /** Screen readers explore by touch, so nothing may slide away from under them. */
        @JavascriptInterface public boolean screenReader() {
            return ((AccessibilityManager) getSystemService(ACCESSIBILITY_SERVICE)).isTouchExplorationEnabled();
        }
        @JavascriptInterface public boolean isNight() { return night(); }
        /** Remembers the choice for the next launch, and keeps swiped-in system bars readable. */
        @JavascriptInterface public void setTheme(String choice, boolean light) {
            runOnUiThread(() -> {
                getPreferences(MODE_PRIVATE).edit().putString("theme", choice).apply();
                if (webGone) return;
                web.setBackgroundColor(light ? Color.WHITE : Color.BLACK);
                lightBars = light;
                applySystemBars();
            });
        }
        @JavascriptInterface public void autoPip(boolean on) {
            runOnUiThread(() -> {
                wantPip = on;
                try { setPictureInPictureParams(pipParams()); } catch (RuntimeException ignored) { }
            });
        }
        /** Full brightness for the windshield, and one fixed direction, since a phone lying flat can't tell. */
        @JavascriptInterface public void hud(boolean on) {
            runOnUiThread(() -> {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = on ? 1f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                getWindow().setAttributes(lp);
                hudOn = on;
                applySystemBars();
                setRequestedOrientation(on ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            });
        }
        @JavascriptInterface public void setPin(String mode, String unit, double perMs, double limitMs) {
            runOnUiThread(() -> TripService.setPin(mode, unit, perMs, limitMs));
        }
        /** Whether a way of pinning the speed works now: "ok", "pip" (small window instead), "ask" (askPin opens the setting) or "unsupported". */
        @JavascriptInterface public String pinState(String mode) {
            if ("float".equals(mode)) return Settings.canDrawOverlays(MainActivity.this) ? "ok"
                : getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) ? "pip" : "ask";
            if (Build.VERSION.SDK_INT < 36) return "unsupported";
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            return nm.areNotificationsEnabled() && nm.canPostPromotedNotifications() ? "ok" : "ask";
        }
        @JavascriptInterface public void askPin(String mode) {
            runOnUiThread(() -> {
                Uri app = Uri.parse("package:" + getPackageName());
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                Intent ask = "float".equals(mode) ? new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app)
                    : new Intent(nm.areNotificationsEnabled() && Build.VERSION.SDK_INT >= 36
                        ? Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS : Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                try { startActivity(ask); }
                catch (RuntimeException e) { open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)); }
            });
        }
        @JavascriptInterface public void stopRecording() { stopService(new Intent(MainActivity.this, TripService.class)); }
        @JavascriptInterface public void clearRecording() { TripService.clear(MainActivity.this); }
        @JavascriptInterface public boolean isRecording() { return TripService.running; }
        @JavascriptInterface public String recordingStart() { return String.valueOf(TripService.startTime(MainActivity.this)); }
        @JavascriptInterface public String fixes(int from) { return TripService.from(MainActivity.this, from); }
        /** Lets the user pick where to save an exported trip. */
        @JavascriptInterface public void saveFile(String name, String text) {
            runOnUiThread(() -> {
                pendingFile = text;
                try {
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/gpx+xml").putExtra(Intent.EXTRA_TITLE, name), SAVE_REQUEST);
                } catch (RuntimeException e) { toast("No app can save files on this phone"); }
            });
        }
        @JavascriptInterface public boolean locationEnabled() {
            if (locations == null) return true;
            if (Build.VERSION.SDK_INT >= 28) return locations.isLocationEnabled();
            return locations.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        }
        @JavascriptInterface public void openLocationSettings() {
            runOnUiThread(() -> open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        }
        @JavascriptInterface public void openAppSettings() {
            runOnUiThread(() -> open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        }
        @JavascriptInterface public void keepAwake(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
    }

    /** Recording works without notifications, so ask a single time for people updating from 3.x. */
    private void askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (getPreferences(MODE_PRIVATE).getBoolean("asked-notifications", false)) return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("asked-notifications", true).apply();
        runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_REQUEST));
    }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != SAVE_REQUEST) return;
        String text = pendingFile;
        pendingFile = null;
        if (result != RESULT_OK || data == null || data.getData() == null || text == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            toast("Trip exported");
        } catch (IOException | RuntimeException e) { toast("Could not save the file"); }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == RECORD_REQUEST) {
            // Asked together with location, so don't ask again
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked-notifications", true).apply();
            web.evaluateJavascript("window.veloxPermission && veloxPermission(" + hasPrecise() + ")", null);
            return;
        }
        if (code != LOCATION_REQUEST || pendingCallback == null) return;
        pendingCallback.invoke(pendingOrigin, hasLocation(), false);
        pendingCallback = null;
        pendingOrigin = null;
    }
    @Override protected void onStart() {
        super.onStart();
        TripService.onFix = this::pull;
        TripService.refreshPin();
        pull(); // catch up on what was recorded in the background
    }
    @Override protected void onStop() {
        TripService.onFix = null;
        TripService.refreshPin();
        stopSatellites();
        super.onStop();
    }
    @Override public void onBackPressed() {
        goBack();
    }
    @Override protected void onDestroy() {
        if (!webGone) {
            web.removeJavascriptInterface("VeloxAndroid");
            web.destroy();
        }
        super.onDestroy();
    }
}
