package com.jojo.gh.arabic.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * سجل ملفات تعريف الألعاب المدعومة والقادمة في منصة R.D.AV Multi-Game Localization Hub.
 * يدعم السجل السحابي الهجين:
 *   1. جلب أحدث نسخة من catalog.json من GitHub Raw في الخلفية.
 *   2. حفظ نسخة كاش محلية في SharedPreferences للعمل بدون إنترنت.
 *   3. الاحتفاظ بالقائمة المدمجة كـ Fallback نهائي.
 */
public final class GameProfileRegistry {

    private static final String PREFS_CLOUD_CATALOG = "rdav_cloud_catalog_prefs";
    private static final String KEY_CATALOG_JSON = "catalog_json";
    private static final ExecutorService CATALOG_EXECUTOR = Executors.newSingleThreadExecutor();

    private static List<GameProfile> cachedProfiles;
    private static List<GameProfile> hardcodedFallback;

    private GameProfileRegistry() {
    }

    public static String getCloudCatalogUrl() {
        String repo = SecretVault.githubRepo();
        if (repo == null || repo.trim().isEmpty()) {
            repo = "fgfasff-ux/JoJo-GH-Arabic-Launcher";
        }
        return "https://raw.githubusercontent.com/" + repo.trim() + "/main/catalog.json";
    }

