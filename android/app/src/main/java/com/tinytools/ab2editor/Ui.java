package com.tinytools.ab2editor;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Colours (same palette as the desktop editor, light and dark) and small view builders. */
final class Ui {
    static final int OK = 0, ERR = 1, WARN = 2, INFO = 3;

    final Context c;
    final boolean dark;
    final int bg, card, ink, slate, line, accent, accentInk, go, goBg, stop, stopBg, warnBg, warnInk, field;

    Ui(Context c) {
        this.c = c;
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        bg = Color.parseColor(dark ? "#0B141E" : "#E6F0F7");
        card = Color.parseColor(dark ? "#14212F" : "#FFFFFF");
        field = Color.parseColor(dark ? "#0F1B28" : "#F3F7FA");
        ink = Color.parseColor(dark ? "#E8F0F7" : "#14202E");
        slate = Color.parseColor(dark ? "#97A8B9" : "#5B6B7B");
        line = Color.parseColor(dark ? "#26384A" : "#D3DEE7");
        accent = Color.parseColor(dark ? "#FF9233" : "#F2780C");
        accentInk = Color.parseColor(dark ? "#FFC48A" : "#8A3F00");
        go = Color.parseColor(dark ? "#43C788" : "#1F9D63");
        goBg = Color.parseColor(dark ? "#123626" : "#E4F5EC");
        stop = Color.parseColor(dark ? "#FF7E74" : "#C8372F");
        stopBg = Color.parseColor(dark ? "#3A1A18" : "#FCE9E7");
        warnBg = Color.parseColor(dark ? "#3A2A10" : "#FFF3DF");
        warnInk = Color.parseColor(dark ? "#FFC48A" : "#8A5A00");
    }

    int dp(int v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }

    GradientDrawable round(int fill, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    GradientDrawable outline(int fill, int strokeColor, int radiusDp) {
        GradientDrawable g = round(fill, radiusDp);
        g.setStroke(dp(1), strokeColor);
        return g;
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    LinearLayout vertical() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout horizontal() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** A white card with a numbered badge, a title and a one-line hint. Returns the body to add views to. */
    LinearLayout card(LinearLayout parent, String badge, String title, String hint) {
        LinearLayout outer = vertical();
        outer.setPadding(dp(16), dp(14), dp(16), dp(16));
        outer.setBackground(outline(card, line, 18));
        if (android.os.Build.VERSION.SDK_INT >= 21) outer.setElevation(dp(dark ? 0 : 2));
        parent.addView(outer, lp(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 12));

        LinearLayout head = horizontal();
        TextView b = text(badge, 13, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(accent, 14));
        head.addView(b, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView t = text(title, 17, ink, true);
        t.setPadding(dp(10), 0, 0, 0);
        head.addView(t);
        outer.addView(head);
        if (hint != null && !hint.isEmpty()) {
            TextView h = text(hint, 13, slate, false);
            h.setPadding(0, dp(6), 0, dp(2));
            outer.addView(h);
        }
        return outer;
    }

    Button primary(String label, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackground(round(accent, 14));
        b.setMinHeight(dp(48));
        b.setOnClickListener(l);
        return b;
    }

    Button secondary(String label, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(ink);
        b.setBackground(outline(field, line, 14));
        b.setMinHeight(dp(44));
        b.setOnClickListener(l);
        return b;
    }

    /** Small pill button (quick fill). */
    Button chip(String label, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(accentInk);
        b.setBackground(round(dark ? Color.parseColor("#2A1F14") : Color.parseColor("#FFEBD6"), 16));
        b.setMinHeight(dp(34));
        b.setMinimumHeight(dp(34));
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setOnClickListener(l);
        return b;
    }

    EditText number(String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(ink);
        e.setHintTextColor(slate);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setBackground(outline(field, line, 12));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        return e;
    }

    /** Coloured status line. */
    void status(TextView t, int kind, String msg) {
        int fg = kind == OK ? go : kind == ERR ? stop : kind == WARN ? warnInk : slate;
        int fill = kind == OK ? goBg : kind == ERR ? stopBg : kind == WARN ? warnBg : field;
        t.setText(msg);
        t.setTextColor(fg);
        t.setBackground(round(fill, 12));
        t.setPadding(dp(12), dp(9), dp(12), dp(9));
        t.setVisibility(msg == null || msg.isEmpty() ? View.GONE : View.VISIBLE);
    }

    TextView statusView() {
        TextView t = text("", 13, slate, false);
        t.setVisibility(View.GONE);
        return t;
    }

    /** A row: coloured dot, name, switch. */
    Switch toggle(LinearLayout parent, String label, String sub, int dotColor) {
        LinearLayout row = horizontal();
        row.setPadding(0, dp(6), 0, dp(6));
        if (dotColor != 0) {
            View dot = new View(c);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(dotColor);
            g.setStroke(dp(1), line);
            dot.setBackground(g);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(dp(14), dp(14));
            dp.rightMargin = dp(10);
            row.addView(dot, dp);
        }
        LinearLayout labels = vertical();
        labels.addView(text(label, 15, ink, false));
        if (sub != null && !sub.isEmpty()) labels.addView(text(sub, 12, slate, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(c);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            sw.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, slate}));
            sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{
                    dark ? Color.parseColor("#5A3A18") : Color.parseColor("#FFD2A3"), line}));
        }
        row.addView(sw);
        parent.addView(row);
        return sw;
    }
}
