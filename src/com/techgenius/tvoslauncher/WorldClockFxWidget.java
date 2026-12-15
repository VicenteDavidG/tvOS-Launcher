package com.techgenius.tvoslauncher;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * World Clock & Currency Exchange (FX) widget for the Liquid Glass Home Dashboard.
 * Shows live times for configurable world cities (zero network) plus daily exchange rates
 * fetched every 6 hours from https://open.er-api.com/v6/latest/{BASE} (no API key required).
 */
final class WorldClockFxWidget {

    private static final String PREF = "home_dashboard_prefs";
    private static final String KEY_CITY_1 = "wfx_city_1";
    private static final String KEY_CITY_2 = "wfx_city_2";
    private static final String KEY_FX_BASE = "wfx_base";
    private static final String KEY_FX_TARGET = "wfx_target";
    private static final String KEY_FX_CACHE_JSON = "wfx_cache_json";
    private static final String KEY_FX_CACHE_BASE = "wfx_cache_base";
    private static final String KEY_FX_CACHE_TS = "wfx_cache_ts";
    private static final long FX_TTL_MS = 6L * 60L * 60L * 1000L; // 6 hours

    private static final ExecutorService IO = Ui.newIdlePool(1, 15L, "wfx-io");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean FETCHING = new AtomicBoolean(false);

    static final String[][] CITIES = {
        {"New York", "America/New_York"},
        {"Los Angeles", "America/Los_Angeles"},
        {"Mexico City", "America/Mexico_City"},
        {"Madrid", "Europe/Madrid"},
        {"London", "Europe/London"},
        {"Istanbul", "Europe/Istanbul"},
        {"Tokyo", "Asia/Tokyo"},
        {"Buenos Aires", "America/Argentina/Buenos_Aires"},
        {"Bogot\u00e1", "America/Bogota"},
        {"S\u00e3o Paulo", "America/Sao_Paulo"}
    };

    static final String[] CURRENCIES = {
        "USD", "EUR", "MXN", "GBP", "CAD", "BRL", "COP", "ARS", "CLP", "PEN", "TRY", "JPY"
    };

    private WorldClockFxWidget() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static int dp(Context c, float v) {
        return Math.max(1, Math.round(v * Ui.unit(c)));
    }

    private static boolean isSpanish(Context c) {
        return "es".equalsIgnoreCase(I18n.locale(c).getLanguage());
    }

    static String titleLabel(Context c) {
        return isSpanish(c) ? "Reloj y Divisas" : "World Clock & FX";
    }

    static int getCity1Idx(Context c) {
        return Math.max(0, Math.min(CITIES.length - 1, prefs(c).getInt(KEY_CITY_1, 0)));
    }

    static int getCity2Idx(Context c) {
        return Math.max(0, Math.min(CITIES.length - 1, prefs(c).getInt(KEY_CITY_2, 3)));
    }

    static String getBaseCurrency(Context c) {
        return prefs(c).getString(KEY_FX_BASE, "USD");
    }

    static String getTargetCurrency(Context c) {
        return prefs(c).getString(KEY_FX_TARGET, "MXN");
    }

