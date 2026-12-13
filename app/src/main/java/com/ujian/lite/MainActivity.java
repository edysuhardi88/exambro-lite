package com.ujian.lite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    // === SESUAIKAN 2 BARIS INI DENGAN MILIK ANDA ===
    private static final String GITHUB_CONFIG_URL =
            "https://cbt-online-7ee.pages.dev/api/exambro-config";
    private static final String APP_SECRET_KEY =
            "KUNCI_RAHASIA_SEKOLAH_2026";

    private volatile String currentExamUrl = "";
    private volatile String lastLoadedExamUrl = "";
    private volatile String enteredToken = "";
    private volatile String customWebViewUserAgent = "";

    private final Set<String> validTokens = new HashSet<>();
    private String currentExitPin = "1234";

    private FrameLayout rootContainer;
    private ScrollView loginScreen;
    private LinearLayout examScreen;
    private FrameLayout webViewContainer;
    private WebView webView;
    private ProgressBar progressBar;
    private TextView tvHeaderTitle;
    private TextView tvWebErrorBanner;
    private EditText etToken;
    private Button btnMasuk;
    private Button btnRefresh;
    private TextView tvStatusBadge;

    private boolean isInExamMode = false;
    private boolean lockTaskStarted = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable loadTimeoutRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Blokir tangkapan layar
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#F1F5F9")));

        // Sembunyikan ActionBar bawaan & samakan warna Status Bar / Navigation Bar
        if (getActionBar() != null) {
            getActionBar().hide();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Window window = getWindow();
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.parseColor("#1E3A8A"));
            window.setNavigationBarColor(Color.parseColor("#0F172A"));
        }

        rootContainer = new FrameLayout(this);
        rootContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        rootContainer.setFitsSystemWindows(true);
        rootContainer.setBackgroundColor(Color.parseColor("#F1F5F9"));

        loginScreen = buildLoginScreen();
        examScreen = buildExamScreen();
        examScreen.setVisibility(View.GONE);

        rootContainer.addView(loginScreen);
        rootContainer.addView(examScreen);

        setContentView(rootContainer);

        // Ambil token terbaru otomatis saat aplikasi dibuka
        fetchConfigFromServer(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isInExamMode && webView != null) {
            webView.onResume();
            webView.resumeTimers();
            webView.invalidate();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && isInExamMode && webView != null) {
            webView.onResume();
            webView.resumeTimers();
            webView.invalidate();
            webView.requestLayout();
        }
    }

    private ScrollView buildLoginScreen() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.parseColor("#F1F5F9"));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        page.setGravity(Gravity.CENTER_HORIZONTAL);

        // 1. Header Biru Melengkung di Bagian Atas
        FrameLayout headerWrapper = new FrameLayout(this);
        headerWrapper.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(170)
        ));

        View headerBg = new View(this);
        headerBg.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(130)
        ));
        GradientDrawable headerGrad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#1E3A8A"), Color.parseColor("#2563EB")}
        );
        headerGrad.setCornerRadii(new float[]{0, 0, 0, 0, dp(36), dp(36), dp(36), dp(36)});
        headerBg.setBackground(headerGrad);
        headerWrapper.addView(headerBg);

        // Wadah Putih Mengambang untuk Logo Sekolah
        FrameLayout logoCard = new FrameLayout(this);
        FrameLayout.LayoutParams logoCardParams = new FrameLayout.LayoutParams(dp(96), dp(96));
        logoCardParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        logoCard.setLayoutParams(logoCardParams);
        logoCard.setPadding(dp(10), dp(10), dp(10), dp(10));

        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(Color.WHITE);
        logoBg.setCornerRadius(dp(24));
        logoBg.setStroke(dp(1), Color.parseColor("#E2E8F0"));
        logoCard.setBackground(logoBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            logoCard.setElevation(dp(8));
        }

        ImageView ivLogo = new ImageView(this);
        ivLogo.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        ivLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ivLogo.setImageResource(R.drawable.logo_sekolah);
        logoCard.addView(ivLogo);
        headerWrapper.addView(logoCard);

        page.addView(headerWrapper);

        // 2. Judul & Subjudul Aplikasi
        TextView tvTitle = new TextView(this);
        tvTitle.setText("Exambro Lite");
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setTextColor(Color.parseColor("#0F172A"));
        tvTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleParams.topMargin = dp(14);
        tvTitle.setLayoutParams(titleParams);
        page.addView(tvTitle);

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setText("Verifikasi Token Ujian");
        tvSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvSubtitle.setTextColor(Color.parseColor("#64748B"));
        tvSubtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subParams.topMargin = dp(4);
        subParams.bottomMargin = dp(22);
        tvSubtitle.setLayoutParams(subParams);
        page.addView(tvSubtitle);

        // 3. Kartu Utama Verifikasi Token
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(dp(22), 0, dp(22), dp(18));
        card.setLayoutParams(cardParams);
        card.setPadding(dp(22), dp(24), dp(22), dp(24));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(Color.WHITE);
        cardBg.setCornerRadius(dp(20));
        cardBg.setStroke(dp(1), Color.parseColor("#E2E8F0"));
        card.setBackground(cardBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(dp(4));
        }

        TextView tvLabel = new TextView(this);
        tvLabel.setText("TOKEN UJIAN");
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvLabel.setTypeface(Typeface.DEFAULT_BOLD);
        tvLabel.setTextColor(Color.parseColor("#475569"));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        labelParams.bottomMargin = dp(8);
        tvLabel.setLayoutParams(labelParams);
        card.addView(tvLabel);

        // Input Token
        etToken = new EditText(this);
        etToken.setHint("Masukkan Token Ujian");
        etToken.setHintTextColor(Color.parseColor("#94A3B8"));
        etToken.setTextColor(Color.parseColor("#0F172A"));
        etToken.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        etToken.setTypeface(Typeface.DEFAULT_BOLD);
        etToken.setGravity(Gravity.CENTER);
        etToken.setSingleLine(true);
        etToken.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        etToken.setFilters(new InputFilter[]{new InputFilter.AllCaps()});
        etToken.setPadding(dp(16), dp(14), dp(16), dp(14));

        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#F8FAFC"));
        inputBg.setCornerRadius(dp(12));
        inputBg.setStroke(dp(1), Color.parseColor("#CBD5E1"));
        etToken.setBackground(inputBg);

        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
        );
        inputParams.bottomMargin = dp(18);
        etToken.setLayoutParams(inputParams);
        card.addView(etToken);

        // Tombol Utama: MASUK UJIAN
        btnMasuk = new Button(this);
        btnMasuk.setText("MASUK UJIAN");
        btnMasuk.setAllCaps(true);
        btnMasuk.setTextColor(Color.WHITE);
        btnMasuk.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btnMasuk.setTypeface(Typeface.DEFAULT_BOLD);

        GradientDrawable primaryBtnBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8")}
        );
        primaryBtnBg.setCornerRadius(dp(12));
        btnMasuk.setBackground(primaryBtnBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            btnMasuk.setStateListAnimator(null);
            btnMasuk.setElevation(dp(2));
        }

        LinearLayout.LayoutParams btnMasukParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(50)
        );
        btnMasukParams.bottomMargin = dp(12);
        btnMasuk.setLayoutParams(btnMasukParams);
        btnMasuk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                verifyAndStartExam();
            }
        });
        card.addView(btnMasuk);

        // Tombol Sekunder: Perbarui Token & Link
        btnRefresh = new Button(this);
        btnRefresh.setText("Perbarui Token & Link");
        btnRefresh.setAllCaps(false);
        btnRefresh.setTextColor(Color.parseColor("#1D4ED8"));
        btnRefresh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btnRefresh.setTypeface(Typeface.DEFAULT_BOLD);

        GradientDrawable secondaryBtnBg = new GradientDrawable();
        secondaryBtnBg.setColor(Color.parseColor("#EFF6FF"));
        secondaryBtnBg.setCornerRadius(dp(12));
        secondaryBtnBg.setStroke(dp(1), Color.parseColor("#BFDBFE"));
        btnRefresh.setBackground(secondaryBtnBg);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            btnRefresh.setStateListAnimator(null);
        }

        LinearLayout.LayoutParams btnRefreshParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
        );
        btnRefresh.setLayoutParams(btnRefreshParams);
        btnRefresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchConfigFromServer(true);
            }
        });
        card.addView(btnRefresh);

        page.addView(card);

        // 4. Badge Status Keamanan & Sinkronisasi
        tvStatusBadge = new TextView(this);
        tvStatusBadge.setText("● Menyinkronkan token dengan server...");
        tvStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvStatusBadge.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatusBadge.setGravity(Gravity.CENTER);
        tvStatusBadge.setPadding(dp(16), dp(10), dp(16), dp(10));
        setBadgeStyle("#EFF6FF", "#BFDBFE", "#1D4ED8");

        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.setMargins(dp(22), 0, dp(22), dp(24));
        tvStatusBadge.setLayoutParams(badgeParams);
        page.addView(tvStatusBadge);

        // 5. Footer Informasi
        TextView tvFooter = new TextView(this);
        tvFooter.setText("Mode Keamanan Aktif • Screenshot & Split Screen Diblokir");
        tvFooter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvFooter.setTextColor(Color.parseColor("#94A3B8"));
        tvFooter.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        footerParams.bottomMargin = dp(24);
        tvFooter.setLayoutParams(footerParams);
        page.addView(tvFooter);

        scrollView.addView(page);
        return scrollView;
    }

    private LinearLayout buildExamScreen() {
        LinearLayout examLayout = new LinearLayout(this);
        examLayout.setOrientation(LinearLayout.VERTICAL);
        examLayout.setBackgroundColor(Color.parseColor("#0F172A"));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#1E293B"));
        topBar.setPadding(dp(14), dp(6), dp(10), dp(6));

        tvHeaderTitle = new TextView(this);
        tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
        tvHeaderTitle.setTextColor(Color.parseColor("#E2E8F0"));
        tvHeaderTitle.setTextSize(12);
        tvHeaderTitle.setSingleLine(true);
        topBar.addView(tvHeaderTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnReload = new Button(this);
        btnReload.setText("Muat Ulang");
        btnReload.setTextColor(Color.WHITE);
        btnReload.setTextSize(12);
        btnReload.setAllCaps(false);
        GradientDrawable reloadBg = new GradientDrawable();
        reloadBg.setColor(Color.parseColor("#334155"));
        reloadBg.setCornerRadius(dp(6));
        btnReload.setBackground(reloadBg);
        btnReload.setPadding(dp(10), dp(4), dp(10), dp(4));
        btnReload.setMinHeight(0);
        btnReload.setMinimumHeight(0);
        btnReload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!lastLoadedExamUrl.isEmpty()) {
                    if (tvWebErrorBanner != null) {
                        tvWebErrorBanner.setVisibility(View.GONE);
                    }
                    if (webView != null) {
                        webView.stopLoading();
                        webView.onResume();
                        webView.resumeTimers();
                        startLoadWatchdog();
                        webView.loadUrl(lastLoadedExamUrl);
                    } else {
                        createAndLoadFreshWebView(lastLoadedExamUrl);
                    }
                    Toast.makeText(MainActivity.this, "Memuat ulang halaman ujian...", Toast.LENGTH_SHORT).show();
                }
            }
        });
        LinearLayout.LayoutParams reloadParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        reloadParams.rightMargin = dp(8);
        topBar.addView(btnReload, reloadParams);

        Button btnExit = new Button(this);
        btnExit.setText("Keluar");
        btnExit.setTextColor(Color.WHITE);
        btnExit.setTextSize(12);
        btnExit.setAllCaps(false);
        GradientDrawable exitBg = new GradientDrawable();
        exitBg.setColor(Color.parseColor("#DC2626"));
        exitBg.setCornerRadius(dp(6));
        btnExit.setBackground(exitBg);
        btnExit.setPadding(dp(12), dp(4), dp(12), dp(4));
        btnExit.setMinHeight(0);
        btnExit.setMinimumHeight(0);
        btnExit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExitPinDialog();
            }
        });
        topBar.addView(btnExit);

        examLayout.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Indikator progres pemuatan halaman web CBT
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        examLayout.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        // Banner peringatan otomatis jika halaman web CBT gagal atau lambat dimuat
        tvWebErrorBanner = new TextView(this);
        tvWebErrorBanner.setBackgroundColor(Color.parseColor("#FEF2F2"));
        tvWebErrorBanner.setTextColor(Color.parseColor("#991B1B"));
        tvWebErrorBanner.setTextSize(12);
        tvWebErrorBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
        tvWebErrorBanner.setVisibility(View.GONE);
        examLayout.addView(tvWebErrorBanner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Wadah WebView
        webViewContainer = new FrameLayout(this);
        webViewContainer.setBackgroundColor(Color.parseColor("#F1F5F9"));
        examLayout.addView(webViewContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return examLayout;
    }

    private String appendQueryParam(String rawUrl, String key, String encodedValue) {
        String baseUrl = rawUrl;
        String fragment = "";
        int hashIdx = rawUrl.indexOf('#');
        if (hashIdx != -1) {
            baseUrl = rawUrl.substring(0, hashIdx);
            fragment = rawUrl.substring(hashIdx);
        }
        baseUrl = baseUrl.replaceAll("([?&])" + key + "=[^&]*&?", "$1");
        if (baseUrl.endsWith("?") || baseUrl.endsWith("&")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String sep = baseUrl.contains("?") ? "&" : "?";
        return baseUrl + sep + key + "=" + encodedValue + fragment;
    }

    private void startLoadWatchdog() {
        cancelLoadWatchdog();
        loadTimeoutRunnable = new Runnable() {
            @Override
            public void run() {
                if (isInExamMode && progressBar != null && progressBar.getVisibility() == View.VISIBLE) {
                    showWebBanner("Pemuatan tertahan (" + tvHeaderTitle.getText() + "). Periksa koneksi internet lalu tekan Muat Ulang.");
                }
            }
        };
        mainHandler.postDelayed(loadTimeoutRunnable, 20000);
    }

    private void cancelLoadWatchdog() {
        if (loadTimeoutRunnable != null) {
            mainHandler.removeCallbacks(loadTimeoutRunnable);
            loadTimeoutRunnable = null;
        }
    }

    private void destroyCurrentWebView() {
        cancelLoadWatchdog();
        if (webView != null) {
            try {
                webView.stopLoading();
                webView.loadUrl("about:blank");
                webView.setWebChromeClient(null);
                webView.setWebViewClient(null);
                webViewContainer.removeView(webView);
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
    }

    private WebResourceResponse fetchMainHtmlForWebView(String targetUrl) {
        String ua = customWebViewUserAgent;
        String tokenSnapshot = enteredToken;

        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(targetUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setUseCaches(false);
                if (ua != null && !ua.isEmpty()) {
                    conn.setRequestProperty("User-Agent", ua);
                }
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                conn.setRequestProperty("Cache-Control", "no-cache");

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    String cookies = CookieManager.getInstance().getCookie(targetUrl);
                    if (cookies != null && !cookies.isEmpty()) {
                        conn.setRequestProperty("Cookie", cookies);
                    }
                }

                int code = conn.getResponseCode();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    Map<String, List<String>> headerFields = conn.getHeaderFields();
                    if (headerFields != null) {
                        List<String> setCookies = headerFields.get("Set-Cookie");
                        if (setCookies == null) {
                            setCookies = headerFields.get("set-cookie");
                        }
                        if (setCookies != null) {
                            for (String c : setCookies) {
                                CookieManager.getInstance().setCookie(targetUrl, c);
                            }
                            CookieManager.getInstance().flush();
                        }
                    }
                }

                InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
                if (is == null) {
                    continue;
                }

                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = is.read(chunk)) != -1) {
                    buffer.write(chunk, 0, n);
                }
                is.close();

                String html = buffer.toString("UTF-8");

                // Sisipkan token langsung di <head> agar terbaca 0 ms tanpa menunggu onPageFinished
                if (tokenSnapshot != null && !tokenSnapshot.isEmpty()) {
                    String quoted = JSONObject.quote(tokenSnapshot);
                    String earlyScript = "<script>window.EXAMBRO_TOKEN=" + quoted +
                            ";try{sessionStorage.setItem('exambro_token'," + quoted +
                            ");localStorage.setItem('exambro_token'," + quoted + ");}catch(e){}</script>";
                    int headIdx = html.toLowerCase().indexOf("<head>");
                    if (headIdx != -1) {
                        html = html.substring(0, headIdx + 6) + earlyScript + html.substring(headIdx + 6);
                    } else {
                        html = earlyScript + html;
                    }
                }

                Map<String, String> respHeaders = new HashMap<>();
                respHeaders.put("Cache-Control", "no-store");

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    return new WebResourceResponse(
                            "text/html",
                            "UTF-8",
                            code,
                            "OK",
                            respHeaders,
                            new ByteArrayInputStream(html.getBytes("UTF-8"))
                    );
                } else {
                    return new WebResourceResponse(
                            "text/html",
                            "UTF-8",
                            new ByteArrayInputStream(html.getBytes("UTF-8"))
                    );
                }
            } catch (final Exception e) {
                if (attempt == 2) {
                    String errHtml = "<!DOCTYPE html><html><head><meta charset='UTF-8'>" +
                            "<meta name='viewport' content='width=device-width,initial-scale=1.0'></head>" +
                            "<body style='margin:0;font-family:sans-serif;background:#f1f5f9;display:flex;align-items:center;justify-content:center;min-height:100vh;padding:20px;box-sizing:border-box;'>" +
                            "<div style='background:#fff;max-width:400px;width:100%;padding:24px;border-radius:16px;box-shadow:0 4px 16px rgba(0,0,0,.08);text-align:center;'>" +
                            "<div style='color:#dc2626;font-weight:700;font-size:15px;margin-bottom:8px;'>Koneksi ke Server CBT Tertahan</div>" +
                            "<p style='color:#475569;font-size:13px;line-height:1.5;margin:0 0 16px;'>" +
                            String.valueOf(e.getMessage()).replace("<", "&lt;") + "</p>" +
                            "<button onclick='location.reload()' style='background:#2563eb;color:#fff;border:none;padding:12px 20px;border-radius:10px;font-weight:700;font-size:14px;width:100%;'>Muat Ulang Sekarang</button>" +
                            "</div></body></html>";
                    try {
                        return new WebResourceResponse(
                                "text/html",
                                "UTF-8",
                                new ByteArrayInputStream(errHtml.getBytes("UTF-8"))
                        );
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
        return null;
    }

    private void createAndLoadFreshWebView(String urlToLoad) {
        destroyCurrentWebView();

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#F1F5F9"));
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        String defaultUA = settings.getUserAgentString();
        customWebViewUserAgent = defaultUA + " ExambroLite/" + APP_SECRET_KEY;
        settings.setUserAgentString(customWebViewUserAgent);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar != null) {
                    if (newProgress < 100) {
                        progressBar.setVisibility(View.VISIBLE);
                        progressBar.setProgress(newProgress);
                        if (tvHeaderTitle != null) {
                            tvHeaderTitle.setText("Memuat " + newProgress + "%...");
                        }
                    } else {
                        progressBar.setVisibility(View.GONE);
                        cancelLoadWatchdog();
                        if (tvHeaderTitle != null) {
                            tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
                        }
                    }
                }
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    showWebBanner("Error Skrip CBT: " + consoleMessage.message());
                }
                return super.onConsoleMessage(consoleMessage);
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && request != null && request.isForMainFrame()) {
                    Uri reqUri = request.getUrl();
                    if (reqUri != null && "GET".equalsIgnoreCase(request.getMethod())) {
                        String scheme = reqUri.getScheme();
                        if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                            return fetchMainHtmlForWebView(reqUri.toString());
                        }
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onLoadResource(WebView view, String url) {
                super.onLoadResource(view, url);
                if (progressBar != null && progressBar.getVisibility() == View.VISIBLE && tvHeaderTitle != null && url != null) {
                    try {
                        String host = Uri.parse(url).getHost();
                        if (host != null && !host.isEmpty()) {
                            tvHeaderTitle.setText("Memuat " + progressBar.getProgress() + "% (" + host + ")");
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                super.onPageCommitVisible(view, url);
                injectAutoFillToken(view);
                view.invalidate();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                cancelLoadWatchdog();
                if (progressBar != null) {
                    progressBar.setVisibility(View.GONE);
                }
                if (tvWebErrorBanner != null) {
                    tvWebErrorBanner.setVisibility(View.GONE);
                }
                if (tvHeaderTitle != null) {
                    tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
                }
                injectAutoFillToken(view);
                view.invalidate();
                activateScreenPinningOnce();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && request.isForMainFrame()) {
                    cancelLoadWatchdog();
                    if (progressBar != null) {
                        progressBar.setVisibility(View.GONE);
                    }
                    showWebBanner("Gagal memuat halaman (" + error.getErrorCode() + "): " + error.getDescription());
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                super.onReceivedHttpError(view, request, errorResponse);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && request.isForMainFrame()) {
                    cancelLoadWatchdog();
                    showWebBanner("Server CBT merespons HTTP " + errorResponse.getStatusCode());
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                cancelLoadWatchdog();
                showWebBanner("Koneksi aman SSL gagal diverifikasi. Periksa tanggal & jam di HP.");
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (isInExamMode && !lastLoadedExamUrl.isEmpty()) {
                    webViewContainer.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isInExamMode) {
                                createAndLoadFreshWebView(lastLoadedExamUrl);
                            }
                        }
                    });
                }
                return true;
            }
        });

        webViewContainer.addView(webView);
        startLoadWatchdog();
        webView.loadUrl(urlToLoad);

        webViewContainer.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isInExamMode) {
                    activateScreenPinningOnce();
                }
            }
        }, 2500);
    }

    private void showWebBanner(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (tvWebErrorBanner != null) {
                    tvWebErrorBanner.setText(message);
                    tvWebErrorBanner.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    private void activateScreenPinningOnce() {
        if (lockTaskStarted) {
            return;
        }
        lockTaskStarted = true;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                startLockTask();
            }
        } catch (Exception ignored) {
        }
    }

    private void hideSoftKeyboard() {
        try {
            etToken.clearFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getWindow().getDecorView() != null) {
                imm.hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    private void setBadgeStyle(String bgHex, String strokeHex, String textHex) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(bgHex));
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), Color.parseColor(strokeHex));
        tvStatusBadge.setBackground(bg);
        tvStatusBadge.setTextColor(Color.parseColor(textHex));
    }

    private void fetchConfigFromServer(final boolean showToast) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                btnRefresh.setEnabled(false);
                btnRefresh.setText("Menyinkronkan...");
                tvStatusBadge.setText("● Mengambil token terbaru dari server...");
                setBadgeStyle("#EFF6FF", "#BFDBFE", "#1D4ED8");
            }
        });

        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    String urlNoCache = GITHUB_CONFIG_URL + "?t=" + System.currentTimeMillis();
                    URL url = new URL(urlNoCache);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(15000);
                    conn.setUseCaches(false);
                    conn.setRequestProperty("Cache-Control", "no-cache");
                    conn.setRequestProperty("X-Exambro-Key", APP_SECRET_KEY);

                    final int statusCode = conn.getResponseCode();
                    if (statusCode != 200) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                btnRefresh.setEnabled(true);
                                btnRefresh.setText("Perbarui Token & Link");
                                tvStatusBadge.setText("● Gagal sinkronisasi (HTTP " + statusCode + ")");
                                setBadgeStyle("#FEF2F2", "#FECACA", "#DC2626");
                                if (showToast) {
                                    Toast.makeText(MainActivity.this,
                                            "Gagal mengambil token! Kode HTTP: " + statusCode,
                                            Toast.LENGTH_LONG).show();
                                }
                            }
                        });
                        return;
                    }

                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), "UTF-8")
                    );
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                    reader.close();

                    JSONObject json = new JSONObject(sb.toString());
                    final String examUrl = json.optString("exam_url", "").trim();
                    final String exitPin = json.optString("exit_pin", "1234").trim();

                    final Set<String> fetchedTokens = new HashSet<>();
                    JSONArray tokensArr = json.optJSONArray("exam_tokens");
                    if (tokensArr != null) {
                        for (int i = 0; i < tokensArr.length(); i++) {
                            String t = tokensArr.optString(i, "").trim().toUpperCase();
                            if (!t.isEmpty()) {
                                fetchedTokens.add(t);
                            }
                        }
                    } else {
                        String singleToken = json.optString("exam_token", "").trim().toUpperCase();
                        if (!singleToken.isEmpty()) {
                            fetchedTokens.add(singleToken);
                        }
                    }

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            currentExamUrl = examUrl;
                            validTokens.clear();
                            validTokens.addAll(fetchedTokens);
                            currentExitPin = exitPin.isEmpty() ? "1234" : exitPin;

                            btnRefresh.setEnabled(true);
                            btnRefresh.setText("Perbarui Token & Link");
                            tvStatusBadge.setText("● Terhubung ke Server • " + validTokens.size() + " Token Aktif");
                            setBadgeStyle("#ECFDF5", "#A7F3D0", "#047857");
                            if (showToast) {
                                Toast.makeText(MainActivity.this,
                                        "Berhasil sinkronisasi (" + validTokens.size() + " token aktif)",
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            btnRefresh.setEnabled(true);
                            btnRefresh.setText("Perbarui Token & Link");
                            tvStatusBadge.setText("● Koneksi gagal, periksa internet");
                            setBadgeStyle("#FEF2F2", "#FECACA", "#DC2626");
                            if (showToast) {
                                Toast.makeText(MainActivity.this,
                                        "Error jaringan: " + e.getMessage(),
                                        Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }
        }).start();
    }

    private void verifyAndStartExam() {
        String input = etToken.getText().toString().trim().toUpperCase();

        if (currentExamUrl.isEmpty() || validTokens.isEmpty()) {
            Toast.makeText(this, "Token belum tersinkron. Tekan Perbarui Token & Link.", Toast.LENGTH_LONG).show();
            return;
        }

        if (input.isEmpty()) {
            Toast.makeText(this, "Masukkan token ujian terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!validTokens.contains(input)) {
            Toast.makeText(this, "Token salah atau sudah kedaluwarsa!", Toast.LENGTH_SHORT).show();
            return;
        }

        enteredToken = input;
        isInExamMode = true;
        lockTaskStarted = false;

        hideSoftKeyboard();

        loginScreen.setVisibility(View.GONE);
        examScreen.setVisibility(View.VISIBLE);
        if (tvWebErrorBanner != null) {
            tvWebErrorBanner.setVisibility(View.GONE);
        }

        lastLoadedExamUrl = appendQueryParam(currentExamUrl, "exambro_token", Uri.encode(enteredToken));

        webViewContainer.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isInExamMode) {
                    createAndLoadFreshWebView(lastLoadedExamUrl);
                }
            }
        }, 200);
    }

    private void showExitPinDialog() {
        final EditText pinInput = new EditText(this);
        pinInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pinInput.setHint("Masukkan PIN Pengawas");
        pinInput.setGravity(Gravity.CENTER);

        new AlertDialog.Builder(this)
                .setTitle("Keluar dari Ujian")
                .setMessage("Masukkan PIN pengawas untuk menutup halaman ujian:")
                .setView(pinInput)
                .setPositiveButton("Keluar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String enteredPin = pinInput.getText().toString().trim();
                        if (enteredPin.equals(currentExitPin)) {
                            isInExamMode = false;
                            lockTaskStarted = false;
                            destroyCurrentWebView();
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                    stopLockTask();
                                }
                            } catch (Exception ignored) {
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                finishAndRemoveTask();
                            } else {
                                finish();
                            }
                        } else {
                            Toast.makeText(MainActivity.this, "PIN salah!", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (isInExamMode) {
            if (webView != null && webView.canGoBack()) {
                webView.goBack();
            } else {
                showExitPinDialog();
            }
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        destroyCurrentWebView();
        super.onDestroy();
    }

    private void injectAutoFillToken(WebView view) {
        if (enteredToken == null || enteredToken.isEmpty()) {
            return;
        }

        String quotedToken = JSONObject.quote(enteredToken);
        String js =
                "(function(tok){" +
                "  if(!tok) return;" +
                "  try {" +
                "    if(navigator.serviceWorker && navigator.serviceWorker.getRegistrations){" +
                "      navigator.serviceWorker.getRegistrations().then(function(regs){" +
                "        for(var r = 0; r < regs.length; r++){ regs[r].unregister(); }" +
                "      });" +
                "    }" +
                "  } catch(e) {}" +
                "  window.EXAMBRO_TOKEN = tok;" +
                "  try { sessionStorage.setItem('exambro_token', tok); localStorage.setItem('exambro_token', tok); } catch(e) {}" +
                "  function isTokenField(el){" +
                "    var meta = ((el.id || '') + ' ' + (el.name || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('aria-label') || '')).toLowerCase();" +
                "    if(meta.indexOf('token') !== -1 || meta.indexOf('kode') !== -1) return true;" +
                "    if(el.id){" +
                "      var lbl = document.querySelector('label[for=\"' + el.id.replace(/\"/g, '') + '\"]');" +
                "      if(lbl && /token|kode/i.test(lbl.textContent || '')) return true;" +
                "    }" +
                "    var wrap = el.closest('label, .form-group, .input-group, div');" +
                "    if(wrap && wrap.querySelectorAll('input:not([type=\"hidden\"])').length === 1){" +
                "      var txt = (wrap.innerText || '').slice(0, 120).toLowerCase();" +
                "      if(txt.indexOf('token') !== -1 || txt.indexOf('kode') !== -1) return true;" +
                "    }" +
                "    return false;" +
                "  }" +
                "  function renderTokenText(el, val){" +
                "    el.readOnly = true;" +
                "    el.style.display = 'none';" +
                "    var badge = el.parentNode && el.parentNode.querySelector('.exambro-token-text');" +
                "    if(!badge){" +
                "      badge = document.createElement('div');" +
                "      badge.className = 'exambro-token-text';" +
                "      badge.style.cssText = 'padding:10px 14px;border-radius:8px;background:#f0fdf4;border:1px solid #bbf7d0;color:#166534;font-weight:700;font-size:15px;letter-spacing:1px;display:flex;align-items:center;justify-content:space-between;margin-top:4px;';" +
                "      el.parentNode.insertBefore(badge, el.nextSibling);" +
                "    }" +
                "    badge.innerHTML = '<span>' + val + '</span><span style=\"font-size:11px;font-weight:600;background:#dcfce7;padding:2px 8px;border-radius:999px;\">Terisi Otomatis</span>';" +
                "  }" +
                "  function fillToken(){" +
                "    var inputs = document.querySelectorAll('input:not([type=\"hidden\"]):not([type=\"submit\"]):not([type=\"button\"]):not([type=\"checkbox\"]):not([type=\"radio\"])');" +
                "    var desc = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');" +
                "    var setter = desc && desc.set;" +
                "    for(var i = 0; i < inputs.length; i++){" +
                "      var el = inputs[i];" +
                "      if(isTokenField(el)){" +
                "        if(el.value !== tok){" +
                "          if(setter){ setter.call(el, tok); } else { el.value = tok; }" +
                "          el.dispatchEvent(new Event('input', { bubbles: true }));" +
                "          el.dispatchEvent(new Event('change', { bubbles: true }));" +
                "        }" +
                "        renderTokenText(el, tok);" +
                "      }" +
                "    }" +
                "  }" +
                "  fillToken();" +
                "  var tries = 0;" +
                "  clearInterval(window._exambroTimer);" +
                "  window._exambroTimer = setInterval(function(){" +
                "    fillToken();" +
                "    if(++tries >= 15) clearInterval(window._exambroTimer);" +
                "  }, 400);" +
                "  if(!window._exambroObserver && document.body){" +
                "    window._exambroObserver = new MutationObserver(fillToken);" +
                "    window._exambroObserver.observe(document.body, { childList: true, subtree: true });" +
                "  }" +
                "})(" + quotedToken + ");";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            view.evaluateJavascript(js, null);
        } else {
            view.loadUrl("javascript:" + js);
        }
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        );
    }
}