    public static synchronized void initFromCache(Context context) {
        List<GameProfile> fallback = getHardcodedFallbackProfiles();
        if (context == null) {
            cachedProfiles = fallback;
            return;
        }
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_CLOUD_CATALOG, Context.MODE_PRIVATE);
            String rawJson = prefs.getString(KEY_CATALOG_JSON, "");
            if (rawJson != null && !rawJson.trim().isEmpty()) {
                List<GameProfile> merged = mergeCatalogJson(rawJson, fallback);
                if (!merged.isEmpty()) {
                    cachedProfiles = Collections.unmodifiableList(merged);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
        cachedProfiles = fallback;
    }

    public static void refreshFromCloudAsync(Context context, Runnable onUpdatedOnMainThread) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        CATALOG_EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String baseUrl = getCloudCatalogUrl();
                String sep = baseUrl.contains("?") ? "&" : "?";
                URL url = new URL(baseUrl + sep + "t=" + System.currentTimeMillis());
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setRequestProperty("Expires", "0");
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "RDAV-Launcher/" + LauncherConfig.APP_VERSION);

                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                }
                String rawJson = sb.toString().trim();
                List<GameProfile> merged = mergeCatalogJson(rawJson, getHardcodedFallbackProfiles());
                if (merged.isEmpty()) {
                    return;
                }
                appCtx.getSharedPreferences(PREFS_CLOUD_CATALOG, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_CATALOG_JSON, rawJson)
                        .apply();
                appCtx.getSharedPreferences("rdav_manifest_cache", Context.MODE_PRIVATE)
                        .edit()
                        .clear()
                        .apply();

                synchronized (GameProfileRegistry.class) {
                    cachedProfiles = Collections.unmodifiableList(merged);
                }
                if (onUpdatedOnMainThread != null) {
                    new Handler(Looper.getMainLooper()).post(onUpdatedOnMainThread);
                }
            } catch (Throwable ignored) {
                // Silent fallback to local cache or hardcoded profiles
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    public static synchronized List<GameProfile> getAllProfiles() {
        if (cachedProfiles == null) {
            cachedProfiles = getHardcodedFallbackProfiles();
        }
        return cachedProfiles;
    }

    private static synchronized List<GameProfile> getHardcodedFallbackProfiles() {
        if (hardcodedFallback == null) {
            List<GameProfile> list = new ArrayList<>();

            // 1) JoJo's Bizarre Adventure: Golden Hymn (مكتمل وجاهز 100%)
            list.add(new GameProfile(
                    "jojo_golden_hymn",
                    LauncherConfig.APP_TITLE,
                    "الرياح الذهبية",
                    LauncherConfig.APP_SUBTITLE,
                    LauncherConfig.GAME_PACKAGE,
                    LauncherConfig.COL_ACCENT,
                    LauncherConfig.COL_PURPLE,
                    R.drawable.ic_jojo_game,
                    R.drawable.bg_promo_poster,
                    R.raw.bg_promo,
                    SecretVault.githubRepo(),
                    LauncherConfig.MANIFEST_URL,
                    "", // يُكتشف تلقائياً من أحدث Pre-release (manifest_beta.json) على GitHub
                    PatchStrategy.FAIRYGUI_FORCE,
                    LauncherConfig.TARGET_GAME_VERSION_NAME,
                    LauncherConfig.TARGET_GAME_VERSION_CODE,
                    "v3.0",
                    false,
                    LauncherConfig.STAT_LINES,
                    LauncherConfig.STAT_SCOPE,
                    LauncherConfig.STAT_COMPAT,
                    LauncherConfig.STAT_SAFETY,
                    "Wanda Cinemas Games",
                    "4.5 ★",
                    "+1,000,000",
                    "كوّن فريق أحلامك من 6 أجيال من أبطال جوجو في لعبة تقمص الأدوار الرسمية ثلاثية الأبعاد بقدرات الستاند الاستراتيجية.",
                    15967,
                    Arrays.asList(
                            "https://play-lh.googleusercontent.com/sX0IfnPvBEkkbMyWNSmJXPcj27eOo1F4F0d-KS9M7P9PbAZ-CP5kF6wZ1cNmN9kjhgLrDmobgSl51Slju4k=w1280",
                            "https://play-lh.googleusercontent.com/3lFDQrOHr4DZQEZ2l6GcRHjXkF542QeUh9lsDHZwXY9wRgJy4fgum6-zS-sOb-ksKF_TiW_Q8X7HFyYBsah2444=w1280",
                            "https://play-lh.googleusercontent.com/mn13tXbk-iHbDbwytDiBLRVnfCCtr681FmWaeDfdMiW0zjQX7_oNMflCSU6lDgsCniQT1Ew3GtDnS7_qp43UPVM=w1280",
                            "https://play-lh.googleusercontent.com/etYOzTQapiFlDotsBtpLm5iEQAuebR080a7bRM27-6khwBvR8TuYr_zwkyt1WwPoAnM-TGuQI62xmyd9EZdBXbk=w1280",
                            "https://play-lh.googleusercontent.com/sSV8sh5pwKcaW3XKh461y7GCtXzQO0gRq3gIMqXV6s05zMD7DjfhPZyXJdpqw9hjuH3lLvr5kmZKHktMsqYpIKY=w1280",
                            "https://play-lh.googleusercontent.com/i28I5vhCpF5rWH4FhzgjZx_68k_v51VZB15fX91DN9OrdA5staX-J26MN8P8UoXY75_Xqk1cFryw43WaLfYUocc=w1280"
                    ),
                    "84a4242904daf457"
            ));

            // 2) Dragon Ball Legends — جاهز بالكامل للاختبار السري (Beta Mode) وقريباً للجمهور العام
            list.add(new GameProfile(
                    "dragon_ball_legends",
                    "Dragon Ball Legends",
                    "دراغون بول ليجندز",
                    "تحديث تعريب دراغون بول ليجندز — القوائم والقدرات والمهارات بالعربية الفصحى",
                    "com.bandainamcoent.dblegends_ww",
                    Color.parseColor("#F97316"),
                    Color.parseColor("#2563EB"),
                    R.drawable.ic_dbl_coming_soon,
                    R.drawable.bg_dbl_banner,
                    0,
                    SecretVault.dblGithubRepo(),
                    "https://github.com/fgfasff-ux/DBL-Arabic-Launcher/releases/download/v0.6.11-beta.1/manifest_beta.json",
                    "https://github.com/fgfasff-ux/DBL-Arabic-Launcher/releases/download/v0.6.11-beta.1/manifest_beta.json",
                    PatchStrategy.ASSET_REPLACE,
                    "6.33.0",
                    457L,
                    "v0.6.11-beta.1",
                    false,
                    "120,954 نصاً معرّباً (القوائم + المهارات + 1,754 حزمة قصة + 16 واجهة)",
                    "القوائم والقدرات والمهارات وحوارات القصة والأزرار الرسومية",
                    "متوافق 100% مع الإصدار 6.33.0 (#457 • ContentsVersion 578737)",
                    "🛡 حارس أمان ذكي (APK + OTA) ✓",
                    "Bandai Namco Entertainment Inc.",
                    "4.4 ★",
                    "+50,000,000",
                    "لعبة قتال أكشن ثلاثية الأبعاد مستوحاة من أنمي دراغون بول — تعريب كامل 100% مع دعم المزامنة الذكية OTA.",
                    75770,
                    Arrays.asList(
                            "https://play-lh.googleusercontent.com/tYOT4BBXdLB3BNrm2J5OPuvAfzI8mOOeZgjaWe0g28KvBGEZfy5zNFDaWs3dpzhtyl99UdohGZnJNp9O6mnvsg=w1280",
                            "https://play-lh.googleusercontent.com/bfLlgVepSPyOmeYzv3I2OiUUh39F8F1FrbpBWjHoOvn9LWkxxjtPNY_VeFpdySjvARkQO12o0rCYldsQYTvN=w1280",
                            "https://play-lh.googleusercontent.com/irI0arp-7j0J9KoPJ7Loj0e0U1uS5wSq8qHeb7NBrBaoREfiipmRkakRwkyTQ_38u_V2ByKu1HeTC8cjRAGv=w1280",
                            "https://play-lh.googleusercontent.com/gbtaT0Xa3ATTJXr6AVSPqZS7ccZvPKwmchXYmDEulzQaTgz39ANcgy09qOWqvKy1xyBVZZQBoH7-EMoj8PWc3g=w1280",
                            "https://play-lh.googleusercontent.com/pCKU5GWs4RX0McQasXHEWnecMyU-o9Rw_x-zuYcE1RHG1upMXC7zLkVg-J_0cSHKaLP9Inr60jaDx1F0f1zX=w1280",
                            "https://play-lh.googleusercontent.com/-_OXA0ZqN-HRrmgia_KUJPpzoGsXwhbXcYomRWptThMS9DJ_-8i6orlGnbAxogfJGs5IboAyM2x-meeSmEyg8A=w1280"
                    ),
                    "48dccefe894d7951"
            ));

            // 3) BrownDust II — جاهز للاختبار السري (Beta Mode) مع فك تشفير قواعد Data/t وحزم UnityCache ومطابقة الحجم بالبايت
            list.add(new GameProfile(
                    "browndust2",
                    "BrownDust II",
                    "براون داست 2",
                    "تحديث تعريب براون داست 2 — القوائم والمهارات والقصص والواجهات بالعربية الفصحى",
                    "com.neowizgames.game.browndust2",
                    Color.parseColor("#DCB560"),
                    Color.parseColor("#1D4E68"),
                    R.drawable.ic_bd2_game,
                    R.drawable.bg_bd2_banner,
                    0,
                    SecretVault.bd2GithubRepo(),
                    SecretVault.bd2ManifestUrl(),
                    SecretVault.bd2BetaManifestUrl(),
                    PatchStrategy.ASSET_REPLACE,
                    "2.39.10",
                    239010L,
                    "v0.2.0-beta.1",
                    false,
                    "حقن خفيف فوري عبر browndust2_ar.json (84 قاعدة Data/t • 198,185 نصاً)",
                    "القوائم والمهارات والمهام والقصص والواجهات الرسومية",
                    "متوافق مع الإصدار 2.39.10 (مطابقة الحجم بالبايت 100%)",
                    "🛡 نسخة احتياطية تلقائية + حفظ الطابع الزمني ✓",
                    "NEOWIZ",
                    "3.7 ★",
                    "+1,000,000",
                    "لعبة تقمص أدوار تكتيكية برسومات ثنائية الأبعاد فائقة الجودة — تعريب عربي فصيح مع فك وإعادة تشفير قواعد Data/t ومطابقة الحجم بالبايت.",
                    198185,
                    Arrays.asList(
                            "https://play-lh.googleusercontent.com/7lCh_1239q1DCsPUA0YKqusSvL325zcszv-J39phkExq7oJCYTGSXQyk5H3XEfCJbjyetBXzfhS_bxgQHEAkFw=w1280",
                            "https://play-lh.googleusercontent.com/icPQtq_YU75-LXWyLzrag3FEkU_cfUf5tDW0cTVaXrGp1ZP89GV3iFGiDCFkQHCkstOZrfwonZLy3Pa23YVLj44=w1280",
                            "https://play-lh.googleusercontent.com/KXEQHmssVkYEUaDDIm3JJ5JgXvZceMsNTtjEymtaEQYisJ5wydgwSr8UiJntokgPh-aMghOPxVdFZapWKuLRRg=w1280",
                            "https://play-lh.googleusercontent.com/60bxXyxq3JFvLfq4_UsQwbbi6M-6MZqQ2ahBuwzmYJz4VG8BEbs53MVk7r1dqCAJ0A-5wfCtUBtLkW6rhMiC8A=w1280",
                            "https://play-lh.googleusercontent.com/rV20oa51fsgt1D7iLqI0nByWq2eJbkKSkeoDLG4bKF38WW4xrP22x27Lbbu5Wp2o3lkseMjqcaHjMXQB5fin7w=w1280"
                    ),
                    "ccb7e1c6d1e2369b"
            ));

            // 4) NTE: Neverness to Everness — محرك Unreal Engine 5.6 (حزمة تراكب مشفّرة pakchunk0-Android_ASTC_99_P.pak)
            list.add(new GameProfile(
                    "nte",
                    "NTE: Neverness to Everness",
                    "نيفرنس تو إيفرنس",
                    "تحديث تعريب NTE: Neverness to Everness — تعريب عربي فصيح عبر حزمة تراكب UE5 Pak v12 المشفّرة",
                    "com.hottagames.nte",
                    Color.parseColor("#A855F7"),
                    Color.parseColor("#0E7490"),
                    R.drawable.ic_nte_game,
                    R.drawable.bg_nte_banner,
                    0,
                    SecretVault.nteGithubRepo(),
                    SecretVault.nteManifestUrl(),
                    SecretVault.nteBetaManifestUrl(),
                    PatchStrategy.UE5_PAK_OVERLAY,
                    "1.5.1.91915",
                    32L,
                    "v0.1.0-beta.1",
                    false,
                    "تعريب كامل نصوص NTE (121,553 قيداً • 99,036 نصاً فريداً) + توقيع العربية (تعريب RDAV)",
                    "القوائم والإعدادات والمهارات والعناصر والمهام وحوارات القصة",
                    "متوافق 100% مع الإصدار 1.5.1.91915 (UE 5.6 • Pak v12 + IoStore v8)",
                    "🛡 حزمة تراكب آمنة (99_P.{pak,utoc,ucas}) دون تعديل الملفات الأصلية ✓",
                    "N2E",
                    "4.6 ★",
                    "+5,000,000",
                    "لعبة تقمص أدوار وعالم مفتوح خارق للطبيعة بمحرك Unreal Engine 5 — تعريب عربي فصيح مع دعم كامل للخطوط العربية واتجاه RTL.",
                    99036,
                    Arrays.asList(
                            "https://play-lh.googleusercontent.com/kPbuoflxFoAfsbEZ8i0Lqh10vDPJg_LQuCSFG4oXG7ykpAPgSsXi_Ueur-2ooH6XLcuenEfVn3McVzFy2Q3jbg=w1280",
                            "https://play-lh.googleusercontent.com/hWbvgvH0n_x8cYOwtLJ4H6DGqIpmhe9m-wHwB_Eus3Z5qemHKcH1j4NTKe8XEM9nDkJBVJEEESw6zHJzw-Tw=w1280",
                            "https://play-lh.googleusercontent.com/z08S755xgkeoe_PpmZuttgY6ohSSJPLOXm0pn5yMvaBIu5uhbU6A-_FCh8rCn5l0Eu9RZafRWovbhG5rM1HvenA=w1280",
                            "https://play-lh.googleusercontent.com/p1nwZdv34rEeegd8uTiqPU8hpRLLjcK5Rk2RA_zcZ3x15PEFmyyjCq3re-9u4RcdA48ffUw9DBFCMOG4Cbts-y8=w1280",
                            "https://play-lh.googleusercontent.com/3ytgnH8NdbUDrjJpfxY1QToBf2oISCPWSZPRERdNmnspeSCkDQ61fUz-rnZfR9fznBzVUCQQtAqyar5319tlXws=w1280",
                            "https://play-lh.googleusercontent.com/bPCjjR5-lmEMeARSAjdQHZPMKina6E03uCIdBwJCl8yeVCn1CTMUjbiw9xlz1W9HASsRb1acaXaSA-rNGSnS8Q=w1280"
                    ),
                    "9e54b1c7a8d2f304"
            ));

            hardcodedFallback = Collections.unmodifiableList(list);
        }
        return hardcodedFallback;
    }

    private static List<GameProfile> mergeCatalogJson(String rawJson, List<GameProfile> fallbackList) {
        List<GameProfile> result = new ArrayList<>();
        try {
            String trimmed = rawJson.trim();
            JSONArray arr;
            if (trimmed.startsWith("[")) {
                arr = new JSONArray(trimmed);
            } else {
                JSONObject root = new JSONObject(trimmed);
                arr = root.optJSONArray("games");
            }
            if (arr == null || arr.length() == 0) {
                return result;
            }

            Map<String, GameProfile> byId = new LinkedHashMap<>();
            for (GameProfile p : fallbackList) {
                byId.put(p.id, p);
            }

            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String id = obj.optString("id", "").trim();
                String pkg = obj.optString("package_name", "").trim();
                if (id.isEmpty() || pkg.isEmpty()) {
                    continue;
                }

                GameProfile base = byId.remove(id);
                String titleAr = obj.optString("title_ar", "").trim();
                String title = obj.optString("title", "").trim();
                if (title.isEmpty()) {
                    title = base != null ? base.title : (!titleAr.isEmpty() ? titleAr : id);
                }
                if (titleAr.isEmpty()) {
                    titleAr = base != null ? base.arabicTitle : title;
                }
                String subtitle = obj.optString("subtitle", "").trim();
                if (subtitle.isEmpty()) {
                    subtitle = base != null ? base.subtitle : ("تعريب " + titleAr);
                }

                PatchStrategy strategy = parseStrategy(
                        obj.optString("strategy", ""),
                        base != null ? base.patchStrategy : PatchStrategy.ASSET_REPLACE
                );
                String targetVer = obj.optString("target_version", "").trim();
                if (targetVer.isEmpty() && base != null) {
                    targetVer = base.targetGameVersionName;
                }
                long targetCode = obj.has("target_version_code")
                        ? obj.optLong("target_version_code", base != null ? base.targetGameVersionCode : 1L)
                        : (base != null ? base.targetGameVersionCode : 1L);

                String manifestUrl = obj.optString("manifest_url", "").trim();
                if (manifestUrl.isEmpty() && base != null) {
                    manifestUrl = base.manifestUrl;
                }
                String betaManifestUrl = obj.optString("beta_manifest_url", "").trim();
                if (betaManifestUrl.isEmpty() && base != null) {
                    betaManifestUrl = base.betaManifestUrl;
                }
                String githubRepo = obj.optString("github_repo", "").trim();
                if (githubRepo.isEmpty() && base != null) {
                    githubRepo = base.githubRepo;
                }

                String status = obj.optString("status", "").trim().toLowerCase();
                boolean comingSoon;
                if ("active".equals(status)) {
                    comingSoon = false;
                } else if ("coming_soon".equals(status) || "beta".equals(status)) {
                    comingSoon = true;
                } else {
                    comingSoon = base != null && base.comingSoon;
                }

                String patchVer = obj.optString("patch_version", "").trim();
                if (patchVer.isEmpty() && base != null) {
                    patchVer = base.patchVersionLabel;
                }
                String iconUrl = obj.optString("icon_url", "").trim();
                String bannerUrl = obj.optString("banner_url", "").trim();
                boolean strictVersionLock = obj.optBoolean("strict_version_lock", base != null && base.strictVersionLock);

                int accentColor = parseColorOrDefault(
                        obj.optString("accent_color", ""),
                        base != null ? base.accentColor : Color.parseColor("#38BDF8")
                );
                int secondaryColor = parseColorOrDefault(
                        obj.optString("secondary_color", ""),
                        base != null ? base.secondaryColor : Color.parseColor("#1E293B")
                );

                result.add(new GameProfile(
                        id,
                        title,
                        titleAr,
                        subtitle,
                        pkg,
                        accentColor,
                        secondaryColor,
                        base != null ? base.iconRes : 0,
                        base != null ? base.bannerRes : 0,
                        base != null ? base.promoVideoRes : 0,
                        githubRepo,
                        manifestUrl,
                        betaManifestUrl,
                        strategy,
                        targetVer,
                        targetCode,
                        patchVer,
                        comingSoon,
                        obj.optString("stat_lines", base != null ? base.statLines : "تعريب عربي فصيح متكامل"),
                        obj.optString("stat_scope", base != null ? base.statScope : "القوائم والمهارات والقصص"),
                        obj.optString("stat_compat", base != null ? base.statCompat : ("متوافق مع الإصدار " + targetVer)),
                        obj.optString("stat_safety", base != null ? base.statSafety : "🛡 نسخة احتياطية تلقائية ✓"),
                        obj.optString("developer", base != null ? base.defaultStoreDeveloper : ""),
                        obj.optString("score", base != null ? base.defaultStoreScore : ""),
                        obj.optString("installs", base != null ? base.defaultStoreInstalls : ""),
                        obj.optString("summary", base != null ? base.defaultStoreSummary : subtitle),
                        base != null ? base.defaultTranslatedStrings : 0,
                        base != null ? base.defaultScreenshotsUrls : Collections.emptyList(),
                        base != null ? base.defaultScreenshotsHash : "",
                        iconUrl,
                        bannerUrl,
                        status.isEmpty() ? (comingSoon ? "coming_soon" : "active") : status,
                        strictVersionLock
                ));
            }

            // Preserve any remaining hardcoded profiles not listed in catalog.json
            result.addAll(byId.values());
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
        return result;
    }

    private static PatchStrategy parseStrategy(String raw, PatchStrategy fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return PatchStrategy.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static int parseColorOrDefault(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Color.parseColor(hex.trim());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    public static GameProfile getDefaultProfile() {
        return getAllProfiles().get(0);
    }

    public static GameProfile findById(String id) {
        if (id != null) {
            for (GameProfile p : getAllProfiles()) {
                if (id.equals(p.id)) {
                    return p;
                }
            }
        }
        return getDefaultProfile();
    }
}
