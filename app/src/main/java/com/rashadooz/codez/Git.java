package com.rashadooz.codez;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.widget.*;

final class Git {
    private static final String HOME = "/data/data/com.termux/files/home";
    private final MainActivity activity;
    private final Termux termux;
    private EditText repo, text;
    private TextView output;

    Git(MainActivity activity, Termux termux) {
        this.activity = activity;
        this.termux = termux;
    }

    void show() {
        SharedPreferences prefs = activity.getSharedPreferences("codez", 0);
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.BG);
        repo = field(page, "Repository folder, e.g. ~/CodeEditor/CodeZ");
        repo.setText(prefs.getString("repo", "~"));
        text = field(page, "Commit message, or URL to clone");

        LinearLayout first = row(page), second = row(page);
        button(first, "Status", "git status");
        button(first, "Diff", "git diff");
        button(first, "Log", "git log --oneline -20");
        button(first, "Pull", "git pull --ff-only");
        button(second, "Commit all", "git add -A && git commit -F -");
        button(second, "Push", "git push -u origin HEAD");
        button(second, "Init", "git init");
        button(second, "Clone", "read -r url; git clone -- \"$url\"");

        output = new TextView(activity);
        output.setTextColor(Ui.TEXT);
        output.setTypeface(Ui.font);
        output.setTextSize(prefs.getInt("term", 13));
        output.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(output);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        Ui.chip(page, "Close", false, v -> dialog.dismiss());
        dialog.setContentView(page);
        dialog.show();
    }

    private EditText field(LinearLayout page, String hint) {
        EditText e = new EditText(activity);
        e.setSingleLine();
        e.setHint(hint);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(0xFF58658F);
        page.addView(e);
        return e;
    }

    private LinearLayout row(LinearLayout page) {
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        LinearLayout line = new LinearLayout(activity);
        scroll.addView(line);
        page.addView(scroll);
        return line;
    }

    private void button(LinearLayout line, String name, String command) {
        Ui.chip(line, name, false, v -> run(name, command));
    }

    private void run(String name, String command) {
        String typed = repo.getText().toString().trim();
        String value = text.getText().toString().trim();
        if ((name.equals("Commit all") || name.equals("Clone")) && value.isEmpty()) {
            output.setText(name.equals("Clone") ? "Write the URL first" : "Write a commit message first");
            return;
        }
        activity.getSharedPreferences("codez", 0).edit().putString("repo", typed).apply();
        String path = typed.startsWith("~") ? HOME + typed.substring(1) : typed;
        output.setText(name + "...");
        termux.exec("export GIT_TERMINAL_PROMPT=0; cd \"$2\" && { " + command + "; }",
                path, value + "\n", (out, err, code) ->
                output.setText(out + err + (code == 0 ? "\nDone" : "\nFailed (" + code + ")")));
    }
}
