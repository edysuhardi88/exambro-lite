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
import android.webkit.CookieManager;
import android.webkit.JsResult;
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
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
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
    private volatile String cachedExamHtml = "";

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
    private int loadRequestSeq = 0;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Blokir tangkapan layar
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#F1F5F9")));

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

        // 1. Header Biru Melengkung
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

        // 2. Judul & Subjudul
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

        // 3. Kartu Verifikasi Token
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

        // 4. Badge Status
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

        // 5. Footer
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
                    Toast.makeText(MainActivity.this, "Memuat ulang halaman ujian...", Toast.LENGTH_SHORT).show();
                    loadExamPageViaBackgroundThread(true);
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

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        examLayout.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        tvWebErrorBanner = new TextView(this);
        tvWebErrorBanner.setBackgroundColor(Color.parseColor("#FEF2F2"));
        tvWebErrorBanner.setTextColor(Color.parseColor("#991B1B"));
        tvWebErrorBanner.setTextSize(12);
        tvWebErrorBanner.setPadding(dp(12), dp(8), dp(12), dp(8));
        tvWebErrorBanner.setVisibility(View.GONE);
        examLayout.addView(tvWebErrorBanner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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

    private void ensureWebViewCreated() {
        if (webView != null) {
            return;
        }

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
                    } else {
                        progressBar.setVisibility(View.GONE);
                        if (tvHeaderTitle != null) {
                            tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
                        }
                    }
                }
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
                if (isFinishing()) {
                    result.cancel();
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Informasi Ujian")
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                result.confirm();
                            }
                        })
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
                if (isFinishing()) {
                    result.cancel();
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Konfirmasi")
                        .setMessage(message)
                        .setCancelable(false)
                        .setPositiveButton("Ya", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                result.confirm();
                            }
                        })
                        .setNegativeButton("Batal", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                result.cancel();
                            }
                        })
                        .show();
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (progressBar != null) {
                    progressBar.setVisibility(View.GONE);
                }
                if (tvHeaderTitle != null) {
                    tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
                }
                injectExambroHelpers(view);
                view.invalidate();
                activateScreenPinningOnce();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && request.isForMainFrame()) {
                    showWebBanner("Gagal memuat halaman (" + error.getErrorCode() + "): " + error.getDescription());
                }
            }

            @Override
            public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                showWebBanner("Koneksi aman SSL gagal diverifikasi. Periksa tanggal & jam di HP.");
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                destroyCurrentWebView();
                if (isInExamMode && !lastLoadedExamUrl.isEmpty()) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isInExamMode) {
                                loadExamPageViaBackgroundThread(false);
                            }
                        }
                    });
                }
                return true;
            }
        });

        webViewContainer.addView(webView);
    }

    private void destroyCurrentWebView() {
        if (webView != null) {
            try {
                webView.stopLoading();
                webView.setWebChromeClient(null);
                webView.setWebViewClient(null);
                webViewContainer.removeView(webView);
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
    }

    private String buildEarlyBootScript() {
        String quoted = JSONObject.quote(enteredToken == null ? "" : enteredToken);
        return "<script>" +
                "window.EXAMBRO_TOKEN=" + quoted + ";" +
                "try{sessionStorage.setItem('exambro_token'," + quoted + ");localStorage.setItem('exambro_token'," + quoted + ");}catch(e){}" +
                "</script>";
    }

    private void loadExamPageViaBackgroundThread(final boolean forceRefreshFromServer) {
        ensureWebViewCreated();
        final int currentSeq = ++loadRequestSeq;
        final String targetUrl = lastLoadedExamUrl;

        if (progressBar != null) {
            progressBar.setVisibility(View.VISIBLE);
            progressBar.setProgress(25);
        }
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText("Memuat halaman ujian...");
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                String htmlResult = (!forceRefreshFromServer && !cachedExamHtml.isEmpty()) ? cachedExamHtml : null;
                String errorMsg = null;

                if (htmlResult == null) {
                    HttpURLConnection conn = null;
                    try {
                        URL url = new URL(targetUrl);
                        conn = (HttpURLConnection) url.openConnection();
                        conn.setRequestMethod("GET");
                        conn.setInstanceFollowRedirects(true);
                        conn.setConnectTimeout(7000);
                        conn.setReadTimeout(7000);
                        conn.setUseCaches(false);
                        if (customWebViewUserAgent != null && !customWebViewUserAgent.isEmpty()) {
                            conn.setRequestProperty("User-Agent", customWebViewUserAgent);
                        }
                        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");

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
                        if (is != null) {
                            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                            byte[] chunk = new byte[4096];
                            int n;
                            while ((n = is.read(chunk)) != -1) {
                                buffer.write(chunk, 0, n);
                            }
                            is.close();
                            String downloaded = buffer.toString("UTF-8");
                            if (downloaded != null && downloaded.length() > 100) {
                                htmlResult = downloaded;
                                cachedExamHtml = downloaded;
                            }
                        }
                    } catch (Exception e) {
                        errorMsg = e.getMessage();
                        if (!cachedExamHtml.isEmpty()) {
                            htmlResult = cachedExamHtml;
                        }
                    } finally {
                        if (conn != null) {
                            conn.disconnect();
                        }
                    }
                }

                final String finalRawHtml = htmlResult;
                final String finalErr = errorMsg;

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isInExamMode || currentSeq != loadRequestSeq) {
                            return;
                        }
                        ensureWebViewCreated();
                        if (finalRawHtml != null) {
                            String boot = buildEarlyBootScript();
                            String injectedHtml;
                            int headIdx = finalRawHtml.toLowerCase().indexOf("<head>");
                            if (headIdx != -1) {
                                injectedHtml = finalRawHtml.substring(0, headIdx + 6) + boot + finalRawHtml.substring(headIdx + 6);
                            } else {
                                injectedHtml = boot + finalRawHtml;
                            }

                            if (progressBar != null) {
                                progressBar.setProgress(75);
                            }
                            webView.stopLoading();
                            webView.loadDataWithBaseURL(
                                    targetUrl,
                                    injectedHtml,
                                    "text/html",
                                    "UTF-8",
                                    targetUrl
                            );
                        } else {
                            if (progressBar != null) {
                                progressBar.setVisibility(View.GONE);
                            }
                            if (tvHeaderTitle != null) {
                                tvHeaderTitle.setText("Exambro Lite • Mode Ujian");
                            }
                            showWebBanner("Gagal mengunduh halaman ujian (" + (finalErr != null ? finalErr : "timeout") + "). Periksa koneksi lalu tekan Muat Ulang.");
                        }
                    }
                });
            }
        }).start();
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
        loadExamPageViaBackgroundThread(false);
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

    private void injectExambroHelpers(WebView view) {
        String quotedToken = JSONObject.quote(enteredToken == null ? "" : enteredToken);
        String js =
                "(function(tok){" +
                "  window.EXAMBRO_TOKEN = tok;" +
                "  try { sessionStorage.setItem('exambro_token', tok); localStorage.setItem('exambro_token', tok); } catch(e) {}" +
                "  function fillTokenClean(){" +
                "    if(!tok) return;" +
                "    var inputs = document.querySelectorAll('input:not([type=\"hidden\"]):not([type=\"submit\"]):not([type=\"button\"])');" +
                "    var desc = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');" +
                "    var setter = desc && desc.set;" +
                "    for(var i = 0; i < inputs.length; i++){" +
                "      var el = inputs[i];" +
                "      var meta = ((el.id || '') + ' ' + (el.name || '') + ' ' + (el.placeholder || '')).toLowerCase();" +
                "      if(meta.indexOf('token') !== -1){" +
                "        if(el.value !== tok){" +
                "          if(setter){ setter.call(el, tok); } else { el.value = tok; }" +
                "          el.dispatchEvent(new Event('input', { bubbles: true }));" +
                "          el.dispatchEvent(new Event('change', { bubbles: true }));" +
                "        }" +
                "        el.readOnly = true;" +
                "      }" +
                "    }" +
                "  }" +
                "  function openCustomSelect(targetSel){" +
                "    if(!targetSel || targetSel.disabled || targetSel.options.length <= 1) return;" +
                "    targetSel.blur();" +
                "    var oldModal = document.getElementById('exambro-select-modal');" +
                "    if(oldModal) oldModal.remove();" +
                "    var overlay = document.createElement('div');" +
                "    overlay.id = 'exambro-select-modal';" +
                "    overlay.style.cssText = 'position:fixed;inset:0;background:rgba(15,23,42,0.55);z-index:99999;display:flex;align-items:center;justify-content:center;padding:16px;';" +
                "    var box = document.createElement('div');" +
                "    box.style.cssText = 'background:#fff;width:100%;max-width:380px;max-height:75vh;overflow-y:auto;border-radius:16px;padding:12px;box-shadow:0 12px 32px rgba(0,0,0,0.2);';" +
                "    for(var j = 0; j < targetSel.options.length; j++){" +
                "      (function(opt){" +
                "        var item = document.createElement('button');" +
                "        item.type = 'button';" +
                "        item.textContent = opt.text;" +
                "        var active = (opt.value === targetSel.value);" +
                "        item.style.cssText = 'display:block;width:100%;text-align:left;padding:12px 14px;margin:4px 0;border-radius:10px;border:1px solid ' + (active ? '#2563eb' : '#e2e8f0') + ';background:' + (active ? '#eff6ff' : '#fff') + ';color:#0f172a;font-size:14px;font-weight:' + (active ? '700' : '500') + ';';" +
                "        item.onclick = function(){" +
                "          targetSel.value = opt.value;" +
                "          targetSel.dispatchEvent(new Event('change', { bubbles: true }));" +
                "          overlay.remove();" +
                "        };" +
                "        box.appendChild(item);" +
                "      })(targetSel.options[j]);" +
                "    }" +
                "    overlay.onclick = function(ev){ if(ev.target === overlay) overlay.remove(); };" +
                "    overlay.appendChild(box);" +
                "    document.body.appendChild(overlay);" +
                "  }" +
                "  function enableTouchSelectFallback(){" +
                "    var selects = document.querySelectorAll('select');" +
                "    for(var i = 0; i < selects.length; i++){" +
                "      (function(sel){" +
                "        if(sel.dataset.exambroSelectBound) return;" +
                "        sel.dataset.exambroSelectBound = '1';" +
                "        var startX = 0, startY = 0, moved = false, lastOpen = 0;" +
                "        sel.addEventListener('touchstart', function(e){" +
                "          if(e.touches && e.touches[0]){" +
                "            startX = e.touches[0].clientX;" +
                "            startY = e.touches[0].clientY;" +
                "          }" +
                "          moved = false;" +
                "        }, { passive: true });" +
                "        sel.addEventListener('touchmove', function(e){" +
                "          if(e.touches && e.touches[0]){" +
                "            if(Math.abs(e.touches[0].clientX - startX) > 10 || Math.abs(e.touches[0].clientY - startY) > 10){" +
                "              moved = true;" +
                "            }" +
                "          }" +
                "        }, { passive: true });" +
                "        sel.addEventListener('touchend', function(e){" +
                "          if(moved) return;" +
                "          e.preventDefault();" +
                "          e.stopPropagation();" +
                "          lastOpen = Date.now();" +
                "          openCustomSelect(sel);" +
                "        });" +
                "        sel.addEventListener('mousedown', function(e){" +
                "          e.preventDefault();" +
                "          e.stopPropagation();" +
                "        });" +
                "        sel.addEventListener('click', function(e){" +
                "          e.preventDefault();" +
                "          e.stopPropagation();" +
                "          if(Date.now() - lastOpen > 400){" +
                "            lastOpen = Date.now();" +
                "            openCustomSelect(sel);" +
                "          }" +
                "        });" +
                "      })(selects[i]);" +
                "    }" +
                "  }" +
                "  fillTokenClean();" +
                "  enableTouchSelectFallback();" +
                "  var count = 0;" +
                "  clearInterval(window._exambroBootTimer);" +
                "  window._exambroBootTimer = setInterval(function(){" +
                "    fillTokenClean();" +
                "    enableTouchSelectFallback();" +
                "    if(++count >= 12) clearInterval(window._exambroBootTimer);" +
                "  }, 500);" +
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
