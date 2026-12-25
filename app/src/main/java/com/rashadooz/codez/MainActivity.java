package com.rashadooz.codez;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;
import org.json.JSONArray;
import org.json.JSONObject;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;

public class MainActivity extends Activity {
    private static final int OPEN = 1, CREATE = 2;
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private static class Tab {
        Uri uri;
        String name, saved = "";
        CodeEditor editor;
        boolean changed() { return !editor.getText().toString().equals(saved); }
    }

    private final ArrayList<Tab> tabs = new ArrayList<>();
    private Tab current, saving;
    private LinearLayout tabBar;
    private FrameLayout area;
    private android.content.SharedPreferences prefs;
    private Termux termux;
    private Ollama ollama;
    private FrameLayout drawer;

    String code() { return current.editor.getText().toString(); }
    String fileName() { return current.name; }
    void insert(String text) { current.editor.insertText(text, text.length()); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("codez", 0);
        area = new FrameLayout(this);
        termux = new Termux(this);
        ollama = new Ollama(this);
        build();
        restore();
        if (tabs.isEmpty()) addTab(null, "untitled", "");
    }

    private void build() {
        Ui.size = prefs.getInt("ui", 14);
        Ui.files = prefs.getInt("files", 14);
        Ui.font = Typeface.MONOSPACE;
        if (prefs.getBoolean("mint", true)) {
            try { Ui.font = Typeface.createFromAsset(getAssets(), "fonts/DejaVuSansMono.ttf"); }
            catch (Exception e) { toast("Mint font missing"); }
        }
        if (area.getParent() != null) ((android.view.ViewGroup) area.getParent()).removeView(area);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        root.addView(Ui.logo(this));
        LinearLayout head = new LinearLayout(this);
        Ui.chip(head, "\u2630", false, v -> drawer.setVisibility(View.VISIBLE));
        head.addView(Ui.logo(this));
        root.addView(head);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        item(menu, "Files", () -> files());
        item(menu, "Terminal", () -> termux.show());
        item(menu, "Git", () -> new Git(this, termux).show());
        item(menu, "AI chat", () -> ollama.show());
        item(menu, "New", () -> addTab(null, "untitled", ""));
        item(menu, "Open", () -> pickFile());
        item(menu, "Save", () -> save(current));
        item(menu, "Undo", () -> current.editor.undo());
        item(menu, "Redo", () -> current.editor.redo());
        item(menu, "Find / Replace", () -> find());
        item(menu, "Go to line", () -> goTo());
        item(menu, "Close tab", () -> close(current));
        item(menu, "Settings", () -> Settings.show(this, prefs, () -> {
            build();
            for (Tab t : tabs) style(t.editor);
            show(current);
        }));
        item(menu, "About", () -> about());
        tabBar = row(root);
        root.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        if (prefs.getBoolean("bar", true)) {
            LinearLayout symbols = row(root);
            for (String k : prefs.getString("keys", Settings.KEYS).trim().split("\\s+")) {
                button(symbols, k, v -> {
                    String text = k;
                    if (k.equals("Tab")) text = new String(new char[current.editor.getTabWidth()]).replace('\0', ' ');
                    current.editor.insertText(text, text.length());
                });
            }
        }
        FrameLayout screen = new FrameLayout(this);
        screen.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        screen.addView(root);
        drawer = new FrameLayout(this);
        drawer.setBackgroundColor(0x99000000);
        drawer.setOnClickListener(v -> drawer.setVisibility(View.GONE));
        ScrollView side = new ScrollView(this);
        side.setBackgroundColor(Ui.BG);
        side.setClickable(true);
        side.addView(menu);
        drawer.addView(side, new FrameLayout.LayoutParams(Ui.dp(this, 240), -1));
        drawer.setVisibility(View.GONE);
        screen.addView(drawer);
        setContentView(screen);
    }

    private void style(CodeEditor e) {
        e.setTypefaceText(Ui.font);
        e.setTypefaceLineNumber(Ui.font);
        e.setTextSize(prefs.getInt("text", 14));
        e.setTabWidth(prefs.getInt("tab", 4));
        e.setWordwrap(prefs.getBoolean("wrap", false));
        e.setLineNumberEnabled(prefs.getBoolean("lines", true));
    }

    void openTermux(String path, String text) {
        Uri uri = Uri.fromParts("termux", path, null);
        for (Tab t : tabs) {
            if (uri.equals(t.uri)) { show(t); return; }
        }
        addTab(uri, path.substring(path.lastIndexOf('/') + 1), text);
    }

