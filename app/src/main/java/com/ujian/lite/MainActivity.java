package com.ujian.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    // === PENGATURAN UTAMA (GANTI SESUAI REPOSITORI GITHUB ANDA) ===
    private static final String GITHUB_RAW_URL =
            "https://raw.githubusercontent.com/edysuhardi88/exambro-lite/refs/heads/main/url.txt";
    private static final String FALLBACK_URL =
            "https://cbt-online-7ee.pages.dev";
    private static final String EXIT_PIN = "1234";

    private static final String PREFS_NAME = "ExambroPrefs";
    private static final String KEY_EXAM_URL = "saved_exam_url";

    private WebView webView;
    private ProgressBar progressBar;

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
        root.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));

        // Bar atas minimalis
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(Color.parseColor("#1E293B"));
        topBar.setPadding(20, 14, 20, 14);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Exambro Lite");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ));

        Button btnReload = new Button(this);
        btnReload.setText("Muat");
        btnReload.setTextSize(11);
        btnReload.setOnClickListener(v -> {
            if (webView != null) {
                webView.reload();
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

        // Garis loading halaman
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 10
        ));

        // WebView untuk memuat halaman ujian
        webView = new WebView(this);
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
        root.addView(webView);
        setContentView(root);

        enableFullscreen();

        // Ambil link terbaru dari file url.txt di GitHub saat aplikasi dibuka
        fetchExamUrlFromGithub();

        try {
            startLockTask();
        } catch (Exception ignored) {
        }
    }

    private void fetchExamUrlFromGithub() {
        progressBar.setVisibility(View.VISIBLE);
        progressBar.setIndeterminate(true);

        new Thread(() -> {
            String fetchedUrl = null;
            HttpURLConnection conn = null;
            try {
                // Parameter ?t=... mencegah cache lokal di HP
                String requestUrl = GITHUB_RAW_URL + "?t=" + System.currentTimeMillis();
                URL url = new URL(requestUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache");

                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            line = line.replace("\uFEFF", "").trim();
                            if (!line.isEmpty() && !line.startsWith("#")) {
                                fetchedUrl = normalizeUrl(line);
                                break;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }

            final boolean success = (fetchedUrl != null);
            final String targetUrl = success ? fetchedUrl : getSavedUrl();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                progressBar.setIndeterminate(false);
                if (success) {
                    saveUrl(targetUrl);
                } else {
                    Toast.makeText(this, "Memuat link tersimpan (offline/gagal sinkron)", Toast.LENGTH_SHORT).show();
                }
                webView.loadUrl(targetUrl);
            });
        }).start();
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
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return prefs.getString(KEY_EXAM_URL, FALLBACK_URL);
    }

    private void saveUrl(String url) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_EXAM_URL, url).apply();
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
                .setMessage("Masukkan PIN untuk mengganti link manual atau sinkron ulang dari GitHub:")
                .setView(container)
                .setPositiveButton("Simpan Manual", (dialog, which) -> {
                    String enteredPin = inputPin.getText().toString().trim();
                    if (!EXIT_PIN.equals(enteredPin)) {
                        Toast.makeText(this, "PIN salah!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String newUrl = inputUrl.getText().toString().trim();
                    if (newUrl.isEmpty()) {
                        Toast.makeText(this, "Alamat URL tidak boleh kosong", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String normalized = normalizeUrl(newUrl);
                    saveUrl(normalized);
                    webView.loadUrl(normalized);
                    Toast.makeText(this, "Link manual dibuka", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Sinkron GitHub", (dialog, which) -> {
                    String enteredPin = inputPin.getText().toString().trim();
                    if (!EXIT_PIN.equals(enteredPin)) {
                        Toast.makeText(this, "PIN salah!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Toast.makeText(this, "Mengambil link dari url.txt...", Toast.LENGTH_SHORT).show();
                    fetchExamUrlFromGithub();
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
        if (webView != null && webView.canGoBack()) {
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
                    String entered = inputPin.getText().toString().trim();
                    if (EXIT_PIN.equals(entered)) {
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
