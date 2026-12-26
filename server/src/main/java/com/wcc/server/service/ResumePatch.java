package com.wcc.server.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import com.wcc.pojo.enums.ModuleTypeEnum;
import java.util.*;


/** Python specifies order and sparse changes. Every source belongs to the verified snapshot. */
public record ResumePatch(List<Section> sections,List<String> deleted) {
    public record Section(String id,String type,ObjectNode fields,List<Entry> entries) {}
    public record Entry(Integer source,ObjectNode fields) {}
    public static final class Correction extends com.wcc.common.exception.BaseException {
        public final String reason;
        Correction(String reason) {
            super(com.wcc.common.result.ErrorCode.INVALID_ARGUMENT,reason);
            this.reason=reason;
        }
    }
    private static final Map<ModuleTypeEnum,Set<String>> FIELDS=Map.of(
            ModuleTypeEnum.BASIC,Set.of("position","city","salary","status"),
            ModuleTypeEnum.WORK,Set.of("company","position","startDate","endDate","description"),
            ModuleTypeEnum.EDU,Set.of("school","major","degree","studyType","startDate","endDate"),
            ModuleTypeEnum.PROJECT,Set.of("name","role","description","highlights"),
            ModuleTypeEnum.SKILL,Set.of("content"),
            ModuleTypeEnum.CUSTOM,Set.of("title","content"),
            ModuleTypeEnum.HONORS,Set.of("content"));
    private static final Set<ModuleTypeEnum> LISTS=EnumSet.of(ModuleTypeEnum.WORK,ModuleTypeEnum.EDU,
            ModuleTypeEnum.PROJECT,ModuleTypeEnum.SKILL);

    static void check(boolean ok) {
        if(!ok) throw new Correction("INVALID_ENTRY");
    }

    private static void write(ModuleTypeEnum kind,ObjectNode target,ObjectNode fields) {
        check(fields!=null);
        fields.fields().forEachRemaining(field->{
            var key=field.getKey();
            var value=field.getValue();
            check(FIELDS.get(kind).contains(key));
            if("highlights".equals(key)) {
                check(value.isArray());
                var lines=JsonNodeFactory.instance.arrayNode();
                var old=target.path(key);
                for(int i=0;i<Math.max(old.size(),value.size());i++) {
                    if(i>=value.size()) {
                        ResumePrivacy.restore(old.path(i).asText(""),"",false);
                        continue;
                    }
                    check(value.get(i).isTextual());
                    lines.add(ResumePrivacy.restore(old.path(i).asText(""),value.get(i).asText(),false));
                }
                target.set(key,lines);
            } else {
                check(value.isTextual());
                target.put(key,ResumePrivacy.restore(target.path(key).asText(""),value.asText(),
                        "description".equals(key) || "content".equals(key)));
            }
        });
    }

    private static void update(ModuleTypeEnum kind,ObjectNode data,Section section) {
        if(LISTS.contains(kind)) {
            check(section.entries()!=null && section.fields()!=null && section.fields().isEmpty());
            var old=data.path("items");
            var items=JsonNodeFactory.instance.arrayNode();
            var used=new HashSet<Integer>();
            for(var entry:section.entries()) {
                check(entry!=null && entry.fields()!=null);
                var item=JsonNodeFactory.instance.objectNode();
                if(entry.source()!=null) {
                    int i=entry.source()-1;
                    check(used.add(i) && old.path(i).isObject());
                    item=(ObjectNode)old.get(i);
                } else check(!entry.fields().isEmpty());
                write(kind,item,entry.fields());
                items.add(item);
            }
            if(!items.isEmpty() || old.isArray()) data.set("items",items);
            return;
        }
        check(section.entries()==null && section.fields()!=null);
        if(kind==ModuleTypeEnum.BASIC) {
            if(data.path("headerHidden").asBoolean()) data.remove("headerHidden");
            if(section.fields().isEmpty()) return;
            if(!data.hasNonNull("intent")) data.putObject("intent");
            check(data.get("intent").isObject());
            data=(ObjectNode)data.get("intent");
        }
        write(kind,data,section.fields());
        if(kind==ModuleTypeEnum.CUSTOM && (section.id()==null || section.fields().has("title"))
                && data.path("title").asText("").isBlank()) throw new Correction("INVALID_SECTION");
    }

    public void apply(ObjectNode doc) {
        check(sections!=null && deleted!=null);
        var original=doc.path("content");
        var byId=new HashMap<String,ObjectNode>();
        ObjectNode basic=null;
        for(var row:original) {
            if(row.path("moduleType").asInt()==1) basic=(ObjectNode)row;
            if(row==basic && row.path("moduleData").path("headerHidden").asBoolean()) continue;
            check(byId.put(row.path("id").asText(),(ObjectNode)row)==null);
        }
        var removed=new HashMap<Integer,String>();
        for(var id:deleted) {
            var row=byId.remove(id);
            check(row!=null);
            removed.put(row.path("moduleType").asInt(),id);
        }
        var kinds=EnumSet.noneOf(ModuleTypeEnum.class);
        var result=JsonNodeFactory.instance.arrayNode();
        for(var section:sections) {
            check(section!=null && section.type()!=null);
            ModuleTypeEnum kind;
            try {kind=ModuleTypeEnum.valueOf(section.type());}
            catch(IllegalArgumentException ex) {throw new Correction("INVALID_SECTION");}
            if(kind!=ModuleTypeEnum.CUSTOM && !kinds.add(kind)) throw new Correction("INVALID_SECTION");
            ObjectNode row;
            if(section.id()!=null) {
                row=byId.remove(section.id());
                check(row!=null && row.path("moduleType").asInt()==kind.getCode());
            } else if(kind==ModuleTypeEnum.BASIC && basic!=null) {
                row=basic;
            } else {
                // 同一轮删除又新建唯一的原生模块时，生成一张可独立采纳的更新卡片。
                String previous=kind==ModuleTypeEnum.CUSTOM ? null : removed.get(kind.getCode());
                String id=previous==null ? Long.toString(-IdWorker.getId()) : previous;
                row=JsonNodeFactory.instance.objectNode().put("id",id).put("moduleType",kind.getCode());
                var data=row.putObject("moduleData");
                if(LISTS.contains(kind)) data.putArray("items");
                if(kind==ModuleTypeEnum.BASIC) data.put("contentSchemaVersion",2);
            }
            update(kind,(ObjectNode)row.get("moduleData"),section);
            if(kind==ModuleTypeEnum.BASIC) result.insert(0,row);
            else result.add(row);
        }
        check(byId.isEmpty());
        if(basic!=null && !kinds.contains(ModuleTypeEnum.BASIC)) {
            // Presentation and private identity stay attached to the resume.
            ((ObjectNode)basic.get("moduleData")).put("headerHidden",true);
            result.insert(0,basic);
        }
        if(!result.equals(original)) {
            int order=0;
            for(var row:result) ((ObjectNode)row).put("sortOrder",row.path("moduleType").asInt()==1?0:(order+=10));
            doc.set("content",result);
        }
    }
}
