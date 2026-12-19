package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.wcc.server.service.ResumeVersions.require;

/** Keep the editor's markup server-side. Only visible text slots go to the model. */
final class ResumeRichText {
    private static final String SPACE = "(?:[\\s\\p{Z}\\u200B\\uFEFF]|&nbsp;|&#160;|&#xA0;)";
    private static final String BR = "<br\\s*/?>";
    private static final String BLOCK = "(?:p|div|blockquote|ul|ol|li)";
    private static final Pattern EMPTY = Pattern.compile("(?i)<(p|div|li|span|b|strong|i|em|s|u|blockquote|ol|ul)\\b[^>]*>"
            + "(?:" + SPACE + "|" + BR + ")*</\\1>");
    private static final Pattern BREAKS = Pattern.compile("(?i)" + BR + "(?:" + SPACE + "*" + BR + ")+");
    private static final Pattern EDGES = Pattern.compile("(?i)(<" + BLOCK + "\\b[^>]*>|^)" + SPACE + "*" + BR
            + "|" + BR + SPACE + "*(?=</?" + BLOCK + "\\b|$)");
    private static final Pattern AFTER_BLOCK = Pattern.compile("(?i)(</" + BLOCK + ">)" + SPACE + "*(?:" + BR + ")?\\s*");
    private static final Pattern BEFORE_BLOCK = Pattern.compile("(?i)\\s+(?=<" + BLOCK + "\\b)");
    private static final Pattern TOKEN = Pattern.compile("<(?:[^<>\"']|\"[^\"]*\"|'[^']*')+>|[^<>\\r\\n]+|\\R|[<>]");
    private static final Pattern MARKER = Pattern.compile(
            "^(?:[0-9]+(?:\\.[0-9]+)+[、.）)]?\\s+|[(（][0-9一二三四五六七八九十]+[)）]|[0-9]+[、)）．:：]|[0-9]+\\.(?![0-9])"
            + "|[一二三四五六七八九十]+[、．.]|[①-⑳•●▪]|[-*+]\\s+)\\s*");
    private static final Pattern BLANK = Pattern.compile("^[\\s\\p{Z}\\u200B\\uFEFF]+|[\\s\\p{Z}\\u200B\\uFEFF]+$");

    private record Slot(int start, int end, String visible) {}
    private final String html;
    private final List<Slot> slots = new ArrayList<>();

    ResumeRichText(String source) {
        String compact = source.strip();
        for (int i=0; i<12; i++) {
            String next = EMPTY.matcher(compact).replaceAll("");
            if (next.equals(compact)) break;
            compact = next;
        }
        compact = BREAKS.matcher(compact).replaceAll("<br>");
        compact = EDGES.matcher(compact).replaceAll("$1");
        compact = AFTER_BLOCK.matcher(compact).replaceAll("$1");
        html = BEFORE_BLOCK.matcher(compact).replaceAll("");
        var tokens = TOKEN.matcher(html);
        while (tokens.find()) {
            String raw = tokens.group();
            if (raw.startsWith("<") && raw.endsWith(">")) continue;
            String value = HtmlUtils.htmlUnescape(raw).replace('\u00a0',' ');
            String visible = BLANK.matcher(value).replaceAll("");
            if (!visible.isEmpty()) slots.add(new Slot(tokens.start(),tokens.end(),visible));
        }
    }

    Object material() {
        var values = slots.stream().map(slot -> ResumeReadService.clean(slot.visible())).toList();
        return values.size() > 1 ? values : values.isEmpty() ? "" : values.get(0);
    }

    private static String body(String text) {
        return MARKER.matcher(text).replaceFirst("");
    }

    static String normalize(String original,String proposed) {
        String clean = BLANK.matcher(proposed.replaceAll("\\h*(?:\\R\\h*)+"," ")).replaceAll("");
        require(!clean.contains("**") && !clean.contains("~~~") && !clean.startsWith("# "));
        String prefix = original.substring(0, original.length()-body(original).length());
        String value = body(clean);
        if (body(original).isBlank() && !prefix.isEmpty()) return original;
        require(!value.isBlank());
        return prefix + value;
    }

    String merge(JsonNode replacement, String evidence) {
        require(replacement!=null && (replacement.isTextual() || replacement.isArray()));
        var values = new ArrayList<String>();
        if (replacement.isArray()) {
            for (var item:replacement) {
                require(item.isTextual());
                values.add(item.asText());
            }
        } else if (slots.size()>1) {
            replacement.asText().lines().filter(line -> !line.isBlank()).forEach(values::add);
        } else values.add(replacement.asText());
        require(values.size()==Math.max(1,slots.size()));
        if (slots.isEmpty()) {
            String next=normalize("",values.get(0));
            ResumePatch.validateText(next,evidence,false);
            return HtmlUtils.htmlEscape(next,"UTF-8");
        }
        StringBuilder out=new StringBuilder();
        int cursor=0;
        boolean changed=false;
        for (int i=0;i<slots.size();i++) {
            Slot slot=slots.get(i);
            String old=slot.visible();
            String next=normalize(old,values.get(i));
            String gap=html.substring(cursor,slot.start());
            if (i>0 && gap.isBlank() && (gap.contains("\n") || gap.contains("\r"))) out.append("<br>");
            else out.append(gap);
            String raw=html.substring(slot.start(),slot.end());
            if (next.equals(old)) out.append(raw);
            else {
                ResumePatch.validateText(next,old+" "+evidence,false);
                String trimmed=raw.strip();
                int start=raw.indexOf(trimmed);
                out.append(raw,0,start).append(HtmlUtils.htmlEscape(next,"UTF-8"))
                        .append(raw,start+trimmed.length(),raw.length());
                changed=true;
            }
            cursor=slot.end();
        }
        require(changed);
        return out.append(html,cursor,html.length()).toString()
                .replaceAll("(?:\\r?\\n[\\t ]*){2,}","\n");
    }
}
