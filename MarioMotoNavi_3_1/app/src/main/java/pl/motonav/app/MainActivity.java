/*
 * MarioMotoNavi © 2026 Mariusz Kulma. Wszelkie prawa zastrzeżone.
 */
package pl.motonav.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int LOCATION_REQUEST = 100;
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private static final String HOME = ORIGIN + "/assets/www/index.html";

    private WebView webView;
    private static class Pending {
        final String origin; final GeolocationPermissions.Callback cb;
        Pending(String o, GeolocationPermissions.Callback c) { origin = o; cb = c; }
    }
    private final List<Pending> pendingGeo = new ArrayList<>();
    private String geoNote = "brak zapytania";

    // --- głos (natywny syntezator mowy Androida) ---
    private TextToSpeech tts;
    private volatile boolean ttsReady = false, ttsFailed = false;
    private volatile String ttsPending = null;
    private volatile String ttsEngineName = "domyślny", lastTtsError = "";
    private AudioManager audio;
    private AudioFocusRequest focusReq;
    private final AudioAttributes voiceAttrs = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private boolean requesting = false;      // trwa systemowe okno z prośbą o zgodę
    private boolean dialogShown = false;     // pokazany jest nasz komunikat
    private boolean waitingSettings = false; // użytkownik poszedł do ustawień

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        setWebViewClient();
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!isOurOrigin(origin)) {
                    geoNote = "odrzucony origin " + origin;
                    callback.invoke(origin, false, false); notifyState(); return;
                }
                if (hasFine()) {
                    geoNote = "zezwolono"; callback.invoke(origin, true, false); notifyState(); return;
                }
                geoNote = "czeka na zgode";
                pendingGeo.add(new Pending(origin, callback));
                requestLocationPermission();
                notifyState();
            }
        });
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        webView.addJavascriptInterface(new TtsBridge(), "AndroidTTS");
        initTts(null);
        webView.loadUrl(HOME);
        ensureLocation(); // sprawdź i zapytaj o uprawnienia od razu po starcie
    }

    /* ---------- uprawnienia i stan GPS ---------- */

    private boolean isOurOrigin(String origin) {
        try { return "appassets.androidplatform.net".equals(Uri.parse(origin).getHost()); }
        catch (Exception e) { return false; }
    }
    private boolean hasFine() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean hasCoarse() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean gpsEnabled() {
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        return lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    private void requestLocationPermission() {
        if (requesting) return;
        requesting = true;
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_REQUEST);
    }

    /** Sprawdza zgodę i włączony GPS; w razie braków pyta lub tłumaczy, co zrobić. */
    private void ensureLocation() {
        if (!hasFine()) { requestLocationPermission(); return; }
        if (!gpsEnabled()) {
            showDialog("GPS jest wyłączony",
                    "Aby pokazać Twoją pozycję i prowadzić trasą, włącz lokalizację (GPS) w telefonie.",
                    "Włącz GPS", () -> {
                        waitingSettings = true;
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    }, "Później");
            return;
        }
        notifyJs(true);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] result) {
        super.onRequestPermissionsResult(requestCode, permissions, result);
        if (requestCode != LOCATION_REQUEST) return;
        requesting = false;
        boolean fine = hasFine();
        for (Pending p : pendingGeo) p.cb.invoke(p.origin, fine, false);
        pendingGeo.clear();
        geoNote = fine ? "zezwolono po zgodzie" : "uzytkownik odmowil";
        notifyState();
        if (fine) { ensureLocation(); return; }
        notifyJs(false);
        if (hasCoarse()) {
            showDialog("Potrzebna dokładna lokalizacja",
                    "Wybrano lokalizację przybliżoną, więc GPS nie będzie używany. W ustawieniach aplikacji włącz „Używaj dokładnej lokalizacji”.",
                    "Ustawienia", this::openAppSettings, "Później");
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            showDialog("Brak zgody na lokalizację",
                    "Bez dostępu do lokalizacji aplikacja nie pokaże Twojej pozycji ani nie poprowadzi trasą. Zezwól na lokalizację w ustawieniach aplikacji.",
                    "Ustawienia", this::openAppSettings, "Później");
        } else {
            showDialog("Brak zgody na lokalizację",
                    "Aplikacja potrzebuje dokładnej lokalizacji (GPS), żeby pokazać Twoją pozycję i prowadzić trasą.",
                    "Spróbuj ponownie", this::ensureLocation, "Później");
        }
    }

    private void openAppSettings() {
        waitingSettings = true;
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null)));
    }

    private void showDialog(String title, String message, String yes, Runnable onYes, String no) {
        if (dialogShown || isFinishing()) return;
        dialogShown = true;
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(yes, (d, w) -> onYes.run())
                .setNegativeButton(no, null)
                .setOnDismissListener(d -> dialogShown = false)
                .show();
    }

    /** Przekazuje do strony stan uprawnień (do wyświetlenia przy błędach GPS). */
    private void notifyState() {
        if (webView == null) return;
        String t = ("Android " + Build.VERSION.SDK_INT + " fine=" + hasFine() + " coarse=" + hasCoarse()
                + " gps=" + gpsEnabled() + " prompt=" + geoNote).replaceAll("[^A-Za-z0-9 =,.:/_-]", "");
        webView.evaluateJavascript("window.onLocState&&window.onLocState('" + t + "')", null);
    }

    private void notifyJs(boolean granted) {
        notifyState();
        if (webView != null)
            webView.evaluateJavascript("window.onLocPerm&&window.onLocPerm(" + granted + ")", null);
    }

    @Override protected void onResume() {
        super.onResume();
        if (waitingSettings) { waitingSettings = false; ensureLocation(); }
    }

    /* ---------- głos ---------- */

    private static final String GOOGLE_TTS = "com.google.android.tts";

    private void initTts(String engine) {
        TextToSpeech.OnInitListener listener = status -> {
            if (status != TextToSpeech.SUCCESS) {
                if (engine == null) { retryWithGoogleTts(); return; }
                ttsFail("Brak silnika mowy w telefonie – zainstaluj „Usługi mowy Google” (Text-to-speech).");
                return;
            }
            int r = tts.setLanguage(new Locale("pl", "PL"));
            if (r == TextToSpeech.LANG_NOT_SUPPORTED && engine == null) { retryWithGoogleTts(); return; }
            if (r == TextToSpeech.LANG_MISSING_DATA) {
                ttsFail("Brak polskiego głosu – pobierz go w ustawieniach syntezatora mowy.");
                try { startActivity(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)); } catch (Exception ignored) {}
                return;
            }
            if (r == TextToSpeech.LANG_NOT_SUPPORTED) {
                ttsFail("Syntezator mowy w telefonie nie obsługuje języka polskiego.");
                return;
            }
            ttsEngineName = engine != null ? engine : tts.getDefaultEngine();
            tts.setAudioAttributes(voiceAttrs);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) { abandonFocus(); }
                @Override public void onError(String id) { abandonFocus(); }
                @Override public void onError(String id, int errorCode) {
                    lastTtsError = "kod " + errorCode;
                    abandonFocus();
                    reportTts("Błąd odtwarzania głosu (" + lastTtsError + ").");
                }
            });
            ttsReady = true;
            ttsFailed = false;
            String t = ttsPending;
            if (t != null) { ttsPending = null; speakNow(t); }
        };
        tts = engine == null ? new TextToSpeech(this, listener) : new TextToSpeech(this, listener, engine);
    }

    private void retryWithGoogleTts() {
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) {}
        initTts(GOOGLE_TTS);
    }

    private void reportTts(String message) {
        runOnUiThread(() -> {
            if (webView != null)
                webView.evaluateJavascript("window.onTtsState&&window.onTtsState(" + JSONObject.quote(message) + ")", null);
        });
    }

    private void ttsFail(String message) {
        ttsFailed = true;
        reportTts(message);
    }

    private void speakNow(String text) {
        if (audio != null) {
            focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(voiceAttrs).setOnAudioFocusChangeListener(c -> {}).build();
            audio.requestAudioFocus(focusReq);
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav");
    }

    private void abandonFocus() {
        if (audio != null && focusReq != null) audio.abandonAudioFocusRequest(focusReq);
    }

    public class TtsBridge {
        @JavascriptInterface public void speak(String t) {
            if (t == null || t.isEmpty() || ttsFailed) return;
            if (!ttsReady) { ttsPending = t; return; }
            speakNow(t);
        }
        @JavascriptInterface public void stop() {
            ttsPending = null;
            if (ttsReady) tts.stop();
            abandonFocus();
        }
        @JavascriptInterface public boolean ready() { return ttsReady; }
        @JavascriptInterface public String diag() {
            int vol = -1, max = -1;
            if (audio != null) { vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC); max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC); }
            return "silnik=" + ttsEngineName + ", gotowy=" + ttsReady + ", błąd startu=" + ttsFailed
                    + ", ostatni błąd=" + (lastTtsError.isEmpty() ? "brak" : lastTtsError)
                    + ", głośność multimediów=" + vol + "/" + max;
        }
    }

    /* ---------- WebView ---------- */

    private void setWebViewClient() {
        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) { notifyState(); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !"appassets.androidplatform.net".equals(request.getUrl().getHost());
            }
        });
    }

    @Override public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (webView != null) { webView.destroy(); webView = null; }
        super.onDestroy();
    }
}
