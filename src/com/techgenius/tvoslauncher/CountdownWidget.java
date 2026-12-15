package com.techgenius.tvoslauncher;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Countdown widget ("Cuenta regresiva" / "Countdown") for the Liquid Glass Home Dashboard.
 * Tracks upcoming household events (birthdays, trips, holidays) locally with zero network usage
 * and 0% idle CPU. Displays the nearest upcoming event with a bold day counter and progress bar.
 */
final class CountdownWidget {

    private static final String PREF = "home_dashboard_prefs";
    private static final String KEY_EVENTS = "countdown_events_json";

    private CountdownWidget() {
    }

    static final class Event {
        final String title;
        final String dateStr; // yyyy-MM-dd
        final long createdMs;

        Event(String title, String dateStr, long createdMs) {
            this.title = title != null ? title.trim() : "";
            this.dateStr = dateStr != null ? dateStr.trim() : "";
            this.createdMs = createdMs;
        }

        int daysRemaining() {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                sdf.setLenient(false);
                Date target = sdf.parse(dateStr);
                if (target == null) return Integer.MAX_VALUE;
                Calendar today = Calendar.getInstance();
                today.set(Calendar.HOUR_OF_DAY, 0);
                today.set(Calendar.MINUTE, 0);
                today.set(Calendar.SECOND, 0);
                today.set(Calendar.MILLISECOND, 0);

                Calendar tgt = Calendar.getInstance();
                tgt.setTime(target);
                tgt.set(Calendar.HOUR_OF_DAY, 0);
                tgt.set(Calendar.MINUTE, 0);
                tgt.set(Calendar.SECOND, 0);
                tgt.set(Calendar.MILLISECOND, 0);

                long diffMs = tgt.getTimeInMillis() - today.getTimeInMillis();
                return (int) Math.round(diffMs / 86_400_000.0);
            } catch (Throwable ignored) {
                return Integer.MAX_VALUE;
            }
        }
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
        return isSpanish(c) ? "Cuenta regresiva" : "Countdown";
    }

    static List<Event> loadEvents(Context c) {
        List<Event> out = new ArrayList<>();
        String raw = prefs(c).getString(KEY_EVENTS, "");
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String t = o.optString("t", "").trim();
                String d = o.optString("d", "").trim();
                long cr = o.optLong("c", System.currentTimeMillis());
                if (!t.isEmpty() && !d.isEmpty()) out.add(new Event(t, d, cr));
            }
        } catch (Throwable ignored) { }
        Collections.sort(out, Comparator.comparingInt(Event::daysRemaining));
        return out;
    }

    static void saveEvents(Context c, List<Event> events) {
        JSONArray arr = new JSONArray();
        if (events != null) {
            for (Event e : events) {
                if (e == null || e.title.isEmpty() || e.dateStr.isEmpty()) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("t", e.title);
                    o.put("d", e.dateStr);
                    o.put("c", e.createdMs);
                    arr.put(o);
                } catch (Throwable ignored) { }
            }
        }
        prefs(c).edit().putString(KEY_EVENTS, arr.toString()).apply();
    }

    private static String formatDays(Context c, int days) {
        boolean es = isSpanish(c);
        if (days == 0) return es ? "\u00a1Hoy!" : "Today!";
        if (days == 1) return es ? "Ma\u00f1ana" : "Tomorrow";
        if (days < 0) return es ? ("Hace " + (-days) + "d") : ((-days) + "d ago");
        return es ? (days + " d\u00edas") : (days + " days");
    }

    private static Event findNearestUpcoming(List<Event> events) {
        Event fallback = null;
        for (Event e : events) {
            int d = e.daysRemaining();
            if (d == Integer.MAX_VALUE) continue;
            if (d >= 0) return e;
            fallback = e;
        }
        return fallback;
    }

    static View createCountdownWidgetCard(final MainActivity host) {
        final FrameLayout card = HomeDashboard.createBaseGlassCard(host, 0xFFA855F7);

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

        final TextView dateBadge = new TextView(host);
        dateBadge.setTextColor(0xD8D8B4FE);
        dateBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
        dateBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dateBadge.setSingleLine(true);
        head.addView(dateBadge);

        col.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView daysTv = new TextView(host);
        daysTv.setTextColor(Color.WHITE);
        daysTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        daysTv.setTypeface(Ui.font(host, "semibold"));
        daysTv.setSingleLine(true);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(host, 4);
        col.addView(daysTv, dlp);

        final TextView eventNameTv = new TextView(host);
        eventNameTv.setTextColor(0xCCFFFFFF);
        eventNameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f);
        eventNameTv.setSingleLine(true);
        eventNameTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(host, 2);
        col.addView(eventNameTv, elp);

        // Translucent progress bar
        final FrameLayout barTrack = new FrameLayout(host);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(host, 3));
        trackBg.setColor(0x24FFFFFF);
        barTrack.setBackground(trackBg);
        final View barFill = new View(host);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(host, 3));
        fillBg.setColor(0xFFC084FC);
        barFill.setBackground(fillBg);
        barTrack.addView(barFill, new FrameLayout.LayoutParams(dp(host, 20), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(host, 4));
        blp.topMargin = dp(host, 6);
        col.addView(barTrack, blp);

        card.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Runnable bindCard = () -> {
            List<Event> list = loadEvents(host);
            Event next = findNearestUpcoming(list);
            if (next == null) {
                dateBadge.setText("\u23F3");
                daysTv.setText(isSpanish(host) ? "Sin fechas" : "No events");
                eventNameTv.setText(isSpanish(host) ? "Pulsa OK para agregar una fecha" : "Press OK to add a date");
                barTrack.setVisibility(View.GONE);
            } else {
                int days = next.daysRemaining();
                dateBadge.setText(next.dateStr);
                daysTv.setText(formatDays(host, days));
                eventNameTv.setText(next.title);
                barTrack.setVisibility(View.VISIBLE);
                float pct = days <= 0 ? 1f : Math.max(0.08f, Math.min(1f, 1f - (days / 90f)));
                barTrack.post(() -> {
                    int w = barTrack.getWidth();
                    if (w > 0) {
                        ViewGroup.LayoutParams lp = barFill.getLayoutParams();
                        lp.width = Math.max(dp(host, 6), Math.round(w * pct));
                        barFill.setLayoutParams(lp);
                    }
                });
            }
        };

        bindCard.run();
        HomeDashboard.registerCardRefresher(card, bindCard);

        card.setOnClickListener(v -> showCountdownModal(host, bindCard));
        return card;
    }

    static void showCountdownModal(final MainActivity host, final Runnable onUpdated) {
        final Dialog d = HomeDashboard.createNativeGlassDialog(host);
        final LinearLayout panel = HomeDashboard.createModalContainer(host, dp(host, 600));
        final boolean es = isSpanish(host);

        LinearLayout hdr = new LinearLayout(host);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(host);
        titleTv.setText("\u23F3  " + titleLabel(host));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleTv.setTypeface(Ui.font(host, "semibold"));
        hdr.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = HomeDashboard.createActionPill(host, es ? "Cerrar" : "Close");
        closeBtn.setOnClickListener(v -> d.dismiss());
        hdr.addView(closeBtn);
        panel.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Add row: [Name] [YYYY-MM-DD] [+ Add]
        LinearLayout addRow = new LinearLayout(host);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arlp.topMargin = dp(host, 12);

        final EditText nameEt = makeInput(host, es ? "Evento (ej. Vacaciones)" : "Event (e.g. Vacation)");
        final EditText dateEt = makeInput(host, "YYYY-MM-DD");
        dateEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        TextView addBtn = HomeDashboard.createActionPill(host, es ? "+ Agregar" : "+ Add");

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f);
        nlp.setMarginEnd(dp(host, 8));
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        dtlp.setMarginEnd(dp(host, 8));
        addRow.addView(nameEt, nlp);
        addRow.addView(dateEt, dtlp);
        addRow.addView(addBtn);
        panel.addView(addRow, arlp);

        // Quick preset buttons
        LinearLayout presets = new LinearLayout(host);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = dp(host, 8);

        int yr = Calendar.getInstance().get(Calendar.YEAR);
        String xmasDate = yr + "-12-25";
        String nyDate = (yr + 1) + "-01-01";
        TextView xmasBtn = HomeDashboard.createActionPill(host, es ? "\uD83C\uDF84 Navidad" : "\uD83C\uDF84 Christmas");
        TextView nyBtn = HomeDashboard.createActionPill(host, es ? "\uD83C\uDF89 A\u00f1o Nuevo" : "\uD83C\uDF89 New Year");
        LinearLayout.LayoutParams pGap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pGap.setMarginEnd(dp(host, 8));
        presets.addView(xmasBtn, pGap);
        presets.addView(nyBtn);
        panel.addView(presets, prlp);

        final LinearLayout listCol = new LinearLayout(host);
        listCol.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(host);
        sv.addView(listCol, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(host, 200));
        svlp.topMargin = dp(host, 12);
        panel.addView(sv, svlp);

        final List<Event> events = new ArrayList<>(loadEvents(host));
        final Runnable[] renderList = new Runnable[1];
        renderList[0] = () -> {
            listCol.removeAllViews();
            Collections.sort(events, Comparator.comparingInt(Event::daysRemaining));
            if (events.isEmpty()) {
                TextView empty = new TextView(host);
                empty.setText(es ? "A\u00fan no hay eventos. Agrega uno arriba o usa un acceso r\u00e1pido."
                        : "No events yet. Add one above or pick a quick preset.");
                empty.setTextColor(0x88FFFFFF);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                listCol.addView(empty);
                return;
            }
            for (int i = 0; i < events.size(); i++) {
                final Event ev = events.get(i);
                LinearLayout row = new LinearLayout(host);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(host, 12), dp(host, 9), dp(host, 12), dp(host, 9));
                GradientDrawable rBg = new GradientDrawable();
                rBg.setCornerRadius(dp(host, 12));
                rBg.setColor(0x18FFFFFF);
                row.setBackground(rBg);

                LinearLayout info = new LinearLayout(host);
                info.setOrientation(LinearLayout.VERTICAL);
                TextView t = new TextView(host);
                t.setText(ev.title + "  \u00B7  " + ev.dateStr);
                t.setTextColor(Color.WHITE);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setTypeface(Ui.font(host, "semibold"));
                info.addView(t);

                TextView sub = new TextView(host);
                sub.setText(formatDays(host, ev.daysRemaining()));
                sub.setTextColor(0xFFD8B4FE);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                info.addView(sub);
                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView delBtn = HomeDashboard.createActionPill(host, es ? "Quitar" : "Remove");
                delBtn.setOnClickListener(v -> {
                    events.remove(ev);
                    saveEvents(host, events);
                    renderList[0].run();
                    if (onUpdated != null) onUpdated.run();
                });
                row.addView(delBtn);

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(host, 6);
                listCol.addView(row, rlp);
            }
        };
        renderList[0].run();

        addBtn.setOnClickListener(v -> {
            String nm = nameEt.getText() != null ? nameEt.getText().toString().trim() : "";
            String dt = dateEt.getText() != null ? dateEt.getText().toString().trim() : "";
            Event candidate = new Event(nm, dt, System.currentTimeMillis());
            if (!nm.isEmpty() && candidate.daysRemaining() != Integer.MAX_VALUE) {
                events.add(candidate);
                saveEvents(host, events);
                nameEt.setText("");
                dateEt.setText("");
                renderList[0].run();
                if (onUpdated != null) onUpdated.run();
            }
        });

        xmasBtn.setOnClickListener(v -> {
            events.add(new Event(es ? "Navidad" : "Christmas", xmasDate, System.currentTimeMillis()));
            saveEvents(host, events);
            renderList[0].run();
            if (onUpdated != null) onUpdated.run();
        });
        nyBtn.setOnClickListener(v -> {
            events.add(new Event(es ? "A\u00f1o Nuevo" : "New Year", nyDate, System.currentTimeMillis()));
            saveEvents(host, events);
            renderList[0].run();
            if (onUpdated != null) onUpdated.run();
        });

        HomeDashboard.presentNativeGlassDialog(host, d, panel);
        d.setOnDismissListener(dialog -> {
            HomeDashboard.clearActiveDialogRef(d);
            if (onUpdated != null) onUpdated.run();
        });
        closeBtn.requestFocus();
    }

    private static EditText makeInput(Context host, String hint) {
        EditText et = new EditText(host);
        et.setHint(hint);
        et.setTextColor(Color.WHITE);
        et.setHintTextColor(0x78FFFFFF);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        et.setSingleLine(true);
        et.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        et.setPadding(dp(host, 12), dp(host, 8), dp(host, 12), dp(host, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(host, 10));
        bg.setColor(0x1CFFFFFF);
        bg.setStroke(dp(host, 1), 0x33FFFFFF);
        et.setBackground(bg);
        et.setOnFocusChangeListener((v, has) -> {
            bg.setStroke(dp(host, has ? 1.8f : 1f), has ? 0xFFFFFFFF : 0x33FFFFFF);
            bg.setColor(has ? 0x2BFFFFFF : 0x1CFFFFFF);
        });
        return et;
    }
}
