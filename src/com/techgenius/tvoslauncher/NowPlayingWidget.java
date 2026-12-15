package com.techgenius.tvoslauncher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Now Playing widget ("Sonando ahora" / "Now Playing") for the Liquid Glass Home Dashboard.
 * Reads the active Android MediaSession via MediaWatchService (zero polling, 0% idle CPU)
 * and provides a Liquid Glass modal with playback controls (Previous / Play-Pause / Next / Open App).
 */
final class NowPlayingWidget {

    private NowPlayingWidget() {
    }

    private static int dp(Context c, float v) {
        return Math.max(1, Math.round(v * Ui.unit(c)));
    }

    private static boolean isSpanish(Context c) {
        String lang = I18n.locale(c).getLanguage();
        return "es".equalsIgnoreCase(lang);
    }

    static String titleLabel(Context c) {
        return isSpanish(c) ? "Sonando ahora" : "Now Playing";
    }

    static View createNowPlayingWidgetCard(final MainActivity host) {
        final FrameLayout card = HomeDashboard.createBaseGlassCard(host, 0xFF38BDF8);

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

        final TextView stateBadge = new TextView(host);
        stateBadge.setTextColor(0xD87DD3FC);
        stateBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
        stateBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        stateBadge.setSingleLine(true);
        head.addView(stateBadge);

        col.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout bodyRow = new LinearLayout(host);
        bodyRow.setOrientation(LinearLayout.HORIZONTAL);
        bodyRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        brlp.topMargin = dp(host, 4);

        final ImageView artIv = new ImageView(host);
        artIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setCornerRadius(dp(host, 8));
        artBg.setColor(0x24FFFFFF);
        artIv.setBackground(artBg);
        artIv.setClipToOutline(true);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(host, 44), dp(host, 44));
        artLp.setMarginEnd(dp(host, 10));
        bodyRow.addView(artIv, artLp);

        LinearLayout textCol = new LinearLayout(host);
        textCol.setOrientation(LinearLayout.VERTICAL);

        final TextView trackTv = new TextView(host);
        trackTv.setTextColor(Color.WHITE);
        trackTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        trackTv.setTypeface(Ui.font(host, "semibold"));
        trackTv.setSingleLine(true);
        trackTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(trackTv);

        final TextView artistTv = new TextView(host);
        artistTv.setTextColor(0xB8FFFFFF);
        artistTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        artistTv.setSingleLine(true);
        artistTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(host, 2);
        textCol.addView(artistTv, alp);

