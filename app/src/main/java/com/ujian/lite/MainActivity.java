package com.ujian.lite;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.RotateAnimation;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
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

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    // === PENGATURAN UTAMA (GANTI SESUAI SEKOLAH & REPOSITORI ANDA) ===
    private static final String GITHUB_RAW_URL =
            "https://raw.githubusercontent.com/edysuhardi88/exambro-lite/refs/heads/main/url.txt";
    private static final String FALLBACK_URL =
            "https://cbt-online-7ee.pages.dev";
    private static final String EXIT_PIN = "1234";

    // Opsional: Biarkan "" agar siswa langsung tekan "Mulai Ujian" ke link CBT.
    // Isi 6 karakter (misal "MTK9A2") jika ingin mengaktifkan gerbang Token Ujian di beranda.
    private static final String EXAM_TOKEN = "";

    // Identitas Sekolah & Logo
    private static final String SCHOOL_NAME = "SMP Negeri 2 Majauleng";
    private static final String SCHOOL_SUBTITLE = "Tosora · Penilaian Akhir Semester";
    private static final String APP_BADGE = "v2.4 · Aman";
    private static final String LOGO_URL =
            "https://hebbkx1anhila5yf.public.blob.vercel-storage.com/WhatsApp%20Image%202026-11-20%20at%2022.24.35-qZ8yGrsBTTKcgJFIU410yUhzKv5Wgd.jpeg";

    // Palet Warna Referensi
    private static final int COLOR_NAVY = 0xFF1F2A8C;
    private static final int COLOR_NAVY_DEEP = 0xFF141C63;
    private static final int COLOR_GOLD = 0xFFF2B705;
    private static final int COLOR_PAPER = 0xFFF4F6FB;
    private static final int COLOR_INK = 0xFF121633;
    private static final int COLOR_MUTED = 0xFF5B6185;
    private static final int COLOR_LINE = 0xFFDDE1EF;
    private static final int COLOR_WHITE = 0xFFFFFFFF;
    private static final int COLOR_OK = 0xFF1F9D6B;
    private static final int COLOR_DANGER = 0xFFC8322B;
    private static final int COLOR_DISABLED = 0xFFA7ACCB;

    private static final String PREFS_NAME = "ExambroPrefs";
    private static final String KEY_EXAM_URL = "saved_exam_url";

    private View homeContainer;
    private LinearLayout examContainer;
    private WebView webView;
    private ProgressBar progressBar;

    private ImageView homeLogoView;
    private ImageView examLogoView;
    private TextView serverDisplayText;
    private EditText tokenInput;
    private TextView homeErrText;
    private Button btnStart;
    private TextView examSubTitle;
    private TextView examClockText;

    private TextView chkNetSub;
    private TextView chkNetDot;
    private TextView chkLockDot;
    private TextView chkSecDot;

    private String activeExamUrl;
    private boolean isSyncDone = false;
    private boolean inExamMode = false;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            if (examClockText != null) {
                String now = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
                examClockText.setText(now);
            }
            uiHandler.postDelayed(this, 15000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (getActionBar() != null) {
            getActionBar().hide();
        }

        // Blokir screenshot, rekam layar, dan jaga layar tetap menyala
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        activeExamUrl = getSavedUrl();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(COLOR_PAPER);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        homeContainer = buildHomeScreen();
        examContainer = buildExamScreen();
        examContainer.setVisibility(View.GONE);

        root.addView(homeContainer);
        root.addView(examContainer);
        setContentView(root);

        enableFullscreen();
        uiHandler.post(clockRunnable);
        loadSchoolLogo();

        // Jalankan animasi pemeriksaan perangkat & sinkronisasi url.txt
        uiHandler.postDelayed(() -> animateCheckDone(chkLockDot), 500);
        uiHandler.postDelayed(() -> animateCheckDone(chkSecDot), 900);
        fetchExamUrlFromGithub(false);
    }

    // ==================== LAYAR BERANDA (HOME) ====================

    private View buildHomeScreen() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(COLOR_PAPER);
        scrollView.setVerticalScrollBarEnabled(false);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setClipChildren(false);
        container.setClipToPadding(false);

        // --- HERO NAVY ---
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{COLOR_NAVY, COLOR_NAVY_DEEP}
        );
        hero.setBackground(heroBg);
        hero.setPadding(dp(20), dp(22), dp(20), dp(62));

        // Baris Brand & Pill
        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView appName = new TextView(this);
        SpannableString brandText = new SpannableString("ExamBro Lite");
        brandText.setSpan(new ForegroundColorSpan(COLOR_GOLD), 8, 12, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        appName.setText(brandText);
        appName.setTextColor(COLOR_WHITE);
        appName.setTextSize(17);
        appName.setTypeface(Typeface.DEFAULT_BOLD);
        appName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badgePill = new TextView(this);
        badgePill.setText(APP_BADGE);
        badgePill.setTextColor(COLOR_WHITE);
        badgePill.setTextSize(11.5f);
        badgePill.setTypeface(Typeface.DEFAULT_BOLD);
        badgePill.setPadding(dp(12), dp(5), dp(12), dp(5));
        badgePill.setBackground(makeRoundedBg(0x22FFFFFF, 99));
        // Ketuk badge untuk membuka pengaturan URL pengawas kapan saja
        badgePill.setOnClickListener(v -> showUrlSheet());

        brandRow.addView(appName);
        brandRow.addView(badgePill);
        hero.addView(brandRow);

        // Logo Sekolah + Cincin Emas Berputar
        LinearLayout logoWrap = new LinearLayout(this);
        logoWrap.setOrientation(LinearLayout.VERTICAL);
        logoWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams logoWrapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        logoWrapLp.topMargin = dp(20);
        logoWrap.setLayoutParams(logoWrapLp);

        FrameLayout logoFrame = new FrameLayout(this);
        int ringSize = dp(116);
        logoFrame.setLayoutParams(new LinearLayout.LayoutParams(ringSize, ringSize));

        GoldRingView ringView = new GoldRingView(this);
        ringView.setLayoutParams(new FrameLayout.LayoutParams(ringSize, ringSize));
        RotateAnimation spin = new RotateAnimation(
                0f, 360f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f
        );
        spin.setDuration(14000);
        spin.setRepeatCount(Animation.INFINITE);
        spin.setInterpolator(new LinearInterpolator());
        ringView.startAnimation(spin);

        homeLogoView = new ImageView(this);
        int imgSize = dp(104);
        FrameLayout.LayoutParams imgLp = new FrameLayout.LayoutParams(imgSize, imgSize, Gravity.CENTER);
        homeLogoView.setLayoutParams(imgLp);
        homeLogoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        homeLogoView.setBackground(makeCircleBg(COLOR_WHITE));
        homeLogoView.setPadding(dp(2), dp(2), dp(2), dp(2));

        logoFrame.addView(ringView);
        logoFrame.addView(homeLogoView);
        logoWrap.addView(logoFrame);

        TextView schoolTitle = new TextView(this);
        schoolTitle.setText(SCHOOL_NAME);
        schoolTitle.setTextColor(COLOR_WHITE);
        schoolTitle.setTextSize(19);
        schoolTitle.setTypeface(Typeface.DEFAULT_BOLD);
        schoolTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        titleLp.topMargin = dp(12);
        schoolTitle.setLayoutParams(titleLp);
        logoWrap.addView(schoolTitle);

        TextView schoolSub = new TextView(this);
        schoolSub.setText(SCHOOL_SUBTITLE);
        schoolSub.setTextColor(0xCCFFFFFF);
        schoolSub.setTextSize(13);
        schoolSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(3);
        schoolSub.setLayoutParams(subLp);
        logoWrap.addView(schoolSub);

        hero.addView(logoWrap);
        container.addView(hero);

        // --- KARTU MENGAMBANG ---
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeRoundedBg(COLOR_WHITE, 22));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setElevation(dp(8));
        }
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardLp.setMargins(dp(16), -dp(40), dp(16), 0);
        card.setLayoutParams(cardLp);

        boolean useTokenMode = !EXAM_TOKEN.trim().isEmpty();

        TextView fieldLabel = new TextView(this);
        fieldLabel.setText(useTokenMode ? "TOKEN UJIAN" : "SERVER CBT AKTIF");
        fieldLabel.setTextColor(COLOR_MUTED);
        fieldLabel.setTextSize(11.5f);
        fieldLabel.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fieldLabel.setLetterSpacing(0.06f);
        }
        card.addView(fieldLabel);

        // Box Field (serupa .field pada referensi)
        LinearLayout fieldBox = new LinearLayout(this);
        fieldBox.setOrientation(LinearLayout.HORIZONTAL);
        fieldBox.setGravity(Gravity.CENTER_VERTICAL);
        fieldBox.setBackground(makeBorderedBg(COLOR_WHITE, COLOR_LINE, 14, 1.5f));
        fieldBox.setPadding(dp(12), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams fieldBoxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        );
        fieldBoxLp.topMargin = dp(8);
        fieldBox.setLayoutParams(fieldBoxLp);

        TextView leftIcon = new TextView(this);
        leftIcon.setText(useTokenMode ? "🔒" : "🌐");
        leftIcon.setTextSize(15);
        leftIcon.setPadding(0, 0, dp(8), 0);
        fieldBox.addView(leftIcon);

        if (useTokenMode) {
            tokenInput = new EditText(this);
            tokenInput.setBackground(null);
            tokenInput.setHint("Masukkan 6 karakter");
            tokenInput.setHintTextColor(0xFF9AA0BF);
            tokenInput.setTextColor(COLOR_INK);
            tokenInput.setTextSize(16);
            tokenInput.setTypeface(Typeface.DEFAULT_BOLD);
            tokenInput.setSingleLine(true);
            tokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            tokenInput.setFilters(new InputFilter[]{
                    new InputFilter.LengthFilter(6),
                    new InputFilter.AllCaps()
            });
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                tokenInput.setLetterSpacing(0.14f);
            }
            tokenInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            tokenInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override
                public void afterTextChanged(Editable s) {
                    homeErrText.setText("");
                    updateStartButtonState();
                }
            });
            fieldBox.addView(tokenInput);
        } else {
            serverDisplayText = new TextView(this);
            serverDisplayText.setText("Menyinkronkan server...");
            serverDisplayText.setTextColor(COLOR_INK);
            serverDisplayText.setTextSize(14);
            serverDisplayText.setTypeface(Typeface.DEFAULT_BOLD);
            serverDisplayText.setSingleLine(true);
            serverDisplayText.setEllipsize(TextUtils.TruncateAt.END);
            serverDisplayText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            fieldBox.addView(serverDisplayText);
        }

        // Tombol Pengaturan Server / Sinkron (di posisi tombol kanan pada referensi)
        TextView btnServerConfig = new TextView(this);
        btnServerConfig.setText("⚙");
        btnServerConfig.setTextSize(16);
        btnServerConfig.setTextColor(COLOR_NAVY);
        btnServerConfig.setGravity(Gravity.CENTER);
        btnServerConfig.setBackground(makeRoundedBg(COLOR_PAPER, 10));
        LinearLayout.LayoutParams cfgLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        cfgLp.leftMargin = dp(8);
        btnServerConfig.setLayoutParams(cfgLp);
        btnServerConfig.setOnClickListener(v -> showUrlSheet());
        fieldBox.addView(btnServerConfig);

        card.addView(fieldBox);

        homeErrText = new TextView(this);
        homeErrText.setTextColor(COLOR_DANGER);
        homeErrText.setTextSize(12);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        errLp.topMargin = dp(6);
        homeErrText.setLayoutParams(errLp);
        card.addView(homeErrText);

        btnStart = new Button(this);
        btnStart.setText("Menyiapkan...");
        btnStart.setAllCaps(false);
        btnStart.setTextColor(COLOR_WHITE);
        btnStart.setTextSize(15);
        btnStart.setTypeface(Typeface.DEFAULT_BOLD);
        btnStart.setEnabled(false);
        btnStart.setBackground(makeRoundedBg(COLOR_DISABLED, 14));
        btnStart.setMinimumHeight(0);
        btnStart.setMinHeight(0);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)
        );
        startLp.topMargin = dp(8);
        btnStart.setLayoutParams(startLp);
        btnStart.setOnClickListener(v -> attemptStartExam());
        card.addView(btnStart);

        container.addView(card);

        // --- PEMERIKSAAN PERANGKAT ---
        LinearLayout checksWrap = new LinearLayout(this);
        checksWrap.setOrientation(LinearLayout.VERTICAL);
        checksWrap.setPadding(dp(18), dp(18), dp(18), dp(8));

        TextView checksTitle = new TextView(this);
        checksTitle.setText("Pemeriksaan Perangkat");
        checksTitle.setTextColor(COLOR_INK);
        checksTitle.setTextSize(14);
        checksTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams ctLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        ctLp.bottomMargin = dp(8);
        checksTitle.setLayoutParams(ctLp);
        checksWrap.addView(checksTitle);

        CheckRow netRow = createCheckRow("📶", "Koneksi & Server CBT", "Memeriksa url.txt dari GitHub...");
        chkNetSub = netRow.subtitleView;
        chkNetDot = netRow.dotView;
        checksWrap.addView(netRow.root);

        CheckRow lockRow = createCheckRow("📱", "Mode Layar Terkunci", "Aplikasi lain dibatasi saat ujian");
        chkLockDot = lockRow.dotView;
        checksWrap.addView(lockRow.root);

        CheckRow secRow = createCheckRow("🛡", "Proteksi Layar Aktif", "Screenshot & rekam layar diblokir");
        chkSecDot = secRow.dotView;
        checksWrap.addView(secRow.root);

        container.addView(checksWrap);

        // Spacer agar footer tetap rapi di bawah
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));
        container.addView(spacer);

        TextView footer = new TextView(this);
        footer.setText("Gunakan dengan jujur · Tut Wuri Handayani");
        footer.setTextColor(COLOR_MUTED);
        footer.setTextSize(11.5f);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(16), dp(12), dp(16), dp(18));
        container.addView(footer);

        scrollView.addView(container);
        return scrollView;
    }

    private static class CheckRow {
        LinearLayout root;
        TextView subtitleView;
        TextView dotView;
    }

    private CheckRow createCheckRow(String icon, String title, String subtitle) {
        CheckRow holder = new CheckRow();

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(makeBorderedBg(COLOR_WHITE, COLOR_LINE, 14, 1f));
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowLp.bottomMargin = dp(8);
        row.setLayoutParams(rowLp);

        TextView icView = new TextView(this);
        icView.setText(icon);
        icView.setTextSize(15);
        icView.setGravity(Gravity.CENTER);
        icView.setBackground(makeRoundedBg(COLOR_PAPER, 9));
        icView.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMargins(dp(10), 0, dp(10), 0);
        textCol.setLayoutParams(textLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(COLOR_INK);
        tvTitle.setTextSize(13.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(COLOR_MUTED);
        tvSub.setTextSize(11.5f);

        textCol.addView(tvTitle);
        textCol.addView(tvSub);

        TextView dot = new TextView(this);
        dot.setText("✓");
        dot.setTextColor(COLOR_WHITE);
        dot.setTextSize(12);
        dot.setTypeface(Typeface.DEFAULT_BOLD);
        dot.setGravity(Gravity.CENTER);
        dot.setBackground(makeCircleBg(COLOR_OK));
        dot.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        dot.setScaleX(0f);
        dot.setScaleY(0f);

        row.addView(icView);
        row.addView(textCol);
        row.addView(dot);

        holder.root = row;
        holder.subtitleView = tvSub;
        holder.dotView = dot;
        return holder;
    }

    private void animateCheckDone(View dot) {
        if (dot == null) return;
        dot.animate().scaleX(1f).scaleY(1f).setDuration(350).start();
    }

    // ==================== LAYAR UJIAN (EXAM WEBVIEW) ====================

    private LinearLayout buildExamScreen() {
        LinearLayout examRoot = new LinearLayout(this);
        examRoot.setOrientation(LinearLayout.VERTICAL);
        examRoot.setBackgroundColor(COLOR_PAPER);
        examRoot.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        // Header Navy Ujian
        LinearLayout examBar = new LinearLayout(this);
        examBar.setOrientation(LinearLayout.VERTICAL);
        examBar.setBackgroundColor(COLOR_NAVY);
        examBar.setPadding(dp(14), dp(14), dp(14), dp(12));

        // Baris atas: Logo + Meta Sekolah + Jam Emas
        LinearLayout examTop = new LinearLayout(this);
        examTop.setOrientation(LinearLayout.HORIZONTAL);
        examTop.setGravity(Gravity.CENTER_VERTICAL);

        examLogoView = new ImageView(this);
        examLogoView.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));
        examLogoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        examLogoView.setBackground(makeCircleBg(COLOR_WHITE));
        examLogoView.setPadding(dp(2), dp(2), dp(2), dp(2));

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        metaLp.setMargins(dp(10), 0, dp(10), 0);
        metaCol.setLayoutParams(metaLp);

        TextView examTitle = new TextView(this);
        examTitle.setText(SCHOOL_NAME);
        examTitle.setTextColor(COLOR_WHITE);
        examTitle.setTextSize(14);
        examTitle.setTypeface(Typeface.DEFAULT_BOLD);
        examTitle.setSingleLine(true);
        examTitle.setEllipsize(TextUtils.TruncateAt.END);

        examSubTitle = new TextView(this);
        examSubTitle.setText("ExamBro Lite · Mode Aman");
        examSubTitle.setTextColor(0xCCFFFFFF);
        examSubTitle.setTextSize(11.5f);
        examSubTitle.setSingleLine(true);
        examSubTitle.setEllipsize(TextUtils.TruncateAt.END);

        metaCol.addView(examTitle);
        metaCol.addView(examSubTitle);

        examClockText = new TextView(this);
        examClockText.setText("07:30");
        examClockText.setTextColor(COLOR_INK);
        examClockText.setTextSize(13.5f);
        examClockText.setTypeface(Typeface.DEFAULT_BOLD);
        examClockText.setBackground(makeRoundedBg(COLOR_GOLD, 10));
        examClockText.setPadding(dp(10), dp(6), dp(10), dp(6));

        examTop.addView(examLogoView);
        examTop.addView(metaCol);
        examTop.addView(examClockText);
        examBar.addView(examTop);

        // Baris Tombol Alat (Muat Ulang, URL, Keluar)
        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        toolsLp.topMargin = dp(10);
        toolsRow.setLayoutParams(toolsLp);

        Button btnReload = makeToolButton("↻ Muat Ulang", 0x24FFFFFF, COLOR_WHITE);
        btnReload.setOnClickListener(v -> {
            if (webView != null) {
                webView.reload();
                Toast.makeText(this, "Halaman dimuat ulang", Toast.LENGTH_SHORT).show();
            }
        });

        Button btnUrl = makeToolButton("⚙ URL", 0x24FFFFFF, COLOR_WHITE);
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(0, dp(36), 0.7f);
        midLp.setMargins(dp(8), 0, dp(8), 0);
        btnUrl.setLayoutParams(midLp);
        btnUrl.setOnClickListener(v -> showUrlSheet());

        Button btnExit = makeToolButton("Keluar", COLOR_WHITE, COLOR_DANGER);
        btnExit.setOnClickListener(v -> showExitSheet());

        toolsRow.addView(btnReload);
        toolsRow.addView(btnUrl);
        toolsRow.addView(btnExit);
        examBar.addView(toolsRow);

        examRoot.addView(examBar);

        // Pita Status Mode Aman (Navy Deep + Teks Emas)
        TextView lockStrip = new TextView(this);
        lockStrip.setText("🔒  Mode aman aktif · screenshot & keluar aplikasi dikunci");
        lockStrip.setBackgroundColor(COLOR_NAVY_DEEP);
        lockStrip.setTextColor(COLOR_GOLD);
        lockStrip.setTextSize(11);
        lockStrip.setTypeface(Typeface.DEFAULT_BOLD);
        lockStrip.setPadding(dp(14), dp(6), dp(14), dp(6));
        examRoot.addView(lockStrip);

        // Progress Bar Emas
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4)
        ));
        progressBar.setProgressDrawable(makeGoldProgressDrawable());
        examRoot.addView(progressBar);

        // WebView CBT
        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportMultipleWindows(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }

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

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty() && examSubTitle != null) {
                    examSubTitle.setText(title.trim());
                }
            }
        });

        examRoot.addView(webView);
        return examRoot;
    }

    private Button makeToolButton(String label, int bgColor, int textColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(textColor);
        btn.setTextSize(12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setBackground(makeRoundedBg(bgColor, 10));
        btn.setPadding(dp(8), 0, dp(8), 0);
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        btn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(36), 1f));
        return btn;
    }

    // ==================== LOGIKA SINKRONISASI & MULAI UJIAN ====================

    private void fetchExamUrlFromGithub(boolean reloadIfInExam) {
        if (chkNetSub != null) {
            chkNetSub.setText("Menyinkronkan url.txt dari GitHub...");
        }
        if (serverDisplayText != null) {
            serverDisplayText.setText("Menyinkronkan server...");
        }

        new Thread(() -> {
            String fetchedUrl = null;
            HttpURLConnection conn = null;
            try {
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
                if (isFinishing() || isDestroyed()) return;

                activeExamUrl = targetUrl;
                isSyncDone = true;

                if (success) {
                    saveUrl(targetUrl);
                    chkNetSub.setText("Terhubung ke server sekolah");
                    homeErrText.setText("");
                } else {
                    chkNetSub.setText("Offline · menggunakan alamat tersimpan");
                    homeErrText.setText("Gagal sinkron GitHub, memakai link terakhir.");
                }

                if (serverDisplayText != null) {
                    serverDisplayText.setText(extractHost(targetUrl));
                }

                animateCheckDone(chkNetDot);
                updateStartButtonState();

                if (reloadIfInExam && inExamMode && webView != null) {
                    webView.loadUrl(targetUrl);
                    Toast.makeText(this, "Link CBT diperbarui", Toast.LENGTH_SHORT).show();
                }
            });
        }).start();
    }

    private void updateStartButtonState() {
        if (btnStart == null) return;
        boolean useTokenMode = !EXAM_TOKEN.trim().isEmpty();
        boolean ready;

        if (useTokenMode) {
            String typed = tokenInput != null ? tokenInput.getText().toString().trim() : "";
            ready = isSyncDone && typed.length() == 6;
        } else {
            ready = isSyncDone;
        }

        btnStart.setEnabled(ready);
        btnStart.setText(isSyncDone ? "Mulai Ujian  →" : "Menyiapkan...");
        btnStart.setBackground(makeRoundedBg(ready ? COLOR_NAVY : COLOR_DISABLED, 14));
    }

    private void attemptStartExam() {
        boolean useTokenMode = !EXAM_TOKEN.trim().isEmpty();
        if (useTokenMode && tokenInput != null) {
            String typed = tokenInput.getText().toString().trim().toUpperCase(Locale.ROOT);
            if (!EXAM_TOKEN.trim().equalsIgnoreCase(typed)) {
                homeErrText.setText("Token ujian tidak sesuai. Cek kembali dari pengawas.");
                return;
            }
        }

        inExamMode = true;
        homeContainer.setVisibility(View.GONE);
        examContainer.setVisibility(View.VISIBLE);
        examSubTitle.setText(extractHost(activeExamUrl));
        webView.loadUrl(activeExamUrl);
        enableFullscreen();

        try {
            startLockTask();
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Mode aman diaktifkan", Toast.LENGTH_SHORT).show();
    }

    // ==================== BOTTOM SHEET MODALS (KELUAR & URL) ====================

    private void showExitSheet() {
        Dialog dialog = createBottomSheetDialog();

        LinearLayout sheet = createSheetContainer();
        sheet.addView(createSheetTitle("Keluar dari Ujian?"));
        sheet.addView(createSheetSubtitle("Masukkan PIN pengawas untuk menutup Exambro Lite."));

        EditText inputPin = createSheetInput("••••", true);
        sheet.addView(inputPin);

        TextView err = createSheetErrorText();
        sheet.addView(err);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowLp.topMargin = dp(12);
        btnRow.setLayoutParams(rowLp);

        Button btnCancel = createGhostButton("Batal");
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Button btnConfirm = createSolidButton("Keluar", COLOR_DANGER);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        rightLp.leftMargin = dp(10);
        btnConfirm.setLayoutParams(rightLp);
        btnConfirm.setOnClickListener(v -> {
            String entered = inputPin.getText().toString().trim();
            if (!EXIT_PIN.equals(entered)) {
                err.setText("PIN salah. Hubungi pengawas.");
                return;
            }
            dialog.dismiss();
            try {
                stopLockTask();
            } catch (Exception ignored) {
            }
            finishAndRemoveTask();
        });

        btnRow.addView(btnCancel);
        btnRow.addView(btnConfirm);
        sheet.addView(btnRow);

        dialog.setContentView(sheet);
        configureBottomSheetWindow(dialog);
        dialog.show();
    }

    private void showUrlSheet() {
        Dialog dialog = createBottomSheetDialog();

        LinearLayout sheet = createSheetContainer();
        sheet.addView(createSheetTitle("Pengaturan Server CBT"));
        sheet.addView(createSheetSubtitle("Masukkan PIN pengawas untuk ganti URL manual atau sinkron ulang dari GitHub."));

        EditText inputPin = createSheetInput("Masukkan PIN Pengawas", true);
        sheet.addView(inputPin);

        EditText inputUrl = createSheetInput("https://cbt.sekolahanda.sch.id", false);
        inputUrl.setText(activeExamUrl != null ? activeExamUrl : getSavedUrl());
        LinearLayout.LayoutParams urlLp = (LinearLayout.LayoutParams) inputUrl.getLayoutParams();
        urlLp.topMargin = dp(10);
        inputUrl.setLayoutParams(urlLp);
        sheet.addView(inputUrl);

        TextView err = createSheetErrorText();
        sheet.addView(err);

        // Tombol Sinkron GitHub (lebar penuh, gaya sekunder)
        Button btnSync = createGhostButton("↻  Sinkron Ulang dari GitHub (url.txt)");
        btnSync.setTextColor(COLOR_NAVY);
        btnSync.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)
        ));
        ((LinearLayout.LayoutParams) btnSync.getLayoutParams()).topMargin = dp(10);
        btnSync.setOnClickListener(v -> {
            if (!EXIT_PIN.equals(inputPin.getText().toString().trim())) {
                err.setText("PIN salah. Hubungi pengawas.");
                return;
            }
            dialog.dismiss();
            Toast.makeText(this, "Mengambil link dari url.txt...", Toast.LENGTH_SHORT).show();
            fetchExamUrlFromGithub(true);
        });
        sheet.addView(btnSync);

        // Baris Batal & Simpan Manual
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        rowLp.topMargin = dp(10);
        btnRow.setLayoutParams(rowLp);

        Button btnCancel = createGhostButton("Batal");
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Button btnSave = createSolidButton("Simpan Manual", COLOR_NAVY);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        rightLp.leftMargin = dp(10);
        btnSave.setLayoutParams(rightLp);
        btnSave.setOnClickListener(v -> {
            if (!EXIT_PIN.equals(inputPin.getText().toString().trim())) {
                err.setText("PIN salah. Hubungi pengawas.");
                return;
            }
            String raw = inputUrl.getText().toString().trim();
            if (raw.isEmpty()) {
                err.setText("Alamat URL tidak boleh kosong.");
                return;
            }
            String normalized = normalizeUrl(raw);
            activeExamUrl = normalized;
            saveUrl(normalized);
            if (serverDisplayText != null) {
                serverDisplayText.setText(extractHost(normalized));
            }
            if (chkNetSub != null) {
                chkNetSub.setText("Alamat diatur manual oleh pengawas");
            }
            if (inExamMode && webView != null) {
                examSubTitle.setText(extractHost(normalized));
                webView.loadUrl(normalized);
            }
            dialog.dismiss();
            Toast.makeText(this, "Link CBT disimpan", Toast.LENGTH_SHORT).show();
        });

        btnRow.addView(btnCancel);
        btnRow.addView(btnSave);
        sheet.addView(btnRow);

        dialog.setContentView(sheet);
        configureBottomSheetWindow(dialog);
        dialog.show();
    }

    private Dialog createBottomSheetDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return dialog;
    }

    private void configureBottomSheetWindow(Dialog dialog) {
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private LinearLayout createSheetContainer() {
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_WHITE);
        float r = dp(26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(dp(20), dp(14), dp(20), dp(24));

        // Garis handle atas
        View grab = new View(this);
        grab.setBackground(makeRoundedBg(COLOR_LINE, 4));
        LinearLayout.LayoutParams grabLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        grabLp.gravity = Gravity.CENTER_HORIZONTAL;
        grabLp.bottomMargin = dp(16);
        grab.setLayoutParams(grabLp);
        sheet.addView(grab);
        return sheet;
    }

    private TextView createSheetTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_INK);
        tv.setTextSize(17);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView createSheetSubtitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_MUTED);
        tv.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(14);
        tv.setLayoutParams(lp);
        return tv;
    }

    private EditText createSheetInput(String hint, boolean isPin) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(0xFF9AA0BF);
        et.setTextColor(COLOR_INK);
        et.setTextSize(15);
        et.setSingleLine(true);
        et.setBackground(makeBorderedBg(COLOR_WHITE, COLOR_LINE, 14, 1.5f));
        et.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (isPin) {
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                et.setLetterSpacing(0.25f);
            }
        } else {
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
        et.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        return et;
    }

    private TextView createSheetErrorText() {
        TextView err = new TextView(this);
        err.setTextColor(COLOR_DANGER);
        err.setTextSize(12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(6);
        err.setLayoutParams(lp);
        return err;
    }

    private Button createGhostButton(String label) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(COLOR_INK);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setBackground(makeBorderedBg(COLOR_WHITE, COLOR_LINE, 12, 1.5f));
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        btn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(46), 1f));
        return btn;
    }

    private Button createSolidButton(String label, int bgColor) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextColor(COLOR_WHITE);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setBackground(makeRoundedBg(bgColor, 12));
        btn.setMinimumHeight(0);
        btn.setMinHeight(0);
        btn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(46), 1f));
        return btn;
    }

    // ==================== LOGO SEKOLAH (LOKAL / CACHE / ONLINE) ====================

    private void loadSchoolLogo() {
        // 1. Cek apakah ada file lokal res/drawable/logo_sekolah.png (atau .jpg)
        int localId = getResources().getIdentifier("logo_sekolah", "drawable", getPackageName());
        if (localId != 0) {
            Bitmap bmp = BitmapFactory.decodeResource(getResources(), localId);
            if (bmp != null) {
                applyLogoBitmap(makeCircularBitmap(bmp));
                return;
            }
        }

        // Placeholder sementara sebelum logo termuat
        applyLogoBitmap(createFallbackLogoBitmap());

        // 2. Muat dari cache internal jika pernah diunduh, lalu perbarui dari LOGO_URL
        new Thread(() -> {
            File cacheFile = new File(getFilesDir(), "logo_sekolah_cache.png");
            if (cacheFile.exists()) {
                Bitmap cached = BitmapFactory.decodeFile(cacheFile.getAbsolutePath());
                if (cached != null) {
                    Bitmap circle = makeCircularBitmap(cached);
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            applyLogoBitmap(circle);
                        }
                    });
                }
            }

            HttpURLConnection conn = null;
            try {
                URL url = new URL(LOGO_URL);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    try (InputStream in = conn.getInputStream()) {
                        Bitmap downloaded = BitmapFactory.decodeStream(in);
                        if (downloaded != null) {
                            Bitmap circle = makeCircularBitmap(downloaded);
                            try (FileOutputStream out = new FileOutputStream(cacheFile)) {
                                circle.compress(Bitmap.CompressFormat.PNG, 95, out);
                            }
                            runOnUiThread(() -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    applyLogoBitmap(circle);
                                }
                            });
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void applyLogoBitmap(Bitmap bmp) {
        if (homeLogoView != null) homeLogoView.setImageBitmap(bmp);
        if (examLogoView != null) examLogoView.setImageBitmap(bmp);
    }

    private Bitmap makeCircularBitmap(Bitmap source) {
        int size = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - size) / 2;
        int y = (source.getHeight() - size) / 2;
        Bitmap squared = Bitmap.createBitmap(source, x, y, size, size);
        Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(squared, 0, 0, paint);
        if (squared != source) {
            squared.recycle();
        }
        return output;
    }

    private Bitmap createFallbackLogoBitmap() {
        int size = dp(96);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(COLOR_WHITE);
        c.drawCircle(size / 2f, size / 2f, size / 2f, bg);

        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setColor(COLOR_NAVY);
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setTextSize(size * 0.28f);
        txt.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = txt.getFontMetrics();
        float cy = size / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText("SMPN2", size / 2f, cy, txt);
        return bmp;
    }

    // ==================== HELPER UI, FULLSCREEN & PREFERENSI ====================

    private class GoldRingView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GoldRingView(Context context) {
            super(context);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(dp(4));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            int[] colors = {
                    COLOR_GOLD, COLOR_GOLD,
                    0x40FFFFFF, 0x40FFFFFF,
                    COLOR_GOLD, COLOR_GOLD,
                    0x40FFFFFF, 0x40FFFFFF
            };
            float[] positions = {0f, 0.25f, 0.251f, 0.5f, 0.501f, 0.75f, 0.751f, 1f};
            ringPaint.setShader(new SweepGradient(w / 2f, h / 2f, colors, positions));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float stroke = ringPaint.getStrokeWidth();
            float r = Math.min(getWidth(), getHeight()) / 2f - stroke / 2f;
            if (r > 0) {
                canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, r, ringPaint);
            }
        }
    }

    private Drawable makeGoldProgressDrawable() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_LINE);
        GradientDrawable fg = new GradientDrawable();
        fg.setColor(COLOR_GOLD);
        ClipDrawable clip = new ClipDrawable(fg, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{bg, clip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        return layers;
    }

    private GradientDrawable makeRoundedBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable makeCircleBg(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private GradientDrawable makeBorderedBg(int fillColor, int strokeColor, int radiusDp, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(Math.max(1, Math.round(strokeDp * getResources().getDisplayMetrics().density)), strokeColor);
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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

    private String extractHost(String urlString) {
        try {
            URL u = new URL(urlString);
            String host = u.getHost();
            return (host != null && !host.isEmpty()) ? host : urlString;
        } catch (Exception e) {
            return urlString;
        }
    }

    private String getSavedUrl() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return prefs.getString(KEY_EXAM_URL, FALLBACK_URL);
    }

    private void saveUrl(String url) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putString(KEY_EXAM_URL, url).apply();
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
        if (inExamMode) {
            if (webView != null && webView.canGoBack()) {
                webView.goBack();
            } else {
                Toast.makeText(this, "Gunakan tombol Keluar dan PIN pengawas", Toast.LENGTH_SHORT).show();
            }
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacks(clockRunnable);
        super.onDestroy();
    }
}