    private static String formatCityTime(String tzId) {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone(tzId));
        return sdf.format(new Date());
    }

    private static JSONObject getCachedRates(Context c, String base) {
        SharedPreferences sp = prefs(c);
        if (!base.equals(sp.getString(KEY_FX_CACHE_BASE, ""))) return null;
        String raw = sp.getString(KEY_FX_CACHE_JSON, null);
        if (raw == null || raw.isEmpty()) return null;
        try {
            return new JSONObject(raw);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean needsFxFetch(Context c, String base) {
        SharedPreferences sp = prefs(c);
        if (getCachedRates(c, base) == null) return true;
        long ts = sp.getLong(KEY_FX_CACHE_TS, 0L);
        return System.currentTimeMillis() - ts >= FX_TTL_MS;
    }

    interface FxCallback {
        void onRates(JSONObject rates);
    }

    static void fetchRates(final Context c, final boolean force, final FxCallback cb) {
        final Context app = c.getApplicationContext();
        final String base = getBaseCurrency(app);
        if (!force && !needsFxFetch(app, base)) {
            final JSONObject cached = getCachedRates(app, base);
            MAIN.post(() -> cb.onRates(cached));
            return;
        }
        if (!force && !FETCHING.compareAndSet(false, true)) return;
        if (force) FETCHING.set(true);

        IO.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://open.er-api.com/v6/latest/" + base);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                if (conn.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder(8192);
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                    }
                    JSONObject root = new JSONObject(sb.toString());
                    JSONObject rates = root.optJSONObject("rates");
                    if (rates != null) {
                        prefs(app).edit()
                                .putString(KEY_FX_CACHE_BASE, base)
                                .putString(KEY_FX_CACHE_JSON, rates.toString())
                                .putLong(KEY_FX_CACHE_TS, System.currentTimeMillis())
                                .apply();
                        final JSONObject res = rates;
                        MAIN.post(() -> cb.onRates(res));
                        return;
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
                FETCHING.set(false);
            }
            final JSONObject fallback = getCachedRates(app, base);
            MAIN.post(() -> cb.onRates(fallback));
        });
    }

    static View createWorldClockFxWidgetCard(final MainActivity host) {
        final FrameLayout card = HomeDashboard.createBaseGlassCard(host, 0xFF10B981);

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(host);
        head.addView(dot, new LinearLayout.LayoutParams(dp(host, 6), dp(host, 6)));
        TextView headerTitle = new TextView(host);
        HomeDashboard.styleUnifiedWidgetHeader(host, dot, headerTitle, titleLabel(host));
        head.addView(headerTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(host);
        badge.setText("\uD83C\uDF0D");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        head.addView(badge);

        col.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2 world cities row
        LinearLayout clocksRow = new LinearLayout(host);
        clocksRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(host, 4);

        final TextView c1Tv = new TextView(host);
        c1Tv.setTextColor(0xF0FFFFFF);
        c1Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        c1Tv.setTypeface(Ui.font(host, "semibold"));
        c1Tv.setSingleLine(true);
        c1Tv.setEllipsize(TextUtils.TruncateAt.END);

        final TextView c2Tv = new TextView(host);
        c2Tv.setTextColor(0xD8FFFFFF);
        c2Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        c2Tv.setTypeface(Ui.font(host, "semibold"));
        c2Tv.setGravity(Gravity.END);
        c2Tv.setSingleLine(true);
        c2Tv.setEllipsize(TextUtils.TruncateAt.END);

        clocksRow.addView(c1Tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        clocksRow.addView(c2Tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(clocksRow, crlp);

        View div = new View(host);
        div.setBackgroundColor(0x24FFFFFF);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(host, 1)));
        dlp.topMargin = dp(host, 5);
        dlp.bottomMargin = dp(host, 5);
        col.addView(div, dlp);

        final TextView fxTv = new TextView(host);
        fxTv.setTextColor(0xFF6EE7B7);
        fxTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        fxTv.setTypeface(Ui.font(host, "semibold"));
        fxTv.setSingleLine(true);
        fxTv.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(fxTv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Runnable bindCard = () -> {
            int i1 = getCity1Idx(host);
            int i2 = getCity2Idx(host);
            c1Tv.setText(CITIES[i1][0] + " " + formatCityTime(CITIES[i1][1]));
            c2Tv.setText(CITIES[i2][0] + " " + formatCityTime(CITIES[i2][1]));

            String base = getBaseCurrency(host);
            String target = getTargetCurrency(host);
            JSONObject cached = getCachedRates(host, base);
            if (cached != null && cached.has(target)) {
                double rate = cached.optDouble(target, Double.NaN);
                if (!Double.isNaN(rate)) {
                    fxTv.setText(String.format(Locale.US, "1 %s = %.2f %s", base, rate, target));
                }
            } else {
                fxTv.setText(base + " \u2192 " + target + " \u2026");
            }
            if (needsFxFetch(host, base)) {
                fetchRates(host, false, rates -> {
                    if (rates != null && rates.has(target)) {
                        double r = rates.optDouble(target, Double.NaN);
                        if (!Double.isNaN(r)) {
                            fxTv.setText(String.format(Locale.US, "1 %s = %.2f %s", base, r, target));
                        }
                    }
                });
            }
        };

        bindCard.run();
        HomeDashboard.registerCardRefresher(card, bindCard);

        card.setOnClickListener(v -> showWorldClockFxModal(host, bindCard));
        return card;
    }

    static void showWorldClockFxModal(final MainActivity host, final Runnable onUpdated) {
        final Dialog d = HomeDashboard.createNativeGlassDialog(host);
        final LinearLayout panel = HomeDashboard.createModalContainer(host, dp(host, 600));
        final boolean es = isSpanish(host);

        LinearLayout hdr = new LinearLayout(host);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(host);
        titleTv.setText("\uD83C\uDF0D  " + titleLabel(host));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleTv.setTypeface(Ui.font(host, "semibold"));
        hdr.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView refreshBtn = HomeDashboard.createActionPill(host, es ? "Actualizar" : "Refresh");
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.setMarginEnd(dp(host, 8));
        hdr.addView(refreshBtn, rlp);

        TextView closeBtn = HomeDashboard.createActionPill(host, es ? "Cerrar" : "Close");
        closeBtn.setOnClickListener(v -> d.dismiss());
        hdr.addView(closeBtn);
        panel.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Selector buttons
        LinearLayout cfgRow = new LinearLayout(host);
        cfgRow.setOrientation(LinearLayout.HORIZONTAL);
        cfgRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams cfglp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cfglp.topMargin = dp(host, 12);

        final TextView c1Btn = HomeDashboard.createActionPill(host, "");
        final TextView c2Btn = HomeDashboard.createActionPill(host, "");
        final TextView baseBtn = HomeDashboard.createActionPill(host, "");
        final TextView tgtBtn = HomeDashboard.createActionPill(host, "");

        int gap = dp(host, 6);
        for (TextView b : new TextView[] {c1Btn, c2Btn, baseBtn}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.setMarginEnd(gap);
            cfgRow.addView(b, blp);
        }
        cfgRow.addView(tgtBtn);
        panel.addView(cfgRow, cfglp);

        final LinearLayout contentCol = new LinearLayout(host);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(host);
        sv.addView(contentCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(host, 220));
        svlp.topMargin = dp(host, 12);
        panel.addView(sv, svlp);

        final Runnable[] renderModal = new Runnable[1];
        renderModal[0] = () -> {
            int i1 = getCity1Idx(host);
            int i2 = getCity2Idx(host);
            String base = getBaseCurrency(host);
            String tgt = getTargetCurrency(host);

            c1Btn.setText("1: " + CITIES[i1][0]);
            c2Btn.setText("2: " + CITIES[i2][0]);
            baseBtn.setText((es ? "Base: " : "Base: ") + base);
            tgtBtn.setText((es ? "Destino: " : "Target: ") + tgt);

            contentCol.removeAllViews();
            for (int idx : new int[] {i1, i2}) {
                TextView tv = new TextView(host);
                tv.setText("\uD83D\uDD52  " + CITIES[idx][0] + "   \u2014   " + formatCityTime(CITIES[idx][1]));
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                tv.setTypeface(Ui.font(host, "semibold"));
                tv.setPadding(0, dp(host, 4), 0, dp(host, 4));
                contentCol.addView(tv);
            }

            View div = new View(host);
            div.setBackgroundColor(0x28FFFFFF);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(host, 1)));
            dlp.topMargin = dp(host, 8);
            dlp.bottomMargin = dp(host, 8);
            contentCol.addView(div, dlp);

            JSONObject rates = getCachedRates(host, base);
            if (rates != null) {
                for (String cur : new String[] {tgt, "USD", "EUR", "MXN", "GBP"}) {
                    if (cur.equals(base) || !rates.has(cur)) continue;
                    double r = rates.optDouble(cur, Double.NaN);
                    if (Double.isNaN(r)) continue;
                    TextView tv = new TextView(host);
                    tv.setText(String.format(Locale.US, "\uD83D\uDCB1  1 %s  =  %.2f %s", base, r, cur));
                    tv.setTextColor(cur.equals(tgt) ? 0xFF6EE7B7 : 0xD8FFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, cur.equals(tgt) ? 15.5f : 13f);
                    tv.setTypeface(Ui.font(host, cur.equals(tgt) ? "semibold" : "regular"));
                    tv.setPadding(0, dp(host, 3), 0, dp(host, 3));
                    contentCol.addView(tv);
                }
            } else {
                TextView loading = new TextView(host);
                loading.setText(es ? "Cargando tipos de cambio..." : "Loading exchange rates...");
                loading.setTextColor(0x99FFFFFF);
                contentCol.addView(loading);
            }
        };
        renderModal[0].run();

        c1Btn.setOnClickListener(v -> {
            prefs(host).edit().putInt(KEY_CITY_1, (getCity1Idx(host) + 1) % CITIES.length).apply();
            renderModal[0].run();
            if (onUpdated != null) onUpdated.run();
        });
        c2Btn.setOnClickListener(v -> {
            prefs(host).edit().putInt(KEY_CITY_2, (getCity2Idx(host) + 1) % CITIES.length).apply();
            renderModal[0].run();
            if (onUpdated != null) onUpdated.run();
        });
        baseBtn.setOnClickListener(v -> {
            String cur = getBaseCurrency(host);
            int idx = 0;
            for (int i = 0; i < CURRENCIES.length; i++) if (CURRENCIES[i].equals(cur)) idx = i;
            String next = CURRENCIES[(idx + 1) % CURRENCIES.length];
            prefs(host).edit().putString(KEY_FX_BASE, next).apply();
            renderModal[0].run();
            fetchRates(host, true, r -> {
                renderModal[0].run();
                if (onUpdated != null) onUpdated.run();
            });
        });
        tgtBtn.setOnClickListener(v -> {
            String cur = getTargetCurrency(host);
            int idx = 0;
            for (int i = 0; i < CURRENCIES.length; i++) if (CURRENCIES[i].equals(cur)) idx = i;
            String next = CURRENCIES[(idx + 1) % CURRENCIES.length];
            prefs(host).edit().putString(KEY_FX_TARGET, next).apply();
            renderModal[0].run();
            if (onUpdated != null) onUpdated.run();
        });
        refreshBtn.setOnClickListener(v -> fetchRates(host, true, r -> {
            renderModal[0].run();
            if (onUpdated != null) onUpdated.run();
        }));

        HomeDashboard.presentNativeGlassDialog(host, d, panel);
        d.setOnDismissListener(dialog -> {
            HomeDashboard.clearActiveDialogRef(d);
            if (onUpdated != null) onUpdated.run();
        });
        closeBtn.requestFocus();
    }
}
