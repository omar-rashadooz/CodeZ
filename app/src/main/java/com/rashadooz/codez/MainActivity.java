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

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(30, 30, 30));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        LinearLayout tools = row(root);
        button(tools, "New", v -> addTab(null, "untitled", ""));
        button(tools, "Open", v -> pickFile());
        button(tools, "Save", v -> save(current));
        button(tools, "Undo", v -> current.editor.undo());
        button(tools, "Redo", v -> current.editor.redo());
        button(tools, "Close", v -> close(current));
        button(tools, "About", v -> about());

        tabBar = row(root);
        area = new FrameLayout(this);
        root.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout symbols = row(root);
        String[] keys = {"Tab", "{", "}", "(", ")", "[", "]", "<", ">", ";", ":", "\"", "'",
                "=", "+", "-", "*", "/", "\\", "|", "&", "!", "#", "_", "."};
        for (String k : keys) {
            String text = k.equals("Tab") ? "    " : k;
            button(symbols, k, v -> current.editor.insertText(text, text.length()));
        }

        setContentView(root);
        addTab(null, "untitled", "");
    }

    private LinearLayout row(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout line = new LinearLayout(this);
        scroll.addView(line);
        parent.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        return line;
    }

    private Button button(LinearLayout parent, String text, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setFocusable(false);
        b.setOnClickListener(action);
        parent.addView(b);
        return b;
    }

    private void addTab(Uri uri, String name, String text) {
        Tab t = new Tab();
        t.uri = uri;
        t.name = name;
        t.editor = new CodeEditor(this);
        t.editor.setColorScheme(new SchemeDarcula());
        t.editor.setTypefaceText(Typeface.MONOSPACE);
        t.editor.setTextSize(14);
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
            Button b = button(tabBar, x.name, v -> show(x));
            b.setAlpha(x == t ? 1f : 0.5f);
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
        if (request == CREATE && saving != null) {
            saving.uri = uri;
            saving.name = nameOf(uri);
            save(saving);
            show(saving);
        } else if (request == OPEN) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, n);
                    if (bytes.size() > MAX_BYTES) throw new IOException("File is larger than 2 MB");
                }
                addTab(uri, nameOf(uri), new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            } catch (Exception e) {
                toast("Open failed: " + e.getMessage());
            }
        }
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
        for (Tab t : tabs) {
            if (t.changed()) {
                confirm("Exit without saving?", this::finish);
                return;
            }
        }
        finish();
    }
}
