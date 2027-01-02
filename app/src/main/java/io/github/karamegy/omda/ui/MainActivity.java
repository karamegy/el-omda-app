package io.github.karamegy.omda.ui;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

import java.util.List;
import java.util.Set;

import io.github.karamegy.omda.R;
import io.github.karamegy.omda.data.FirebaseRepo;
import io.github.karamegy.omda.data.LocalCache;
import io.github.karamegy.omda.data.Models;
import io.github.karamegy.omda.util.I18n;

public class MainActivity extends AppCompatActivity {

    public static final String SEC_STORE = "store";
    public static final String SEC_CATEGORIES = "categories";
    public static final String SEC_MARKET = "market";
    public static final String SEC_CALC = "calculator";
    public static final String SEC_QUALITY = "quality";
    public static final String SEC_EXPORT = "export";
    public static final String SEC_PROFILE = "profile";
    public static final String SEC_DRIVER = "driver";
    public static final String SEC_ADMIN = "admin";

    private static final String STATE_SECTION = "omda_current_section";

    private DrawerLayout drawerLayout;
    private LinearLayout drawerMenuContainer;
    private TextView tvDrawerUserInfo, tvCartBadge, tvNotifBadge, btnLangToggle, tvHeaderBrand;
    private TextView tvNavHome, tvNavCategories, tvNavMarket, tvNavProfile;
    private TextView tvDrawerCartItem;
    private EditText etGlobalSearch;
    private View networkStatusDot, headerSearchBar;
    private Button btnDrawerAuth;

    private String currentSection = SEC_STORE;
    private String pendingCategoryFilter = "all";
    private String pendingSampleProduct = "";
    private GoogleSignInClient googleSignInClient;
    private ActivityResultLauncher<Intent> googleSignInLauncher;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        I18n.init(this);
        applyDirection();
        setContentView(R.layout.activity_main);

        if (savedInstanceState != null) {
            currentSection = savedInstanceState.getString(STATE_SECTION, SEC_STORE);
        }

        bindViews();
        applySystemBarInsets();
        setupGoogleSignIn();
        setupListeners();
        setupBackNavigation();
        registerLiveNetworkCallback();
        rebuildDrawerMenu();
        refreshCartBadge();
        loadConfigsAndAuth();

