package com.rashadooz.codez;

import android.app.Dialog;
import android.app.PendingIntent;
import android.content.*;
import android.os.Build;
import android.os.Bundle;
import android.widget.*;

final class Termux {
    private static final String PERMISSION = "com.termux.permission.RUN_COMMAND";
    private static final String HOME = "/data/data/com.termux/files/home";

    interface Result { void run(String out, String err, int code); }

    private final MainActivity activity;
    private final android.util.SparseArray<Result> waiting = new android.util.SparseArray<>();
    private final String action;
    private String cwd = HOME, log = "Commands: any shell command, or: open <file>\n";
    private TextView output;
    private int next = 1;

    Termux(MainActivity activity) {
        this.activity = activity;
        action = activity.getPackageName() + ".RESULT";
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                int id = i.getIntExtra("id", 0);
                Result r = waiting.get(id);
                Bundle b = i.getBundleExtra("result");
                if (r == null || b == null) return;
                waiting.remove(id);
                String err = b.getString("stderr", "") + b.getString("errmsg", "");
                r.run(b.getString("stdout", ""), err, b.getInt("exitCode", -1));
            }
        };
        IntentFilter filter = new IntentFilter(action);
        if (Build.VERSION.SDK_INT >= 33) activity.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else activity.registerReceiver(receiver, filter);
    }

    private void exec(String script, String arg, String stdin, Result result) {
        if (activity.checkSelfPermission(PERMISSION) != 0) {
            activity.requestPermissions(new String[]{PERMISSION}, 4);
            toast("Allow the permission, then try again");
            return;
        }
        int id = next++;
        waiting.put(id, result);
        Intent back = new Intent(action).setPackage(activity.getPackageName()).putExtra("id", id);
        int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        Intent i = new Intent("com.termux.RUN_COMMAND");
        i.setClassName("com.termux", "com.termux.app.RunCommandService");
        i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
        i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", script, "codez", cwd, arg});
        i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
        if (stdin != null) i.putExtra("com.termux.RUN_COMMAND_STDIN", stdin);
        i.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", PendingIntent.getBroadcast(activity, id, back,
                flags | PendingIntent.FLAG_ONE_SHOT));
        try {
            activity.startService(i);
        } catch (Exception e) {
            toast("Termux: " + e.getMessage() + " (open Termux first)");
        }
    }

    void write(String path, String text, Runnable ok) {
        if (text.length() > 90000) { toast("File too large to save through Termux"); return; }
        exec("cat > \"$2\"", path, text, (o, e, code) -> {
            if (code == 0) ok.run();
            else toast("Save failed: " + e);
        });
    }

    private void setup() {
        String cmd = "mkdir -p ~/.termux\necho \"allow-external-apps=true\" >> ~/.termux/termux.properties\ntermux-reload-settings";
        new android.app.AlertDialog.Builder(activity).setTitle("Set up the terminal")
                .setMessage("Run this once in Termux:\n\n" + cmd)
                .setPositiveButton("Copy and open Termux", (d, w) -> {
                    ((ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("setup", cmd + "\n"));
                    activity.getSharedPreferences("codez", 0).edit().putBoolean("setup", true).apply();
                    Intent i = activity.getPackageManager().getLaunchIntentForPackage("com.termux");
                    if (i != null) activity.startActivity(i);
                    else toast("Termux is not installed");
                })
                .setNegativeButton("Later", null).show();
    }

    void show() {
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.BG);
        output = new TextView(activity);
        output.setTextColor(Ui.TEXT);
        output.setTypeface(Ui.font);
        output.setTextSize(activity.getSharedPreferences("codez", 0).getInt("term", 13));
        output.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(output);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setTextColor(Ui.CYAN);
        input.setTypeface(Ui.font);
        input.setHint("$ command");
        input.setHintTextColor(Ui.LINE);
        page.addView(input);
        LinearLayout bar = new LinearLayout(activity);
        page.addView(bar);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        Runnable submit = () -> {
            String cmd = input.getText().toString().trim();
            input.setText("");
            if (cmd.startsWith("open ")) open(cmd.substring(5).trim(), dialog);
            else run(cmd);
        };
        input.setOnEditorActionListener((v, id, key) -> {
            if (key == null || key.getAction() == android.view.KeyEvent.ACTION_DOWN) submit.run();
            return true;
        });
        Ui.chip(bar, "Run", true, v -> submit.run());
        Ui.chip(bar, "Setup", false, v -> setup());
        Ui.chip(bar, "ls", false, v -> run("ls -lah"));
        Ui.chip(bar, "Clear", false, v -> { log = ""; output.setText(log); });
        Ui.chip(bar, "Close", false, v -> dialog.dismiss());
        output.setText(log);
        dialog.setContentView(page);
        dialog.show();
        if (!activity.getSharedPreferences("codez", 0).getBoolean("setup", false)) setup();
    }

    private void run(String cmd) {
        if (cmd.isEmpty()) return;
        print("$ " + cmd);
        exec("cd \"$1\"; eval \"$2\"; s=$?; printf '\\n__CWD__%s' \"$PWD\"; exit $s", cmd, null, (o, e, code) -> {
            int at = o.lastIndexOf("\n__CWD__");
            if (at >= 0) {
                cwd = o.substring(at + 8);
                o = o.substring(0, at);
            }
            print(o + e + "[" + code + "] " + cwd);
        });
    }

    private void open(String name, Dialog dialog) {
        String path = name.startsWith("/") ? name : cwd + "/" + name;
        exec("[ -f \"$2\" ] && [ $(wc -c < \"$2\") -le 90000 ] && cat \"$2\"", path, null, (o, e, code) -> {
            if (code != 0) { print("Cannot open (missing or larger than 90 KB)"); return; }
            dialog.dismiss();
            activity.openTermux(path, o);
        });
    }

    private void print(String line) {
        log += line + "\n";
        if (log.length() > 20000) log = log.substring(log.length() - 20000);
        output.setText(log);
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
