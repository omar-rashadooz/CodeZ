package com.rashadooz.codez;

import android.content.Context;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xFF090D18, PANEL = 0xFF111729, LINE = 0xFF27304D,
            CYAN = 0xFF22D3EE, PURPLE = 0xFFC44DFF, TEXT = 0xFFE6EDFF;

    static float size = 14, files = 14;
    static Typeface font = Typeface.MONOSPACE;

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView chip(LinearLayout parent, String text, boolean active, View.OnClickListener action) {
        Context c = parent.getContext();
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(active ? Color.WHITE : TEXT);
        t.setTypeface(font, Typeface.BOLD);
        t.setTextSize(size);
        t.setPadding(dp(c, (int) size), dp(c, (int) (size * 0.65f)), dp(c, (int) size), dp(c, (int) (size * 0.65f)));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                active ? new int[]{0xFF0E7490, 0xFF7E22CE} : new int[]{PANEL, PANEL});
        bg.setCornerRadius(dp(c, 10));
        bg.setStroke(dp(c, 1), active ? CYAN : LINE);
        t.setBackground(bg);
        t.setOnClickListener(action);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(c, 3), dp(c, 4), dp(c, 3), dp(c, 4));
        parent.addView(t, p);
        return t;
    }

    static TextView logo(Context c) {
        TextView t = new TextView(c);
        t.setText("<Z> CodeZ");
        t.setTextSize(20);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 4));
        float width = t.getPaint().measureText("<Z> CodeZ");
        t.getPaint().setShader(new LinearGradient(0, 0, width, 0, CYAN, PURPLE, Shader.TileMode.CLAMP));
        return t;
    }
}
