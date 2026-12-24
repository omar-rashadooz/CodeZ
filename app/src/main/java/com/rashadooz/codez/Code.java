package com.rashadooz.codez;

import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.widget.TextView;

import java.util.*;
import java.util.regex.*;

import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.SimpleAnalyzeManager;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

final class Code {
    private static String ext(String name) {
        String e = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (e.equals("h")) return "c";
        if (e.equals("cc") || e.equals("cxx") || e.equals("hpp")) return "cpp";
        if (e.equals("htm") || e.equals("xml")) return "html";
        if (e.equals("s")) return "asm";
        if (e.equals("kts")) return "kt";
        return e;
    }

    private static String keywords(String e) {
        String c = "auto break case char const continue default do double else enum extern float for goto if int long return short signed sizeof static struct switch typedef union unsigned void volatile while bool true false NULL include define";
        switch (e) {
            case "c": return c;
            case "cpp": return c + " class public private protected virtual override template typename namespace using new delete this try catch throw nullptr constexpr";
            case "java": return c + " class interface extends implements package import public private protected final abstract new this super try catch finally throw throws null boolean byte var record";
            case "cs": return c + " class interface namespace using public private protected internal new this base var string bool null async await foreach in override virtual sealed readonly";
            case "kt": return "fun val var class object interface package import if else when for while do return break continue null true false this super is in as try catch finally throw override private public data companion suspend";
            case "py": return "and as assert async await break class continue def del elif else except finally for from global if import in is lambda None nonlocal not or pass raise return True False try while with yield self";
            case "js": return "async await break case catch class const continue default delete do else export extends false finally for from function if import in instanceof let new null of return static super switch this throw true try typeof undefined var void while yield";
            case "rs": return "as async await break const continue crate else enum extern false fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait true type unsafe use where while i32 i64 u8 u32 u64 usize f64 bool str String";
            case "go": return "break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var nil true false int string bool byte error";
            case "asm": return "mov add sub mul div inc dec cmp jmp je jne jg jl call ret push pop lea and or xor not shl shr int syscall ldr str bl b bx section global db dw dd dq eax ebx ecx edx rax rbx rcx rdx rsp rbp";
            default: return "";
        }
    }