        if (savedInstanceState == null) {
            if (!handleIncomingDeepLink(getIntent())) {
                navigateTo(SEC_STORE);
            }
        } else {
            syncChromeForSection(currentSection);
            enforceRestoredSectionAccess();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SECTION, currentSection);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingDeepLink(intent);
    }

    @Override
    protected void onDestroy() {
        unregisterLiveNetworkCallback();
        super.onDestroy();
    }

    private boolean handleIncomingDeepLink(Intent intent) {
        if (intent == null || intent.getData() == null) return false;
        Uri data = intent.getData();
        String path = data.getPath() != null ? data.getPath() : "";
        if (path.contains("privacy-policy")) {
            openUrlInExternalBrowser(data.toString());
            return false;
        }
        String sec = data.getQueryParameter("section");
        if (sec != null && !sec.trim().isEmpty()) {
            navigateTo(sec.trim());
            return true;
        }
        return false;
    }

    private void enforceRestoredSectionAccess() {
        if (SEC_ADMIN.equals(currentSection) && !FirebaseRepo.isStaff()) {
            navigateTo(SEC_STORE);
        } else if (SEC_DRIVER.equals(currentSection) && !FirebaseRepo.isDriver()) {
            navigateTo(SEC_STORE);
        } else if (SEC_PROFILE.equals(currentSection) && FirebaseRepo.currentUser() == null) {
            navigateTo(SEC_STORE);
        }
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                    return;
                }
                if (!SEC_STORE.equals(currentSection)) {
                    navigateTo(SEC_STORE);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    private void applyDirection() {
        getWindow().getDecorView().setLayoutDirection(I18n.isEn() ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);
    }

    private void bindViews() {
        drawerLayout = findViewById(R.id.drawerLayout);
        drawerMenuContainer = findViewById(R.id.drawerMenuItemsContainer);
        tvDrawerUserInfo = findViewById(R.id.tvDrawerUserInfo);
        tvCartBadge = findViewById(R.id.tvCartBadge);
        tvNotifBadge = findViewById(R.id.tvNotifBadge);
        btnLangToggle = findViewById(R.id.btnLangToggle);
        tvHeaderBrand = findViewById(R.id.tvHeaderBrand);
        tvNavHome = findViewById(R.id.tvNavHome);
        tvNavCategories = findViewById(R.id.tvNavCategories);
        tvNavMarket = findViewById(R.id.tvNavMarket);
        tvNavProfile = findViewById(R.id.tvNavProfile);
        etGlobalSearch = findViewById(R.id.etGlobalSearch);
        networkStatusDot = findViewById(R.id.networkStatusDot);
        headerSearchBar = findViewById(R.id.headerSearchBar);
        btnDrawerAuth = findViewById(R.id.btnDrawerAuth);
        applyHeaderLanguage();
    }

    private void applySystemBarInsets() {
        final View header = findViewById(R.id.royalHeaderContainer);
        final View bottomNav = findViewById(R.id.bottomNavContainer);
        final View drawerHeader = findViewById(R.id.drawerHeaderContainer);
        final View drawerPanel = findViewById(R.id.sideDrawerPanel);

        final int hdrTop = header.getPaddingTop();
        final int hdrStart = header.getPaddingStart();
        final int hdrEnd = header.getPaddingEnd();
        final int hdrBottom = header.getPaddingBottom();

        final int dhTop = drawerHeader.getPaddingTop();
        final int dhStart = drawerHeader.getPaddingStart();
        final int dhEnd = drawerHeader.getPaddingEnd();
        final int dhBottom = drawerHeader.getPaddingBottom();

        final int botStart = bottomNav.getPaddingStart();
        final int botTop = bottomNav.getPaddingTop();
        final int botEnd = bottomNav.getPaddingEnd();
        final int botBottom = bottomNav.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(drawerLayout, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            header.setPaddingRelative(hdrStart, hdrTop + bars.top, hdrEnd, hdrBottom);
            drawerHeader.setPaddingRelative(dhStart, dhTop + bars.top, dhEnd, dhBottom);
            bottomNav.setPaddingRelative(botStart, botTop, botEnd, botBottom + bars.bottom);
            drawerPanel.setPaddingRelative(drawerPanel.getPaddingStart(), drawerPanel.getPaddingTop(), drawerPanel.getPaddingEnd(), bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(drawerLayout);
    }

    private void applyHeaderLanguage() {
        btnLangToggle.setText(I18n.isEn() ? "عربي" : "EN");
        tvHeaderBrand.setText(I18n.t("الإخلاص • العمدة", "Al-Ekhlas • Omda"));
        etGlobalSearch.setHint(I18n.t("ابحث عن الأعلاف، الحبوب، المكملات...", "Search feeds, grains, supplements..."));
        tvNavHome.setText(I18n.t("الرئيسية", "Home"));
        tvNavCategories.setText(I18n.t("الأقسام", "Categories"));
        tvNavMarket.setText(I18n.t("البورصة", "Market"));
        tvNavProfile.setText(I18n.t("حسابي", "Profile"));
    }

    private void setupGoogleSignIn() {
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.google_web_client_id))
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
        googleSignInLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (isFinishing() || isDestroyed()) return;
                    Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                    try {
                        GoogleSignInAccount account = task.getResult(ApiException.class);
                        if (account != null && account.getIdToken() != null) {
                            AuthCredential cred = GoogleAuthProvider.getCredential(account.getIdToken(), null);
                            FirebaseAuth.getInstance().signInWithCredential(cred)
                                    .addOnSuccessListener(authResult -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        UiKit.toast(this, I18n.t("تم تسجيل الدخول بجوجل بنجاح!", "Signed in with Google!"));
                                        loadConfigsAndAuth();
                                    })
                                    .addOnFailureListener(e -> {
                                        if (isFinishing() || isDestroyed()) return;
                                        UiKit.toast(this, "Firebase Auth: " + FirebaseRepo.errMsg(e));
                                    });
                        }
                    } catch (ApiException e) {
                        UiKit.toast(this, I18n.t("لم يكتمل تسجيل الدخول بجوجل: ", "Google sign-in failed: ") + e.getStatusCode());
                    }
                });
    }

    private void setupListeners() {
        findViewById(R.id.btnMenuDrawer).setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
        findViewById(R.id.brandCenterBox).setOnClickListener(v -> navigateTo(SEC_STORE));
        findViewById(R.id.btnFloatingCart).setOnClickListener(v -> openCartSheet());
        findViewById(R.id.btnNotifications).setOnClickListener(v -> openNotificationsDialog());
        btnLangToggle.setOnClickListener(v -> {
            I18n.toggle(this);
            recreate();
        });

        findViewById(R.id.navHome).setOnClickListener(v -> navigateTo(SEC_STORE));
        findViewById(R.id.navCategories).setOnClickListener(v -> navigateTo(SEC_CATEGORIES));
        findViewById(R.id.navMarket).setOnClickListener(v -> navigateTo(SEC_MARKET));
        findViewById(R.id.navProfile).setOnClickListener(v -> navigateTo(SEC_PROFILE));

        btnDrawerAuth.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            if (FirebaseRepo.currentUser() != null) {
                FirebaseAuth.getInstance().signOut();
                if (googleSignInClient != null) googleSignInClient.signOut();
                FirebaseRepo.resetSession();
                LocalCache.clearUserSession(this);
                tvNotifBadge.setVisibility(View.GONE);
                refreshCartBadge();
                UiKit.toast(this, I18n.t("تم تسجيل الخروج بنجاح", "Signed out"));
                rebuildDrawerMenu();
                navigateTo(SEC_STORE);
            } else {
                showAuthDialog();
            }
        });

        etGlobalSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                if (f instanceof StoreFragment) {
                    ((StoreFragment) f).applySearch(s.toString());
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void loadConfigsAndAuth() {
        FirebaseRepo.fetchPaymentConfig(new FirebaseRepo.DataCallback<Models.PaymentConfig>() {
            @Override public void onSuccess(Models.PaymentConfig data) {}
            @Override public void onError(String error) {}
        });
        FirebaseRepo.fetchExportSettings(new FirebaseRepo.DataCallback<Models.ExportSettings>() {
            @Override public void onSuccess(Models.ExportSettings data) {
                if (isFinishing() || isDestroyed()) return;
                rebuildDrawerMenu();
                Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                if (f instanceof StoreFragment) {
                    ((StoreFragment) f).syncExportBannerVisibility();
                }
            }
            @Override public void onError(String error) {}
        });
        FirebaseRepo.fetchCurrentUserProfile(new FirebaseRepo.DataCallback<Models.UserAccount>() {
            @Override
            public void onSuccess(Models.UserAccount data) {
                if (isFinishing() || isDestroyed()) return;
                rebuildDrawerMenu();
                checkUnreadNotifications();
                enforceRestoredSectionAccess();
            }
            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed()) return;
                rebuildDrawerMenu();
                enforceRestoredSectionAccess();
            }
        });
    }

    public void rebuildDrawerMenu() {
        if (drawerMenuContainer == null) return;
        drawerMenuContainer.removeAllViews();
        FirebaseUser u = FirebaseRepo.currentUser();
        if (u != null) {
            tvDrawerUserInfo.setText(u.getEmail() + " (" + FirebaseRepo.currentRole + ")");
            btnDrawerAuth.setText(I18n.t("تسجيل الخروج", "Sign Out"));
        } else {
            tvDrawerUserInfo.setText(I18n.t("زائر • سجل دخولك للمزايا الكاملة", "Guest • Sign in for full access"));
            btnDrawerAuth.setText(I18n.t("تسجيل الدخول", "Sign In"));
        }

        addDrawerItem(I18n.t("الرئيسية والمتجر", "Home & Store"), false, () -> navigateTo(SEC_STORE));
        addDrawerItem(I18n.t("أقسام الأعلاف والحبوب", "Feed & Grain Categories"), false, () -> navigateTo(SEC_CATEGORIES));
        addDrawerItem(I18n.t("بورصة الخامات اليومية (مباشر)", "Daily Commodity Market (LIVE)"), false, () -> navigateTo(SEC_MARKET));
        addDrawerItem(I18n.t("حاسبة الأعلاف وتركيب العليقة", "Feed & Ration Mixer Calc"), false, () -> navigateTo(SEC_CALC));
        addDrawerItem(I18n.t("شهادات الجودة وطلب العينات", "Quality Certs & Samples"), false, () -> navigateTo(SEC_QUALITY));
        if (FirebaseRepo.exportSettings.enabled) {
            addDrawerItem(I18n.t("بوابة التصدير الدولي B2B", "International Export Hub B2B"), true, () -> navigateTo(SEC_EXPORT));
        }
        addDrawerItem(I18n.t("حسابي وتتبع الشحنات", "My Account & Tracking"), false, () -> navigateTo(SEC_PROFILE));
        if (u != null && FirebaseRepo.isDriver()) {
            addDrawerItem(I18n.t("بوابة السائق الميداني (GPS & POD)", "Field Driver Portal"), true, () -> navigateTo(SEC_DRIVER));
        }
        if (u != null && FirebaseRepo.isStaff()) {
            addDrawerItem(I18n.t("لوحة تحكم الإدارة الشاملة", "Admin Control Center"), true, () -> navigateTo(SEC_ADMIN));
        }
        int cartCount = LocalCache.getTotalCartCount(this);
        tvDrawerCartItem = addDrawerItem(
                I18n.t("سلة المشتريات (" + cartCount + ")", "Shopping Cart (" + cartCount + ")"),
                false, this::openCartSheet);
        addDrawerItem(I18n.t("الإشعارات والرسائل", "Notifications"), false, this::openNotificationsDialog);
        addDrawerItem(I18n.t("Switch to English", "التبديل إلى العربية"), false, () -> {
            I18n.toggle(this);
            recreate();
        });
        addDrawerItem(I18n.t("سياسة الخصوصية والأمان", "Privacy & Security Policy"), false, () ->
                openUrlInExternalBrowser(getString(R.string.privacy_policy_url)));
    }

    /** Opens web links strictly in an external browser, preventing MainActivity's App Link filter from hijacking Privacy Policy. */
    public void openUrlInExternalBrowser(String url) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            Uri uri = Uri.parse(url.trim());
            Intent baseIntent = new Intent(Intent.ACTION_VIEW, uri);
            baseIntent.addCategory(Intent.CATEGORY_BROWSABLE);
            List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(baseIntent, 0);
            String myPkg = getPackageName();
            for (ResolveInfo info : resolved) {
                if (info.activityInfo != null && !myPkg.equals(info.activityInfo.packageName)) {
                    Intent ext = new Intent(Intent.ACTION_VIEW, uri);
                    ext.setPackage(info.activityInfo.packageName);
                    startActivity(ext);
                    return;
                }
            }
            startActivity(Intent.createChooser(baseIntent, I18n.t("فتح عبر المتصفح", "Open in browser")));
        } catch (ActivityNotFoundException | SecurityException e) {
            UiKit.toast(this, I18n.t("لم يتم العثور على متصفح لفتح الرابط.", "No browser found to open link."));
        }
    }

    private TextView addDrawerItem(String title, boolean highlight, Runnable action) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(ContextCompat.getColor(this, highlight ? R.color.royal_gold_bright : R.color.text_primary));
        tv.setTextSize(14f);
        tv.setBackgroundResource(highlight ? R.drawable.bg_badge_emerald : R.drawable.bg_card_luxury);
        int p = UiKit.dp(this, 13);
        tv.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(this, 8);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            action.run();
        });
        drawerMenuContainer.addView(tv);
        return tv;
    }

    private void syncChromeForSection(String section) {
        headerSearchBar.setVisibility(SEC_STORE.equals(section) ? View.VISIBLE : View.GONE);
        updateBottomNavTint(section);
    }

    public void navigateTo(String section) {
        if (SEC_PROFILE.equals(section) && FirebaseRepo.currentUser() == null) {
            showAuthDialog();
            return;
        }
        if (SEC_DRIVER.equals(section) && !FirebaseRepo.isDriver()) {
            UiKit.toast(this, I18n.t("هذه البوابة للسائقين المعتمدين والإدارة فقط.", "Drivers & staff only."));
            return;
        }
        if (SEC_ADMIN.equals(section) && !FirebaseRepo.isStaff()) {
            UiKit.toast(this, I18n.t("لوحة التحكم مخصصة للإدارة والموظفين فقط.", "Staff & admins only."));
            return;
        }
        if (SEC_EXPORT.equals(section) && !FirebaseRepo.exportSettings.enabled && !FirebaseRepo.isStaff()) {
            UiKit.toast(this, I18n.t("بوابة التصدير غير مفعلة حالياً.", "Export portal is currently disabled."));
            return;
        }

        currentSection = section;
        if (SEC_STORE.equals(section) && etGlobalSearch != null && etGlobalSearch.getText().length() > 0) {
            etGlobalSearch.setText("");
        }
        syncChromeForSection(section);

        Fragment frag;
        switch (section) {
            case SEC_CATEGORIES: frag = new CategoriesFragment(); break;
            case SEC_MARKET: frag = new MarketFragment(); break;
            case SEC_CALC: frag = new CalculatorFragment(); break;
            case SEC_QUALITY: frag = QualityFragment.newInstance(pendingSampleProduct); pendingSampleProduct = ""; break;
            case SEC_EXPORT: frag = new ExportHubFragment(); break;
            case SEC_PROFILE: frag = new ProfileFragment(); break;
            case SEC_DRIVER: frag = new DriverFragment(); break;
            case SEC_ADMIN: frag = new AdminFragment(); break;
            default: frag = StoreFragment.newInstance(pendingCategoryFilter); pendingCategoryFilter = "all"; break;
        }

        getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .replace(R.id.fragmentContainer, frag)
                .commitAllowingStateLoss();
    }

    public void openCategoryInStore(String catId) {
        pendingCategoryFilter = catId;
        navigateTo(SEC_STORE);
    }

    public void openQualitySampleWithProduct(String prodTitle) {
        pendingSampleProduct = prodTitle;
        navigateTo(SEC_QUALITY);
    }

    private void updateBottomNavTint(String sec) {
        int activeColor = ContextCompat.getColor(this, R.color.royal_gold_text);
        int dim = ContextCompat.getColor(this, R.color.text_secondary);
        setNavLabelStyle(tvNavHome, SEC_STORE.equals(sec), activeColor, dim);
        setNavLabelStyle(tvNavCategories, SEC_CATEGORIES.equals(sec), activeColor, dim);
        setNavLabelStyle(tvNavMarket, SEC_MARKET.equals(sec), activeColor, dim);
        setNavLabelStyle(tvNavProfile, SEC_PROFILE.equals(sec), activeColor, dim);
    }

    private void setNavLabelStyle(TextView tv, boolean active, int activeColor, int dimColor) {
        if (tv == null) return;
        tv.setTextColor(active ? activeColor : dimColor);
        tv.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        if (tv.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) tv.getParent();
            parent.setBackgroundResource(active ? R.drawable.bg_gold_pill : 0);
            int padV = UiKit.dp(this, 4);
            parent.setPadding(0, padV, 0, padV);
            for (int i = 0; i < parent.getChildCount(); i++) {
                View c = parent.getChildAt(i);
                if (c instanceof android.widget.ImageView) {
                    ((android.widget.ImageView) c).setColorFilter(active ? activeColor : dimColor);
                }
            }
        }
    }

    public void refreshCartBadge() {
        int count = LocalCache.getTotalCartCount(this);
        tvCartBadge.setText(count > 99 ? "99+" : String.valueOf(count));
        tvCartBadge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        if (tvDrawerCartItem != null) {
            tvDrawerCartItem.setText(I18n.t("سلة المشتريات (" + count + ")", "Shopping Cart (" + count + ")"));
        }
    }

    public void openCartSheet() {
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) return;
        if (getSupportFragmentManager().findFragmentByTag("cart_sheet") != null) return;
        CartBottomSheet sheet = new CartBottomSheet();
        sheet.show(getSupportFragmentManager(), "cart_sheet");
    }

    private void registerLiveNetworkCallback() {
        updateNetworkIndicator();
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager != null) {
                networkCallback = new ConnectivityManager.NetworkCallback() {
                    @Override public void onAvailable(@NonNull Network network) {
                        runOnUiThread(() -> setNetworkDot(true));
                    }
                    @Override public void onLost(@NonNull Network network) {
                        runOnUiThread(() -> updateNetworkIndicator());
                    }
                };
                connectivityManager.registerDefaultNetworkCallback(networkCallback);
            }
        } catch (Exception ignored) {}
    }

    private void unregisterLiveNetworkCallback() {
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) {}
            networkCallback = null;
        }
    }

    private void updateNetworkIndicator() {
        boolean online = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                NetworkCapabilities caps = active != null ? cm.getNetworkCapabilities(active) : null;
                online = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }
        } catch (Exception ignored) {}
        setNetworkDot(online);
    }

    private void setNetworkDot(boolean online) {
        if (networkStatusDot != null) {
            networkStatusDot.setBackgroundResource(online ? R.drawable.bg_status_dot_online : R.drawable.bg_status_dot_offline);
        }
    }

    public void showAuthDialog() {
        if (isFinishing() || isDestroyed()) return;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.black_room_card));
        int p = UiKit.dp(this, 18);
        root.setPadding(p, p, p, p);

        root.addView(UiKit.heading(this, I18n.t("تسجيل الدخول إلى منصة العمدة", "Sign In to Al-Omda")));
        Button btnGoogle = UiKit.goldButton(this, I18n.t("الدخول السريع بحساب جوجل (Google)", "Continue with Google"));
        root.addView(btnGoogle);

        root.addView(UiKit.divider(this));
        root.addView(UiKit.label(this, I18n.t("أو بالبريد الإلكتروني وكلمة المرور:", "Or with Email & Password:")));
        EditText etEmail = UiKit.input(this, "name@example.com", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText etPass = UiKit.input(this, "********", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(etEmail);
        root.addView(etPass);
        Button btnEmailLogin = UiKit.emeraldButton(this, I18n.t("تسجيل الدخول", "Sign In"));
        Button btnSignUp = UiKit.coloredButton(this, I18n.t("إنشاء حساب جديد", "Create Account"), 0xFF0284C7, 0xFFFFFFFF);
        Button btnForgot = UiKit.coloredButton(this, I18n.t("نسيت كلمة المرور؟", "Forgot Password?"), 0xFF475569, 0xFFFFFFFF);
        LinearLayout extraRow = UiKit.row(this);
        LinearLayout.LayoutParams halfLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        halfLp.setMarginEnd(UiKit.dp(this, 6));
        btnSignUp.setLayoutParams(halfLp);
        btnForgot.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        extraRow.addView(btnSignUp);
        extraRow.addView(btnForgot);

        root.addView(btnEmailLogin);
        root.addView(extraRow);

        AlertDialog dialog = new AlertDialog.Builder(this).setView(root).create();
        btnGoogle.setOnClickListener(v -> {
            if (dialog.isShowing()) dialog.dismiss();
            googleSignInLauncher.launch(googleSignInClient.getSignInIntent());
        });
        btnEmailLogin.setOnClickListener(v -> {
            String em = etEmail.getText().toString().trim();
            String pw = etPass.getText().toString();
            if (em.isEmpty() || pw.isEmpty()) {
                UiKit.toast(this, I18n.t("أدخل البريد وكلمة المرور", "Enter email and password"));
                return;
            }
            btnEmailLogin.setEnabled(false);
            FirebaseAuth.getInstance().signInWithEmailAndPassword(em, pw)
                    .addOnSuccessListener(res -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (dialog.isShowing()) dialog.dismiss();
                        UiKit.toast(this, I18n.t("تم تسجيل الدخول بنجاح!", "Signed in!"));
                        loadConfigsAndAuth();
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        btnEmailLogin.setEnabled(true);
                        UiKit.toast(this, FirebaseRepo.errMsg(e));
                    });
        });
        btnSignUp.setOnClickListener(v -> {
            String em = etEmail.getText().toString().trim();
            String pw = etPass.getText().toString();
            if (em.isEmpty() || !em.contains("@") || pw.length() < 6) {
                UiKit.toast(this, I18n.t("أدخل بريداً صحيحاً وكلمة مرور من 6 أحرف على الأقل", "Enter a valid email and 6+ char password"));
                return;
            }
            btnSignUp.setEnabled(false);
            FirebaseAuth.getInstance().createUserWithEmailAndPassword(em, pw)
                    .addOnSuccessListener(res -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (dialog.isShowing()) dialog.dismiss();
                        UiKit.toast(this, I18n.t("تم إنشاء الحساب وتسجيل الدخول بنجاح!", "Account created!"));
                        loadConfigsAndAuth();
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        btnSignUp.setEnabled(true);
                        UiKit.toast(this, FirebaseRepo.errMsg(e));
                    });
        });
        btnForgot.setOnClickListener(v -> {
            String em = etEmail.getText().toString().trim();
            if (em.isEmpty() || !em.contains("@")) {
                UiKit.toast(this, I18n.t("اكتب بريدك الإلكتروني أولاً لإرسال رابط الاستعادة", "Enter your email first"));
                return;
            }
            btnForgot.setEnabled(false);
            FirebaseAuth.getInstance().sendPasswordResetEmail(em)
                    .addOnSuccessListener(x -> {
                        if (isFinishing() || isDestroyed()) return;
                        btnForgot.setEnabled(true);
                        UiKit.toast(this, I18n.t("تم إرسال رابط إعادة تعيين كلمة المرور إلى بريدك.", "Password reset email sent."));
                    })
                    .addOnFailureListener(e -> {
                        if (isFinishing() || isDestroyed()) return;
                        btnForgot.setEnabled(true);
                        UiKit.toast(this, FirebaseRepo.errMsg(e));
                    });
        });
        dialog.show();
    }

    private void checkUnreadNotifications() {
        if (FirebaseRepo.currentUser() == null) return;
        FirebaseRepo.fetchNotifications(new FirebaseRepo.DataCallback<List<Models.AppNotification>>() {
            @Override
            public void onSuccess(List<Models.AppNotification> list) {
                if (isFinishing() || isDestroyed()) return;
                Set<String> readIds = LocalCache.getReadNotifs(MainActivity.this);
                int unread = 0;
                for (Models.AppNotification n : list) {
                    if (!readIds.contains(n.id)) unread++;
                }
                tvNotifBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
                tvNotifBadge.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void onError(String error) {}
        });
    }

    private void openNotificationsDialog() {
        if (isFinishing() || isDestroyed()) return;
        if (FirebaseRepo.currentUser() == null) {
            showAuthDialog();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ContextCompat.getColor(this, R.color.black_room_bg));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = UiKit.dp(this, 16);
        box.setPadding(p, p, p, p);
        box.addView(UiKit.heading(this, I18n.t("الإشعارات والرسائل", "Notifications")));
        TextView loading = UiKit.subtext(this, I18n.t("جاري التحميل...", "Loading..."));
        box.addView(loading);
        scroll.addView(box);

        AlertDialog dlg = new AlertDialog.Builder(this).setView(scroll).setPositiveButton(I18n.t("إغلاق", "Close"), null).create();
        dlg.show();

        FirebaseRepo.fetchNotifications(new FirebaseRepo.DataCallback<List<Models.AppNotification>>() {
            @Override
            public void onSuccess(List<Models.AppNotification> list) {
                if (isFinishing() || isDestroyed() || !dlg.isShowing()) return;
                box.removeView(loading);
                if (list.isEmpty()) {
                    box.addView(UiKit.subtext(MainActivity.this, I18n.t("لا توجد إشعارات حالياً.", "No notifications.")));
                    return;
                }
                Set<String> readIds = LocalCache.getReadNotifs(MainActivity.this);
                for (Models.AppNotification n : list) {
                    readIds.add(n.id);
                    LinearLayout card = UiKit.card(MainActivity.this);
                    card.addView(UiKit.heading(MainActivity.this, n.title));
                    card.addView(UiKit.subtext(MainActivity.this, n.body + (n.date.isEmpty() ? "" : "\n" + n.date)));
                    box.addView(card);
                }
                LocalCache.markNotifsRead(MainActivity.this, readIds);
                tvNotifBadge.setVisibility(View.GONE);
            }
            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed() || !dlg.isShowing()) return;
                loading.setText(error);
            }
        });
    }
}
