package com.rashadooz.codez;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;

final class Settings {
    static final String KEYS = "Tab { } ( ) [ ] < > ; : \" ' = + - * / \\ | & ! # _ .";

    static void show(Activity a, SharedPreferences p, Runnable done) {
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 16);
        page.setPadding(pad, pad, pad, pad);
        SharedPreferences.Editor e = p.edit();
        slider(a, page, p, e, "text", "Code font size", 14, 8, 32);
        slider(a, page, p, e, "ui", "Buttons and icons size", 14, 10, 24);
        slider(a, page, p, e, "files", "File browser size", 14, 10, 28);
        slider(a, page, p, e, "term", "Terminal font size", 13, 8, 28);
        slider(a, page, p, e, "tab", "Tab width", 4, 2, 8);
        toggle(a, page, p, e, "mint", "Linux Mint font", true);
        toggle(a, page, p, e, "lines", "Line numbers", true);
        toggle(a, page, p, e, "wrap", "Word wrap", false);
        toggle(a, page, p, e, "bar", "Helper bar", true);
        TextView label = new TextView(a);
        label.setText("Helper bar keys (space separated)");
        page.addView(label);
        EditText keys = new EditText(a);
        keys.setText(p.getString("keys", KEYS));
        page.addView(keys);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(page);
        new AlertDialog.Builder(a).setTitle("Settings").setView(scroll)
                .setPositiveButton("Apply", (d, w) -> {
                    e.putString("keys", keys.getText().toString()).apply();
                    done.run();
                })
                .setNeutralButton("Reset", (d, w) -> { p.edit().clear().apply(); done.run(); })
                .setNegativeButton("Cancel", null).show();
    }

    private static void slider(Activity a, LinearLayout page, SharedPreferences p, SharedPreferences.Editor e,
                               String key, String name, int def, int min, int max) {
        TextView label = new TextView(a);
        SeekBar bar = new SeekBar(a);
        bar.setMax(max - min);
        bar.setProgress(p.getInt(key, def) - min);
        label.setText(name + ": " + p.getInt(key, def));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                label.setText(name + ": " + (v + min));
                e.putInt(key, v + min);
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        page.addView(label);
        page.addView(bar);
    }

    private static void toggle(Activity a, LinearLayout page, SharedPreferences p, SharedPreferences.Editor e,
                               String key, String name, boolean def) {
        Switch s = new Switch(a);
        s.setText(name);
        s.setChecked(p.getBoolean(key, def));
        s.setOnCheckedChangeListener((b, on) -> e.putBoolean(key, on));
        page.addView(s);
    }
}
