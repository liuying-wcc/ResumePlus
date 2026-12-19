package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.Pattern;
import static com.wcc.server.service.ResumeVersions.require;

/** Item numbers match the read tools (one-based). No arbitrary JSON paths. */
public record ResumePatch(List<Target> scope,List<Change> changes) {
    public record Target(String contentId,int itemIndex,String field,String op) {}
    public record Change(Target target,JsonNode oldValue,JsonNode newValue) {}
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern FACT=Pattern.compile("[0-9]+(?:[.,][0-9]+)*[%％万亿倍]?|[a-zA-Z][a-zA-Z0-9+#.]*");
    private static final Pattern MODULE=Pattern.compile("项目经历|工作经历|实习经历|教育经历|教育背景|专业技能|荣誉奖项|求职意向");
    private static final Map<String,Integer> TYPES=Map.of("项目经历",4,"工作经历",2,"实习经历",2,
            "教育经历",3,"教育背景",3,"专业技能",5,"荣誉奖项",8,"求职意向",1);
    private static final Pattern ORDINAL=Pattern.compile("第([一二三四五六七八九十]|[0-9]{1,4})(?:段|条|个|项)");
    private static final Map<Integer,Set<String>> ENTRY_FIELDS=Map.of(
            2,Set.of("company","position","startDate","endDate","description"),
            3,Set.of("school","major","degree","studyType","startDate","endDate"),
            4,Set.of("name","role","description","highlights"),
            5,Set.of("content"));

    private static String text(JsonNode value,String evidence,boolean literal) {
        require(value!=null && value.isTextual());
        return validateText(value.textValue().strip(),evidence,literal);
    }

    static String validateText(String s,String evidence,boolean literal) {
        require(!s.isEmpty() && s.length()<=10000 && !s.contains("<") && !s.contains(">")
                && !s.matches("(?is).*(待补充|待填写|已隐藏|xx+%|占位符|\\{\\{).*"));
        if(literal) require(evidence.contains(s));
        Set<String> sources=new HashSet<>();
        FACT.matcher(evidence).results().forEach(m->sources.add(m.group()));
        var facts=FACT.matcher(s);
        while(facts.find()) require(sources.contains(facts.group()));
        return s;
    }

    private static void original(JsonNode stored,JsonNode old) {
        require(stored!=null && old!=null && ResumeReadService.clean(
                JSON.convertValue(stored,Object.class)
        ).equals(JSON.convertValue(old,Object.class)));
        require(!old.toString().contains("[已隐藏]"));
    }

    public void apply(ObjectNode doc,String instruction) {
        require(scope!=null && changes!=null && !scope.isEmpty() && scope.size()<=30 && changes.size()==scope.size());
        require(!instruction.matches("(?s).*(不要修改|不要改写|只给建议|仅提供建议|只做分析).*"));
        Set<Integer> types=new HashSet<>();
        MODULE.matcher(instruction).results().forEach(m->types.add(TYPES.get(m.group())));
        var remaining=new HashSet<>(scope);
        var paths=new HashSet<String>();
        var structural=new HashSet<String>();
        var touched=new HashSet<String>();
        require(remaining.size()==scope.size());
        for(Change change:changes) {
            require(change!=null && change.target()!=null && remaining.remove(change.target()));
            Target t=change.target();
            require(t.field()!=null && t.op()!=null && t.itemIndex()>=0);
            require(paths.add(t.contentId()+"/"+t.itemIndex()+"/"+t.field()));
            JsonNode row=null;
            for(var candidate:doc.path("content"))
                if(candidate.path("id").asText().equals(t.contentId())) row=candidate;
            require(row!=null && row.path("moduleData").isObject());
            int kind=row.path("moduleType").asInt();
            require(types.isEmpty() || types.contains(kind));
            ObjectNode data=(ObjectNode)row.get("moduleData");
            boolean list=ENTRY_FIELDS.containsKey(kind);
            var ordinal=ORDINAL.matcher(instruction);
            if(list && ordinal.find()) {
                String number=ordinal.group(1);
                int n="一二三四五六七八九十".indexOf(number)+1;
                if(n==0) n=Integer.parseInt(number);
                if(!ordinal.find()) require(t.itemIndex()==n);
            }
            boolean first=touched.add(t.contentId());
            require(!structural.contains(t.contentId()));
            if(!"UPDATE".equals(t.op())) {
                require(first && list && "items".equals(t.field()) && t.itemIndex()>0);
                structural.add(t.contentId());
                if(!data.has("items")) data.putArray("items");
                require(data.path("items").isArray());
                var items=(ArrayNode)data.get("items");
                int index=t.itemIndex()-1;
                if("DELETE".equals(t.op())) {
                    require(instruction.matches("(?is).*(删除|删掉|去掉|移除|remove|delete).*") && index<items.size());
                    original(items.get(index),change.oldValue());
                    items.remove(index);
                } else {
                    require("ADD".equals(t.op()) && instruction.matches("(?is).*(增加|新增|添加|加上|补充|add|append).*")
                            && index<=items.size() && change.newValue() instanceof ObjectNode
                            && change.newValue().size()>0 && (change.oldValue()==null || change.oldValue().isNull()));
                    var fields=change.newValue().fields();
                    while(fields.hasNext()) {
                        var field=fields.next();
                        require(ENTRY_FIELDS.get(kind).contains(field.getKey()));
                        if ("highlights".equals(field.getKey())) {
                            require(field.getValue().isArray());
                            for(var line:field.getValue()) text(line,instruction,true);
                        } else text(field.getValue(),instruction,true);
                    }
                    items.insert(index,change.newValue());
                }
                continue;
            }
            if(list) {
                require(t.itemIndex()>0 && data.path("items").path(t.itemIndex()-1).isObject()
                        && ENTRY_FIELDS.get(kind).contains(t.field()));
                data=(ObjectNode)data.get("items").get(t.itemIndex()-1);
            } else {
                require(t.itemIndex()==0);
                if(kind==1) {
                    require("position".equals(t.field()) && data.path("intent").isObject());
                    data=(ObjectNode)data.get("intent");
                } else require((kind==6 || kind==8) && "content".equals(t.field()));
            }
            var stored=data.get(t.field());
            if ("highlights".equals(t.field())) {
                original(stored,change.oldValue());
                var next=change.newValue();
                require(stored.isArray() && next!=null && next.isArray() && next.size()==stored.size()
                        && !stored.equals(next));
                var lines=JSON.createArrayNode();
                for(int i=0;i<next.size();i++) {
                    require(next.get(i).isTextual());
                    String old=stored.get(i).asText();
                    String line=ResumeRichText.normalize(old,next.get(i).asText());
                    lines.add(validateText(line,old+" "+instruction,false));
                }
                require(!stored.equals(lines));
                data.set(t.field(),lines);
                continue;
            }
            require(stored!=null && stored.isTextual());
            if (Set.of("description","content").contains(t.field())) {
                var rich=new ResumeRichText(stored.asText());
                require(change.oldValue()!=null && !change.oldValue().toString().contains("[已隐藏]")
                        && JSON.valueToTree(rich.material()).equals(change.oldValue()));
                data.put(t.field(),rich.merge(change.newValue(),ORDINAL.matcher(instruction).replaceAll("")));
            } else {
                original(stored,change.oldValue());
                String next=text(change.newValue(),instruction,true);
                require(!next.equals(change.oldValue().asText()));
                data.put(t.field(),next);
            }
        }
    }
}
