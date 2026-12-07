package com.ujian.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    // === GANTI USERNAME_ANDA DENGAN USERNAME GITHUB ANDA ===
    private static final String GITHUB_CONFIG_URL =
            "https://cbt-online-7ee.pages.dev";
    private static final String APP_SECRET_KEY =
            "KUNCI_RAHASIA_SEKOLAH_2026";

    // Nilai cadangan jika HP pertama kali dibuka tanpa koneksi ke GitHub
    private static final String DEFAULT_EXAM_URL = "https://cbt.sekolahanda.sch.id";
    private static final String DEFAULT_EXAM_TOKEN = "";
    private static final String DEFAULT_EXIT_PIN = "1234";

    private static final String PREFS_NAME = "ExambroPrefs";
    private static final String KEY_EXAM_URL = "saved_exam_url";
    private static final String KEY_EXAM_TOKEN = "saved_exam_token";
    private static final String KEY_EXIT_PIN = "saved_exit_pin";

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout tokenGateLayout;
    private TextView statusText;
    private EditText inputExamToken;
    private Button btnStartExam;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Blokir screenshot, rekam layar, dan jaga layar tetap menyala
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#F8FAFC"));
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        // === BAR ATAS ===
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(Color.parseColor("#1E293B"));
        topBar.setPadding(20, 14, 20, 14);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Exambro Lite");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(null, Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));

        Button btnReload = new Button(this);
        btnReload.setText("Muat");
        btnReload.setTextSize(11);
        btnReload.setOnClickListener(v -> {
            if (webView != null && webView.getVisibility() == View.VISIBLE) {
                webView.reload();
            } else {
                fetchConfigFromGithub(true);
            }
        });

        Button btnSetUrl = new Button(this);
        btnSetUrl.setText("URL");
        btnSetUrl.setTextSize(11);
        btnSetUrl.setOnClickListener(v -> showSetUrlDialog());

        Button btnExit = new Button(this);
        btnExit.setText("Keluar");
        btnExit.setTextSize(11);
        btnExit.setOnClickListener(v -> showExitDialog());

        topBar.addView(title);
        topBar.addView(btnReload);
        topBar.addView(btnSetUrl);
        topBar.addView(btnExit);

        // === PROGRESS BAR ===
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 10
        ));

        // === LAYAR INPUT TOKEN UJIAN ===
        tokenGateLayout = new LinearLayout(this);
        tokenGateLayout.setOrientation(LinearLayout.VERTICAL);
        tokenGateLayout.setGravity(Gravity.CENTER);
        tokenGateLayout.setPadding(64, 48, 64, 48);
        tokenGateLayout.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        TextView gateTitle = new TextView(this);
        gateTitle.setText("Verifikasi Token Ujian");
        gateTitle.setTextSize(20);
        gateTitle.setTypeface(null, Typeface.BOLD);
        gateTitle.setTextColor(Color.parseColor("#0F172A"));
        gateTitle.setGravity(Gravity.CENTER);

        statusText = new TextView(this);
        statusText.setText("Mengambil pengaturan ujian...");
        statusText.setTextSize(14);
        statusText.setTextColor(Color.parseColor("#475569"));
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 16, 0, 32);

        inputExamToken = new EditText(this);
        inputExamToken.setHint("Ketik Token Ujian di sini");
        inputExamToken.setSingleLine(true);
        inputExamToken.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        inputExamToken.setGravity(Gravity.CENTER);
        inputExamToken.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        btnStartExam = new Button(this);
        btnStartExam.setText("Masuk Ujian");
        btnStartExam.setEnabled(false);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        btnParams.setMargins(0, 24, 0, 12);
        btnStartExam.setLayoutParams(btnParams);
        btnStartExam.setOnClickListener(v -> verifyTokenAndStart());

        Button btnSyncConfig = new Button(this);
        btnSyncConfig.setText("Perbarui Token & Link");
        btnSyncConfig.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        btnSyncConfig.setOnClickListener(v -> fetchConfigFromGithub(true));

        tokenGateLayout.addView(gateTitle);
        tokenGateLayout.addView(statusText);
        tokenGateLayout.addView(inputExamToken);
        tokenGateLayout.addView(btnStartExam);
        tokenGateLayout.addView(btnSyncConfig);

        // === WEBVIEW UJIAN ===
        webView = new WebView(this);
        webView.setVisibility(View.GONE);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportMultipleWindows(false);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress == 100) {
                    progressBar.setVisibility(View.GONE);
                } else {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(newProgress);
                }
            }
        });

        root.addView(topBar);
        root.addView(progressBar);
        root.addView(tokenGateLayout);
        root.addView(webView);
        setContentView(root);

        enableFullscreen();

        // Ambil config.json dari GitHub saat aplikasi dibuka
        fetchConfigFromGithub(true);

        try {
            startLockTask();
        } catch (Exception ignored) {
        }
    }

    private void fetchConfigFromGithub(boolean applyToScreen) {
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(true);
        btnStartExam.setEnabled(false);
        statusText.setText("Menyinkronkan pengaturan dari server...");

        new Thread(() -> {
            boolean synced = false;
            HttpURLConnection conn = null;
            try {
                String requestUrl = GITHUB_CONFIG_URL + "?t=" + System.currentTimeMillis();
                URL url = new URL(requestUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache");
                conn.setRequestProperty("X-Exambro-Key", APP_SECRET_KEY);

                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            sb.append(line);
                        }
                    }

                    String rawJson = sb.toString().replace("\uFEFF", "").trim();
                    JSONObject json = new JSONObject(rawJson);

                    SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();

                    if (json.has("exam_url")) {
                        String newUrl = json.optString("exam_url", "").trim();
                        if (!newUrl.isEmpty()) {
                            editor.putString(KEY_EXAM_URL, normalizeUrl(newUrl));
                        }
                    }
                    if (json.has("exam_token")) {
                        String newToken = json.optString("exam_token", "").trim();
                        editor.putString(KEY_EXAM_TOKEN, newToken);
                    }
                    if (json.has("exit_pin")) {
                        String newPin = json.optString("exit_pin", "").trim();
                        if (!newPin.isEmpty()) {
                            editor.putString(KEY_EXIT_PIN, newPin);
                        }
                    }

                    editor.apply();
                    synced = true;
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }

            final boolean isSynced = synced;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                progressBar.setIndeterminate(false);
                progressBar.setVisibility(View.GONE);
                btnStartExam.setEnabled(true);

                if (!isSynced) {
                    Toast.makeText(this, "Gagal sinkron GitHub, memakai pengaturan tersimpan", Toast.LENGTH_SHORT).show();
                }

                if (applyToScreen) {
                    String activeToken = getSavedToken();
                    if (activeToken.isEmpty()) {
                        openExamWebView();
                    } else {
                        webView.setVisibility(View.GONE);
                        tokenGateLayout.setVisibility(View.VISIBLE);
                        statusText.setText(isSynced
                                ? "Masukkan Token Ujian yang diberikan pengawas."
                                : "Mode offline: masukkan Token Ujian terakhir.");
                    }
                } else {
                    webView.loadUrl(getSavedUrl());
                }
            });
        }).start();
    }

    private void verifyTokenAndStart() {
        String entered = inputExamToken.getText().toString().trim();
        String expected = getSavedToken();

        if (expected.isEmpty() || expected.equalsIgnoreCase(entered)) {
            hideKeyboard();
            openExamWebView();
        } else {
            Toast.makeText(this, "Token ujian salah!", Toast.LENGTH_SHORT).show();
        }
    }

    private void openExamWebView() {
        tokenGateLayout.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(getSavedUrl());
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
            }
        }
    }

    private String normalizeUrl(String rawUrl) {
        String clean = rawUrl.trim();
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            if (clean.matches("^\\d+\\.\\d+\\.\\d+\\.\\d+.*")) {
                return "http://" + clean;
            }
            return "https://" + clean;
        }
        return clean;
    }

    private String getSavedUrl() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getString(KEY_EXAM_URL, DEFAULT_EXAM_URL);
    }

    private String getSavedToken() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getString(KEY_EXAM_TOKEN, DEFAULT_EXAM_TOKEN);
    }

    private String getSavedPin() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getString(KEY_EXIT_PIN, DEFAULT_EXIT_PIN);
    }

    private void saveManualUrl(String url) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_EXAM_URL, url)
                .apply();
    }

    private void showSetUrlDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 24, 48, 8);

        EditText inputPin = new EditText(this);
        inputPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        inputPin.setHint("Masukkan PIN Pengawas");

        EditText inputUrl = new EditText(this);
        inputUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        inputUrl.setHint("Alamat CBT manual (opsional)");
        inputUrl.setText(getSavedUrl());

        container.addView(inputPin);
        container.addView(inputUrl);

        new AlertDialog.Builder(this)
                .setTitle("Pengaturan Link CBT")
                .setMessage("Masukkan PIN pengawas untuk ubah manual atau sinkron config.json:")
                .setView(container)
                .setPositiveButton("Simpan Manual", (dialog, which) -> {
                    if (!getSavedPin().equals(inputPin.getText().toString().trim())) {
                        Toast.makeText(this, "PIN salah!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String newUrl = inputUrl.getText().toString().trim();
                    if (newUrl.isEmpty()) {
                        Toast.makeText(this, "Alamat URL tidak boleh kosong", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    saveManualUrl(normalizeUrl(newUrl));
                    openExamWebView();
                    Toast.makeText(this, "Link manual dibuka", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Sinkron GitHub", (dialog, which) -> {
                    if (!getSavedPin().equals(inputPin.getText().toString().trim())) {
                        Toast.makeText(this, "PIN salah!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    fetchConfigFromGithub(true);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void enableFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
            }
        } else {
            @SuppressWarnings("deprecation")
            int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableFullscreen();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null && webView.getVisibility() == View.VISIBLE && webView.canGoBack()) {
            webView.goBack();
        } else {
            Toast.makeText(this, "Gunakan tombol Keluar dan PIN pengawas", Toast.LENGTH_SHORT).show();
        }
    }

    private void showExitDialog() {
        EditText inputPin = new EditText(this);
        inputPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        inputPin.setHint("Masukkan PIN Pengawas");

        new AlertDialog.Builder(this)
                .setTitle("Keluar dari Ujian")
                .setMessage("Masukkan PIN untuk menutup Exambro Lite:")
                .setView(inputPin)
                .setPositiveButton("Keluar", (dialog, which) -> {
                    if (getSavedPin().equals(inputPin.getText().toString().trim())) {
                        try {
                            stopLockTask();
                        } catch (Exception ignored) {
                        }
                        finishAndRemoveTask();
                    } else {
                        Toast.makeText(this, "PIN salah!", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }
}