        final TextView appTv = new TextView(host);
        appTv.setTextColor(0x7AFFFFFF);
        appTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.8f);
        appTv.setSingleLine(true);
        appTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams aplp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aplp.topMargin = dp(host, 1);
        textCol.addView(appTv, aplp);

        bodyRow.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(bodyRow, brlp);

        card.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Runnable bindMedia = () -> {
            MediaWatchService.ActiveMedia am = MediaWatchService.getActiveMedia(host);
            if (am != null && am.title != null && !am.title.trim().isEmpty()) {
                stateBadge.setText(am.playing ? "\u25B6" : "\u23F8");
                trackTv.setText(am.title.trim());
                String sub = am.subtitle != null ? am.subtitle.trim() : "";
                artistTv.setText(sub.isEmpty() ? (am.appName != null ? am.appName : "") : sub);
                appTv.setText(am.appName != null ? am.appName : "");
                appTv.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
                if (am.artwork != null && !am.artwork.isRecycled()) {
                    artIv.setImageBitmap(am.artwork);
                    artIv.setVisibility(View.VISIBLE);
                } else {
                    artIv.setImageDrawable(null);
                    artIv.setVisibility(View.GONE);
                }
            } else {
                stateBadge.setText("\uD83C\uDFB5");
                artIv.setImageDrawable(null);
                artIv.setVisibility(View.GONE);
                trackTv.setText(isSpanish(host) ? "Nada reproduci\u00e9ndose" : "Nothing playing");
                artistTv.setText(isSpanish(host)
                        ? "Reproduce m\u00fasica o Cast para controlar aqu\u00ed"
                        : "Play music or Cast to control here");
                appTv.setVisibility(View.GONE);
            }
        };

        bindMedia.run();
        HomeDashboard.registerCardRefresher(card, bindMedia);

        card.setOnClickListener(v -> showNowPlayingModal(host, bindMedia));
        return card;
    }

    static void showNowPlayingModal(final MainActivity host, final Runnable onUpdated) {
        final Dialog d = HomeDashboard.createNativeGlassDialog(host);
        final LinearLayout panel = HomeDashboard.createModalContainer(host, dp(host, 560));

        LinearLayout hdr = new LinearLayout(host);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(host);
        titleTv.setText("\uD83C\uDFB5  " + titleLabel(host));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        titleTv.setTypeface(Ui.font(host, "semibold"));
        hdr.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = HomeDashboard.createActionPill(host, isSpanish(host) ? "Cerrar" : "Close");
        closeBtn.setOnClickListener(v -> d.dismiss());
        hdr.addView(closeBtn);
        panel.addView(hdr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout contentBox = new LinearLayout(host);
        contentBox.setOrientation(LinearLayout.HORIZONTAL);
        contentBox.setGravity(Gravity.CENTER_VERTICAL);
        contentBox.setPadding(dp(host, 16), dp(host, 16), dp(host, 16), dp(host, 16));
        GradientDrawable cBg = new GradientDrawable();
        cBg.setCornerRadius(dp(host, 16));
        cBg.setColor(0x1CFFFFFF);
        cBg.setStroke(dp(host, 1), 0x2E7DD3FC);
        contentBox.setBackground(cBg);
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cblp.topMargin = dp(host, 14);

        final ImageView bigArt = new ImageView(host);
        bigArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable baBg = new GradientDrawable();
        baBg.setCornerRadius(dp(host, 12));
        baBg.setColor(0x24FFFFFF);
        bigArt.setBackground(baBg);
        bigArt.setClipToOutline(true);
        LinearLayout.LayoutParams balp = new LinearLayout.LayoutParams(dp(host, 88), dp(host, 88));
        balp.setMarginEnd(dp(host, 16));
        contentBox.addView(bigArt, balp);

        LinearLayout metaCol = new LinearLayout(host);
        metaCol.setOrientation(LinearLayout.VERTICAL);

        final TextView mTrack = new TextView(host);
        mTrack.setTextColor(Color.WHITE);
        mTrack.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        mTrack.setTypeface(Ui.font(host, "semibold"));
        mTrack.setMaxLines(2);
        mTrack.setEllipsize(TextUtils.TruncateAt.END);
        metaCol.addView(mTrack);

        final TextView mSub = new TextView(host);
        mSub.setTextColor(0xCCFFFFFF);
        mSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mSub.setMaxLines(2);
        mSub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mslp.topMargin = dp(host, 4);
        metaCol.addView(mSub, mslp);

        final TextView mApp = new TextView(host);
        mApp.setTextColor(0x887DD3FC);
        mApp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams malp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        malp.topMargin = dp(host, 6);
        metaCol.addView(mApp, malp);

        contentBox.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(contentBox, cblp);

        LinearLayout controls = new LinearLayout(host);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setClipChildren(false);
        controls.setClipToPadding(false);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(host, 14);

        final TextView prevBtn = HomeDashboard.createActionPill(host, "\u23EE  " + (isSpanish(host) ? "Anterior" : "Prev"));
        final TextView playBtn = HomeDashboard.createActionPill(host, "\u23EF  " + (isSpanish(host) ? "Pausa / Play" : "Play / Pause"));
        final TextView nextBtn = HomeDashboard.createActionPill(host, (isSpanish(host) ? "Siguiente" : "Next") + "  \u23ED");
        final TextView openBtn = HomeDashboard.createActionPill(host, isSpanish(host) ? "Abrir app" : "Open App");

        int gap = dp(host, 8);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p1.setMarginEnd(gap);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p2.setMarginEnd(gap);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p3.setMarginEnd(gap);

        controls.addView(prevBtn, p1);
        controls.addView(playBtn, p2);
        controls.addView(nextBtn, p3);
        controls.addView(openBtn);
        panel.addView(controls, clp);

        final MediaWatchService.ActiveMedia[] cur = new MediaWatchService.ActiveMedia[1];
        final Runnable render = () -> {
            MediaWatchService.ActiveMedia am = MediaWatchService.getActiveMedia(host);
            cur[0] = am;
            if (am != null && am.title != null && !am.title.trim().isEmpty()) {
                mTrack.setText(am.title.trim());
                mSub.setText(am.subtitle != null ? am.subtitle.trim() : "");
                mApp.setText((am.playing ? "\u25B6 " : "\u23F8 ") + (am.appName != null ? am.appName : ""));
                if (am.artwork != null && !am.artwork.isRecycled()) {
                    bigArt.setImageBitmap(am.artwork);
                    bigArt.setVisibility(View.VISIBLE);
                } else {
                    bigArt.setVisibility(View.GONE);
                }
                playBtn.setText(am.playing
                        ? ("\u23F8  " + (isSpanish(host) ? "Pausar" : "Pause"))
                        : ("\u25B6  " + (isSpanish(host) ? "Reproducir" : "Play")));
            } else {
                bigArt.setVisibility(View.GONE);
                mTrack.setText(isSpanish(host) ? "Nada reproduci\u00e9ndose" : "Nothing playing");
                mSub.setText(isSpanish(host)
                        ? "Inicia m\u00fasica en YouTube Music, Spotify o Cast."
                        : "Start music in YouTube Music, Spotify, or Cast.");
                mApp.setText("");
            }
        };
        render.run();

        Runnable delayedRefresh = () -> panel.postDelayed(() -> {
            render.run();
            if (onUpdated != null) onUpdated.run();
        }, 350L);

        prevBtn.setOnClickListener(v -> {
            MediaWatchService.mediaPrevious(host, cur[0]);
            delayedRefresh.run();
        });
        playBtn.setOnClickListener(v -> {
            MediaWatchService.mediaPlayPause(host, cur[0]);
            delayedRefresh.run();
        });
        nextBtn.setOnClickListener(v -> {
            MediaWatchService.mediaNext(host, cur[0]);
            delayedRefresh.run();
        });
        openBtn.setOnClickListener(v -> {
            if (cur[0] != null) {
                MediaWatchService.openActiveMediaApp(host, cur[0]);
                d.dismiss();
            }
        });

        HomeDashboard.presentNativeGlassDialog(host, d, panel);
        d.setOnDismissListener(dialog -> {
            HomeDashboard.clearActiveDialogRef(d);
            if (onUpdated != null) onUpdated.run();
        });
        playBtn.requestFocus();
    }
}
