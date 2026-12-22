package com.wcc.server.service;

import java.util.regex.*;
import java.util.*;
import org.springframework.web.util.HtmlUtils;

/** No attributes or active markup cross the AI boundary. */
final class ResumePrivacy {
    private static final String MASK="[已隐藏]";
    private static final Pattern PRIVATE=Pattern.compile("(?i)https?://[^\\s<>]+|data:image/[^\\s<>]+|[\\w.+-]+@[\\w.-]+|(?<!\\d)\\d[\\d -]{9,17}[\\dxX](?!\\d)");
    private static final Pattern TAG=Pattern.compile("(?i)<(/?)([a-z][a-z0-9]*)\\b[^<>]*>");
    private static final Set<String> ALLOWED=Set.of("p","br","div","b","strong","em","i","s","u","ol","ul","li","blockquote","span","h1","h2","h3","h4","h5","h6");
    private static final Pattern SAFE=Pattern.compile("</?(?:p|br|div|b|strong|em|i|s|u|ol|ul|li|blockquote|span|h[1-6])>|<br />|<ol start=\"[0-9]+\">");

    private static String text(String raw,List<String> secrets,boolean rich) {
        String value=rich?HtmlUtils.htmlUnescape(raw):raw;
        var matcher=PRIVATE.matcher(value);
        String masked=matcher.replaceAll(m->{secrets.add(m.group());return MASK;});
        return rich?HtmlUtils.htmlEscape(masked,"UTF-8"):masked;
    }
    static String mask(String raw,boolean rich,List<String> secrets) {
        if(!rich) return text(raw,secrets,false);
        var out=new StringBuilder();
        var tags=TAG.matcher(raw);
        int start=0;
        while(tags.find()) {
            out.append(text(raw.substring(start,tags.start()),secrets,true));
            String name=tags.group(2).toLowerCase(Locale.ROOT);
            if(ALLOWED.contains(name)) out.append("<").append(tags.group(1)).append(name).append(">");
            start=tags.end();
        }
        return out.append(text(raw.substring(start),secrets,true)).toString();
    }

    static String restore(String old,String value,boolean rich) {
        if(rich && SAFE.matcher(value).replaceAll("").contains("<")) throw new ResumePatch.Correction("INVALID_MARKUP");
        var secrets=new ArrayList<String>();
        mask(old,rich,secrets);
        String[] parts=value.split(Pattern.quote(MASK),-1);
        if(parts.length!=secrets.size()+1) throw new ResumePatch.Correction("PROTECTED_VALUE");
        var result=new StringBuilder(parts[0]);
        for(int i=0;i<secrets.size();i++) {
            var secret=secrets.get(i);
            result.append(rich?HtmlUtils.htmlEscape(secret,"UTF-8"):secret).append(parts[i+1]);
        }
        return result.toString();
    }
}