    static Language language(String name) {
        String e = ext(name);
        if (!Arrays.asList("c", "cpp", "java", "cs", "kt", "py", "js", "rs", "go", "asm", "html", "css").contains(e))
            return new EmptyLanguage();
        Set<String> words = new HashSet<>(Arrays.asList(keywords(e).split(" ")));
        boolean html = e.equals("html"), css = e.equals("css"), asm = e.equals("asm"), py = e.equals("py");
        String comment = html ? "<!--[\\s\\S]*?(?:-->|$)" : py ? "#.*" : asm ? ";.*|//.*"
                : css ? "/\\*[\\s\\S]*?(?:\\*/|$)" : "//.*|/\\*[\\s\\S]*?(?:\\*/|$)";
        String string = (py ? "\"\"\"[\\s\\S]*?(?:\"\"\"|$)|'\'\'[\\s\\S]*?(?:'\'\'|$)|" : "")
                + "\"(?:\\\\.|[^\"\\\\\\n])*\"?|'(?:\\\\.|[^'\\\\\\n])*'?"
                + (e.equals("js") || e.equals("go") ? "|`(?:\\\\[\\s\\S]|[^`\\\\])*`?" : "");
        // groups: comment, string, number, tag, word
        Pattern pattern = Pattern.compile("(" + comment + ")|(" + string + ")|(\\b\\d[\\w.]*)|"
                + (html ? "(</?[\\w-]+|/?>)" : "($^)") + "|([A-Za-z_][\\w" + (css ? "-" : "") + "]*)");
        return new EmptyLanguage() {
            private final AnalyzeManager manager = new SimpleAnalyzeManager<Object>() {
                @Override
                protected Styles analyze(StringBuilder text, Delegate<Object> delegate) {
                    MappedSpans.Builder spans = new MappedSpans.Builder();
                    long normal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);
                    spans.addIfNeeded(0, 0, normal);
                    Matcher m = pattern.matcher(text);
                    int[] at = {0, 0, 0}; // index, line, column
                    while (!delegate.isCancelled() && m.find()) {
                        int color;
                        if (m.group(1) != null) color = EditorColorScheme.COMMENT;
                        else if (m.group(2) != null) color = html && text.lastIndexOf("<", m.start()) <= text.lastIndexOf(">", m.start())
                                ? EditorColorScheme.TEXT_NORMAL : EditorColorScheme.LITERAL;
                        else if (m.group(3) != null) color = EditorColorScheme.LITERAL;
                        else if (m.group(4) != null) color = EditorColorScheme.HTML_TAG;
                        else {
                            String w = m.group(5);
                            char after = m.end() < text.length() ? text.charAt(m.end()) : ' ';
                            if (words.contains(asm ? w.toLowerCase(Locale.ROOT) : w)) color = EditorColorScheme.KEYWORD;
                            else if (css && after == ':' || html && after == '=') color = EditorColorScheme.ATTRIBUTE_NAME;
                            else if (after == '(') color = EditorColorScheme.FUNCTION_NAME;
                            else continue;
                        }
                        move(text, at, m.start());
                        spans.addIfNeeded(at[1], at[2], TextStyle.makeStyle(color));
                        while (at[0] < m.end()) {
                            move(text, at, at[0] + 1);
                            if (at[2] == 0) spans.addIfNeeded(at[1], 0, TextStyle.makeStyle(color));
                        }
                        spans.addIfNeeded(at[1], at[2], normal);
                    }
                    move(text, at, text.length());
                    spans.determine(at[1]);
                    return new Styles(spans.build());
                }
            };

            @Override
            public AnalyzeManager getAnalyzeManager() {
                return manager;
            }
        };
    }

    private static void move(CharSequence text, int[] at, int to) {
        while (at[0] < to) {
            if (text.charAt(at[0]++) == '\n') {
                at[1]++;
                at[2] = 0;
            } else at[2]++;
        }
    }

    static void colors(EditorColorScheme c) {
        c.setColor(EditorColorScheme.KEYWORD, Ui.PURPLE);
        c.setColor(EditorColorScheme.FUNCTION_NAME, Ui.CYAN);
        c.setColor(EditorColorScheme.LITERAL, 0xFFA7F3A0);
        c.setColor(EditorColorScheme.COMMENT, 0xFF6B7699);
        c.setColor(EditorColorScheme.HTML_TAG, 0xFFFF7AB6);
        c.setColor(EditorColorScheme.ATTRIBUTE_NAME, 0xFFFFC857);
    }

    static void icon(TextView view, String name) {
        String e = ext(name);
        List<String> known = Arrays.asList("c", "cpp", "py", "html", "css", "js", "java", "kt", "asm", "cs", "rs", "go");
        int[] colors = {0xFF5C9DFF, 0xFF2F6FDB, 0xFFE0B000, 0xFFE8622C, 0xFF2D8CFF, 0xFFC9A800,
                0xFFE05A47, 0xFF9B59F6, 0xFF6B7280, 0xFF2EA043, 0xFFB7652B, 0xFF00A7C4};
        int i = known.indexOf(e);
        String label = i < 0 ? "≡" : e.equals("cpp") ? "C++" : e.equals("cs") ? "C#" : e.equals("html") ? "<>" : e.toUpperCase(Locale.ROOT);
        int size = Ui.dp(view.getContext(), (int) (view.getTextSize() / view.getResources().getDisplayMetrics().density) + 8);
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(i < 0 ? Ui.LINE : colors[i]);
        canvas.drawRoundRect(new RectF(0, 0, size, size), size / 5f, size / 5f, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(size * (label.length() > 2 ? 0.36f : 0.5f));
        canvas.drawText(label, size / 2f, size / 2f - (p.ascent() + p.descent()) / 2, p);
        view.setCompoundDrawablesWithIntrinsicBounds(new BitmapDrawable(view.getResources(), b), null, null, null);
        view.setCompoundDrawablePadding(size / 3);
    }
}
