package com.rashadooz.codez;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Environment;
import android.widget.*;

import java.io.File;
import java.util.Arrays;

final class FileManager {
    interface Listener {
        void open(File file);
        void moved(File from, File to);
    }

    private final Activity activity;
    private final Listener listener;
    private final File root = Environment.getExternalStorageDirectory();
    private File dir = root, cut;
    private Dialog dialog;
    private LinearLayout list;
    private TextView path;

    FileManager(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    void show() {
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.BG);
        LinearLayout bar = new LinearLayout(activity);
        HorizontalScrollView barScroll = new HorizontalScrollView(activity);
        barScroll.addView(bar);
        page.addView(barScroll);
        Ui.chip(bar, "Up", false, v -> {
            if (!dir.equals(root)) { dir = dir.getParentFile(); refresh(); }
        });
        Ui.chip(bar, "+ File", true, v -> ask("New file", "", name -> create(name, false)));
        Ui.chip(bar, "+ Folder", true, v -> ask("New folder", "", name -> create(name, true)));
        Ui.chip(bar, "Paste", false, v -> paste());
        Ui.chip(bar, "Close", false, v -> dialog.dismiss());
        path = new TextView(activity);
        path.setTextColor(Ui.CYAN);
        path.setPadding(Ui.dp(activity, 12), 0, Ui.dp(activity, 12), 0);
        page.addView(path);
        list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(list);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        dialog.setContentView(page);
        dialog.show();
        refresh();
    }

    private void refresh() {
        path.setText(dir.getAbsolutePath());
        list.removeAllViews();
        File[] files = dir.listFiles();
        if (files == null) { toast("Cannot read this folder"); return; }
        Arrays.sort(files, (a, b) -> a.isDirectory() != b.isDirectory()
                ? (a.isDirectory() ? -1 : 1) : a.getName().compareToIgnoreCase(b.getName()));
        for (File f : files) {
            TextView row = Ui.chip(list, (f.isDirectory() ? "📁  " : "📄  ") + f.getName(), false, v -> {
                if (f.isDirectory()) { dir = f; refresh(); }
                else { dialog.dismiss(); listener.open(f); }
            });
            row.setTextSize(Ui.files);
            if (f.isFile()) { row.setText(f.getName()); Code.icon(row, f.getName()); }
            row.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
            row.setOnLongClickListener(v -> { actions(f); return true; });
        }
    }

    private void actions(File f) {
        String[] items = {"Rename", "Move (then Paste)", "Delete"};
        new AlertDialog.Builder(activity).setTitle(f.getName()).setItems(items, (d, i) -> {
            if (i == 0) ask("Rename", f.getName(), name -> move(f, new File(dir, name)));
            else if (i == 1) { cut = f; toast("Open the target folder, then Paste"); }
            else new AlertDialog.Builder(activity)
                    .setMessage("Delete " + f.getName() + " permanently?")
                    .setPositiveButton("Delete", (x, y) -> {
                        if (!delete(f)) toast("Delete failed");
                        refresh();
                    })
                    .setNegativeButton("Cancel", null).show();
        }).show();
    }

    private boolean delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) delete(c);
        boolean done = f.delete();
        if (done) listener.moved(f, null);
        return done;
    }

    private void create(String name, boolean folder) {
        File f = new File(dir, name);
        try {
            if (f.exists()) toast("Already exists");
            else if (!(folder ? f.mkdir() : f.createNewFile())) toast("Create failed");
        } catch (Exception e) {
            toast("Create failed: " + e.getMessage());
        }
        refresh();
    }

    private void paste() {
        if (cut == null) { toast("Nothing to paste"); return; }
        if (move(cut, new File(dir, cut.getName()))) cut = null;
    }

    private boolean move(File from, File to) {
        boolean done = !to.exists() && from.renameTo(to);
        if (done) listener.moved(from, to);
        else toast("Failed: name exists or move not allowed");
        refresh();
        return done;
    }

    private interface Named { void run(String name); }

    private void ask(String title, String value, Named action) {
        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setText(value);
        new AlertDialog.Builder(activity).setTitle(title).setView(input)
                .setPositiveButton("OK", (d, w) -> {
                    String n = input.getText().toString().trim();
                    if (n.isEmpty() || n.contains("/") || n.equals(".") || n.equals("..")) toast("Invalid name");
                    else action.run(n);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}