    private void item(LinearLayout menu, String text, Runnable action) {
        TextView t = Ui.chip(menu, text, false, v -> {
            drawer.setVisibility(View.GONE);
            action.run();
        });
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
    }

    private EditText field(LinearLayout page, String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine();
        page.addView(e);
        return e;
    }

    private void find() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        EditText what = field(page, "Find"), with = field(page, "Replace with");
        CodeEditor editor = current.editor;
        AlertDialog d = new AlertDialog.Builder(this).setView(page)
                .setPositiveButton("Next", null).setNeutralButton("Replace all", null)
                .setNegativeButton("Close", null).create();
        d.setOnDismissListener(x -> editor.getSearcher().stopSearch());
        d.show();
        String[] last = {""};
        Runnable search = () -> {
            String q = what.getText().toString();
            if (q.isEmpty() || q.equals(last[0])) return;
            last[0] = q;
            editor.getSearcher().search(q, new EditorSearcher.SearchOptions(true, false));
        };
        d.getButton(-1).setOnClickListener(v -> {
            search.run();
            if (!last[0].isEmpty()) editor.postDelayed(() -> editor.getSearcher().gotoNext(), 150);
        });
        d.getButton(-3).setOnClickListener(v -> {
            search.run();
            if (last[0].isEmpty()) return;
            editor.postDelayed(() -> {
                editor.getSearcher().replaceAll(with.getText().toString());
                last[0] = "";
            }, 300);
        });
    }

    private void goTo() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        EditText line = field(page, "Line number");
        line.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        new AlertDialog.Builder(this).setView(page).setPositiveButton("Go", (d, w) -> {
            try {
                int n = Integer.parseInt(line.getText().toString()) - 1;
                current.editor.jumpToLine(Math.max(0, Math.min(n, current.editor.getText().getLineCount() - 1)));
            } catch (NumberFormatException e) {
                toast("Invalid number");
            }
        }).show();
    }

    // Keeps open tabs, including unsaved text, across restarts
    @Override
    protected void onPause() {
        super.onPause();
        try {
            JSONArray all = new JSONArray();
            for (Tab t : tabs) {
                all.put(new JSONObject().put("uri", t.uri == null ? "" : t.uri.toString())
                        .put("name", t.name).put("saved", t.saved).put("text", t.editor.getText().toString()));
            }
            File part = new File(getFilesDir(), "session.tmp");
            try (OutputStream out = new FileOutputStream(part)) {
                out.write(all.toString().getBytes(StandardCharsets.UTF_8));
            }
            part.renameTo(new File(getFilesDir(), "session.json"));
        } catch (Exception e) {
            toast("Session not saved");
        }
    }

    private void restore() {
        try (DataInputStream in = new DataInputStream(openFileInput("session.json"))) {
            byte[] bytes = new byte[in.available()];
            in.readFully(bytes);
            JSONArray all = new JSONArray(new String(bytes, StandardCharsets.UTF_8));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                String u = o.getString("uri");
                addTab(u.isEmpty() ? null : Uri.parse(u), o.getString("name"), o.getString("text"));
                current.saved = o.getString("saved");
            }
        } catch (Exception ignored) {
        }
    }

    private void keep(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {
        }
    }

    private LinearLayout row(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout line = new LinearLayout(this);
        scroll.addView(line);
        parent.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        return line;
    }

    private TextView button(LinearLayout parent, String text, View.OnClickListener action) {
        return Ui.chip(parent, text, false, action);
    }

    private void addTab(Uri uri, String name, String text) {
        Tab t = new Tab();
        t.uri = uri;
        t.name = name;
        t.editor = new CodeEditor(this);
        SchemeDarcula c = new SchemeDarcula();
        c.setColor(EditorColorScheme.WHOLE_BACKGROUND, Ui.BG);
        c.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, Ui.BG);
        c.setColor(EditorColorScheme.LINE_NUMBER, 0xFF58658F);
        c.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, Ui.CYAN);
        c.setColor(EditorColorScheme.LINE_DIVIDER, Ui.PURPLE);
        c.setColor(EditorColorScheme.CURRENT_LINE, Ui.PANEL);
        c.setColor(EditorColorScheme.TEXT_NORMAL, Ui.TEXT);
        c.setColor(EditorColorScheme.SELECTION_INSERT, Ui.CYAN);
        c.setColor(EditorColorScheme.SELECTION_HANDLE, Ui.PURPLE);
        Code.colors(c);
        t.editor.setColorScheme(c);
        style(t.editor);
        t.editor.setText(text);
        t.saved = t.editor.getText().toString();
        tabs.add(t);
        area.addView(t.editor, new FrameLayout.LayoutParams(-1, -1));
        show(t);
    }

    private void show(Tab t) {
        current = t;
        for (Tab x : tabs) x.editor.setVisibility(x == t ? View.VISIBLE : View.GONE);
        tabBar.removeAllViews();
        for (Tab x : tabs) {
            Code.icon(Ui.chip(tabBar, x.name, x == t, v -> show(x)), x.name);
            if (!x.name.equals(x.editor.getTag())) {
                x.editor.setTag(x.name);
                x.editor.setEditorLanguage(Code.language(x.name));
            }
        }
        t.editor.requestFocus();
    }

    private void close(Tab t) {
        if (t.changed()) confirm("Close " + t.name + " without saving?", () -> remove(t));
        else remove(t);
    }

    private void remove(Tab t) {
        area.removeView(t.editor);
        t.editor.release();
        tabs.remove(t);
        if (tabs.isEmpty()) addTab(null, "untitled", "");
        else show(tabs.get(tabs.size() - 1));
    }

    private void confirm(String message, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(message)
                .setPositiveButton("Yes", (d, w) -> yes.run())
                .setNegativeButton("Cancel", null).show();
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, OPEN);
    }

    private void save(Tab t) {
        if (t.uri == null) {
            saving = t;
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_TITLE, "main.c");
            startActivityForResult(i, CREATE);
            return;
        }
        String text = t.editor.getText().toString();
        if ("termux".equals(t.uri.getScheme())) {
            termux.write(t.uri.getSchemeSpecificPart(), text, () -> {
                t.saved = text;
                toast("Saved");
            });
            return;
        }
        try (OutputStream out = getContentResolver().openOutputStream(t.uri, "wt")) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            toast("Save failed: " + e.getMessage());
            return;
        }
        t.saved = text;
        toast("Saved");
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        keep(uri);
        if (request == CREATE && saving != null) {
            saving.uri = uri;
            saving.name = nameOf(uri);
            save(saving);
            show(saving);
        } else if (request == OPEN) {
            openUri(uri);
        }
    }

    private void openUri(Uri uri) {
        for (Tab t : tabs) {
            if (uri.equals(t.uri)) { show(t); return; }
        }
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, n);
                    if (bytes.size() > MAX_BYTES) throw new IOException("File is larger than 2 MB");
                }
                addTab(uri, uri.getScheme().equals("file") ? uri.getLastPathSegment() : nameOf(uri), new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                toast("Open failed: " + e.getMessage());
            }
    }

    private void files() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            if (!android.os.Environment.isExternalStorageManager()) {
                toast("Allow file access for CodeZ, then tap Files again");
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
        } else if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != 0) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 3);
            return;
        }
        new FileManager(this, new FileManager.Listener() {
            public void open(File file) { openUri(Uri.fromFile(file)); }
            public void moved(File from, File to) {
                String old = from.getAbsolutePath();
                for (Tab t : tabs) {
                    if (t.uri == null || !"file".equals(t.uri.getScheme())) continue;
                    String p = t.uri.getPath();
                    if (!p.equals(old) && !p.startsWith(old + "/")) continue;
                    if (to == null) {
                        t.uri = null;
                        t.saved = "";
                    } else {
                        t.uri = Uri.fromFile(new File(to.getAbsolutePath() + p.substring(old.length())));
                        t.name = t.uri.getLastPathSegment();
                    }
                }
                show(current);
            }
        }).show();
    }

    private String nameOf(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        }
        return "file";
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("CodeZ 0.1")
                .setMessage("By omar-rashadooz")
                .setPositiveButton("Repository", (d, w) -> web("https://github.com/omar-rashadooz/CodeZ"))
                .setNegativeButton("Developer", (d, w) -> web("https://github.com/omar-rashadooz"))
                .show();
    }

    private void web(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast("No browser found");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (drawer.getVisibility() == View.VISIBLE) {
            drawer.setVisibility(View.GONE);
            return;
        }
        for (Tab t : tabs) {
            if (t.changed()) {
                confirm("Exit without saving?", this::finish);
                return;
            }
        }
        finish();
    }
}
