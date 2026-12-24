package com.rashadooz.codez;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.*;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

final class Ollama {
    private static final String HOST = "http://127.0.0.1:11434";
    private final MainActivity activity;
    private final JSONArray history = new JSONArray();
    private final StringBuilder chat = new StringBuilder();
    private volatile HttpURLConnection live;
    private String model, lastReply = "";
    private boolean busy;
    private TextView output;
    private ScrollView scroll;

    Ollama(MainActivity activity) { this.activity = activity; }

    void show() {
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Ui.BG);
        LinearLayout top = new LinearLayout(activity);
        HorizontalScrollView topScroll = new HorizontalScrollView(activity);
        topScroll.addView(top);
        page.addView(topScroll);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        TextView pick = Ui.chip(top, model == null ? "Choose model" : model, true, null);
        pick.setOnClickListener(v -> models(pick));
        CheckBox attach = new CheckBox(activity);
        attach.setText("Send file");
        top.addView(attach);
        output = new TextView(activity);
        output.setTextColor(Ui.TEXT);
        output.setTextSize(Ui.size);
        output.setTextIsSelectable(true);
        scroll = new ScrollView(activity);
        scroll.addView(output);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        EditText input = new EditText(activity);
        input.setTextColor(Ui.TEXT);
        input.setHint("Ask the model...");
        input.setMaxLines(4);
        page.addView(input);
        LinearLayout bar = new LinearLayout(activity);
        page.addView(bar);
        Ui.chip(bar, "Send", true, v -> {
            String q = input.getText().toString().trim();
            if (!q.isEmpty() && ask(q, attach.isChecked())) input.setText("");
        });
        Ui.chip(bar, "Suggest", false, v ->
                ask("Suggest the next lines for this file. Reply with one short code block.", true));
        Ui.chip(bar, "Insert code", false, v -> {
            Matcher m = Pattern.compile("```[^\\n]*\\n(.*?)```", Pattern.DOTALL).matcher(lastReply);
            if (!m.find()) { toast("No code block in the last reply"); return; }
            activity.insert(m.group(1));
            dialog.dismiss();
        });
        Ui.chip(bar, "Stop", false, v -> {
            HttpURLConnection c = live;
            if (c != null) new Thread(c::disconnect).start();
        });
        Ui.chip(bar, "Close", false, v -> dialog.dismiss());
        dialog.setContentView(page);
        dialog.show();
        render("");
    }

    private HttpURLConnection connect(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(HOST + path).openConnection();
        c.setConnectTimeout(5000);
        return c;
    }

    private void models(TextView pick) {
        new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(
                    connect("/api/tags").getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder all = new StringBuilder();
                for (String line; (line = in.readLine()) != null; ) all.append(line);
                JSONArray list = new JSONObject(all.toString()).getJSONArray("models");
                String[] names = new String[list.length()];
                for (int i = 0; i < names.length; i++) names[i] = list.getJSONObject(i).getString("name");
                activity.runOnUiThread(() -> new AlertDialog.Builder(activity).setTitle("Models")
                        .setItems(names, (d, i) -> { model = names[i]; pick.setText(model); }).show());
            } catch (Exception e) {
                activity.runOnUiThread(() -> toast("Start the server in Termux: ollama serve"));
            }
        }).start();
    }

    private boolean ask(String question, boolean withFile) {
        if (model == null) { toast("Choose a model first"); return false; }
        if (busy) { toast("Wait or press Stop"); return false; }
        String content = question;
        if (withFile) {
            String code = activity.code();
            if (code.length() > 8000) code = code.substring(code.length() - 8000);
            content += "\n\nFile " + activity.fileName() + ":\n```\n" + code + "\n```";
        }
        JSONObject body = new JSONObject();
        try {
            history.put(new JSONObject().put("role", "user").put("content", content));
            body.put("model", model).put("messages", history).put("stream", true);
        } catch (Exception e) { return false; }
        busy = true;
        chat.append("\n**You:** ").append(question).append("\n\n**").append(model).append(":**\n");
        render("…");
        String payload = body.toString();
        new Thread(() -> {
            StringBuilder reply = new StringBuilder();
            String error = "";
            try {
                HttpURLConnection c = connect("/api/chat");
                live = c;
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(payload.getBytes(StandardCharsets.UTF_8));
                }
                BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                long shown = 0;
                for (String line; (line = in.readLine()) != null; ) {
                    JSONObject part = new JSONObject(line).optJSONObject("message");
                    if (part != null) reply.append(part.optString("content"));
                    if (System.currentTimeMillis() - shown > 200) {
                        shown = System.currentTimeMillis();
                        String now = reply.toString();
                        activity.runOnUiThread(() -> render(now));
                    }
                }
                in.close();
            } catch (Exception e) {
                error = "\n(stopped: " + e.getMessage() + ")";
            }
            String text = reply.toString(), end = error;
            activity.runOnUiThread(() -> {
                lastReply = text;
                chat.append(text).append(end).append("\n");
                try { history.put(new JSONObject().put("role", "assistant").put("content", text)); }
                catch (Exception ignored) { }
                busy = false;
                live = null;
                render("");
            });
        }).start();
        return true;
    }

    private void render(String pending) {
        SpannableStringBuilder s = new SpannableStringBuilder();
        boolean code = false;
        for (String line : (chat + pending).split("\n", -1)) {
            if (line.trim().startsWith("```")) { code = !code; continue; }
            int start = s.length();
            if (code) {
                s.append(line);
                span(s, new TypefaceSpan("monospace"), start);
                span(s, new BackgroundColorSpan(Ui.PANEL), start);
                span(s, new ForegroundColorSpan(Ui.CYAN), start);
            } else if (line.matches("#{1,6} .*")) {
                inline(s, line.replaceFirst("#+ ", ""));
                span(s, new StyleSpan(Typeface.BOLD), start);
                span(s, new ForegroundColorSpan(Ui.PURPLE), start);
            } else {
                inline(s, line.replaceFirst("^(\\s*)[*-] ", "$1• "));
            }
            s.append('\n');
        }
        output.setText(s);
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }

    // **bold**, *italic* and `code`
    private void inline(SpannableStringBuilder s, String line) {
        Matcher m = Pattern.compile("`([^`]+)`|\\*\\*(.+?)\\*\\*|\\*([^*\\s][^*]*)\\*").matcher(line);
        int last = 0;
        while (m.find()) {
            s.append(line, last, m.start());
            int start = s.length();
            if (m.group(1) != null) {
                s.append(m.group(1));
                span(s, new TypefaceSpan("monospace"), start);
                span(s, new ForegroundColorSpan(Ui.CYAN), start);
            } else if (m.group(2) != null) {
                s.append(m.group(2));
                span(s, new StyleSpan(Typeface.BOLD), start);
            } else {
                s.append(m.group(3));
                span(s, new StyleSpan(Typeface.ITALIC), start);
            }
            last = m.end();
        }
        s.append(line.substring(last));
    }

    private void span(SpannableStringBuilder s, Object what, int start) {
        s.setSpan(what, start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
