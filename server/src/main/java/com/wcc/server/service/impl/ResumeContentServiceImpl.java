package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.*;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.server.repository.*;
import com.wcc.server.service.ResumeContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ResumeContentServiceImpl implements ResumeContentService {
    private final com.wcc.server.service.ResumeReadService readGuard;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private Resume owned(Long id, Long user) {
        Resume r = resumeRepository.lambdaQuery().eq(Resume::getId,id).eq(Resume::getIsDeleted,0).last("FOR UPDATE").one();
        if (r == null || !Objects.equals(r.getUserId(),user)) throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        return r;
    }
    private List<ResumeContent> rows(Long id) {
        return resumeContentRepository.lambdaQuery().eq(ResumeContent::getResumeId,id).eq(ResumeContent::getIsDeleted,0)
            .orderByAsc(ResumeContent::getSortOrder).orderByAsc(ResumeContent::getId).list();
    }
    private ResumeContent record(Long resumeId, Long id) {
        ResumeContent c = resumeContentRepository.getById(id);
        if (c == null || c.getIsDeleted()!=0 || !Objects.equals(c.getResumeId(),resumeId)) throw new BaseException(ErrorCode.NOT_FOUND, "模块不存在");
        return c;
    }
    private void touch(Resume r) {
        r.setUpdateTime(LocalDateTime.now()); r.setLastCompileTime(r.getUpdateTime()); r.setUpdateUser(r.getUserId()); resumeRepository.updateById(r);
    }
    private Map<String,Object> custom(Map<String,Object> data) {
        if (data == null || !(data.get("title") instanceof String title) || title.trim().isEmpty())
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块名称不能为空");
        if (!(data.getOrDefault("content", "") instanceof String)) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块内容格式错误");
        return new HashMap<>(Map.of("title",title.trim(),"content",data.getOrDefault("content","")));
    }
    private ContentVO vo(ResumeContent c) { return ContentVO.builder().id(c.getId()).moduleType(c.getModuleType().getCode()).moduleData(c.getModuleData()).sortOrder(c.getSortOrder()).build(); }
    @Override @Transactional
    public ContentVO createModule(Long id, Long user, Integer code, Map<String,Object> data) {
        readGuard.writable(id,user);
        Resume r=owned(id,user); List<ResumeContent> all=rows(id);
        int order=all.stream().map(ResumeContent::getSortOrder).filter(Objects::nonNull).max(Integer::compareTo).orElse(0)+10;
        var kind=Arrays.stream(ModuleTypeEnum.values()).filter(type->type.getCode().equals(code==null?6:code))
                .findFirst().orElseThrow(()->new BaseException(ErrorCode.INVALID_ARGUMENT));
        if(kind==ModuleTypeEnum.BASIC || (kind!=ModuleTypeEnum.CUSTOM && all.stream().anyMatch(x->x.getModuleType()==kind)))
            throw new BaseException(ErrorCode.INVALID_ARGUMENT,"模块已存在");
        Map<String,Object> initial=kind==ModuleTypeEnum.CUSTOM ? custom(data)
                : kind==ModuleTypeEnum.HONORS ? Map.of("content","") : Map.of("items",List.of());
        ResumeContent c=ResumeContent.builder().resumeId(id).moduleType(kind).moduleData(initial).sortOrder(order).isDeleted((byte)0).build();
        resumeContentRepository.save(c); touch(r); return vo(c);
    }
    @Override @Transactional
    public void updateModule(Long id, Long user, Long contentId, Map<String,Object> data) {
        readGuard.writable(id,user);
        Resume r=owned(id,user); ResumeContent c=record(id,contentId);
        if(data==null) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块内容不能为空");
        c.setModuleData(c.getModuleType()==ModuleTypeEnum.CUSTOM ? custom(data) : new HashMap<>(data));
        resumeContentRepository.updateById(c); touch(r);
    }
    @Override @Transactional
    public void deleteModule(Long id, Long user, Long contentId) {
        readGuard.writable(id,user);
        Resume r=owned(id,user); ResumeContent c=record(id,contentId);
        if(c.getModuleType()==ModuleTypeEnum.BASIC) throw new BaseException(ErrorCode.INVALID_ARGUMENT, "基本信息承载简历配置，请使用隐藏功能");
        c.setIsDeleted((byte)1); resumeContentRepository.updateById(c); touch(r);
    }
    @Override @Transactional
    public void reorder(Long id, Long user, List<Long> ids) {
        readGuard.writable(id,user);
        Resume r=owned(id,user); List<ResumeContent> all=rows(id).stream().filter(c->c.getModuleType()!=ModuleTypeEnum.BASIC).toList();
        Set<Long> expected=new HashSet<>(); all.forEach(c->expected.add(c.getId()));
        if(ids==null || ids.size()!=expected.size() || new HashSet<>(ids).size()!=ids.size() || !expected.equals(new HashSet<>(ids)))
            throw new BaseException(ErrorCode.CONFLICT, "模块列表已变化，请刷新后重试");
        Map<Long,ResumeContent> byId=new HashMap<>(); all.forEach(c->byId.put(c.getId(),c));
        for(int i=0;i<ids.size();i++){ ResumeContent c=byId.get(ids.get(i)); c.setSortOrder((i+1)*10); resumeContentRepository.updateById(c); }
        touch(r);
    }
    /** Idempotent migration, serialized by the owning resume row lock. */
    @Override @Transactional
    @SuppressWarnings("unchecked")
    public void initialize(Long id, Long user) {
        Resume r=owned(id,user);
        if (readGuard.busy(id,user)) return;
        List<ResumeContent> all=new ArrayList<>(rows(id));
        ResumeContent basic=all.stream().filter(c->c.getModuleType()==ModuleTypeEnum.BASIC).findFirst().orElse(null);
        Map<String,Object> presentation=basic!=null && basic.getModuleData()!=null && basic.getModuleData().get("presentation") instanceof Map<?,?> m ? new HashMap<>((Map<String,Object>)m) : new HashMap<>();
        Template template=r.getTemplateId()==null?null:templateRepository.getById(r.getTemplateId());
        List<Integer> defaults=template!=null && template.getConfigJson()!=null && template.getConfigJson().getSectionOrder()!=null ? template.getConfigJson().getSectionOrder() : List.of(2,4,3,5,6,8);
        List<Integer> types=new ArrayList<>();
        Object legacy=presentation.remove("sectionOrder");
        for(Object t:legacy instanceof List<?> list?list:defaults) if(t instanceof Number n && List.of(2,3,4,5,6,8).contains(n.intValue()) && !types.contains(n.intValue())) types.add(n.intValue());
        for(int t:defaults) if(!types.contains(t) && t!=1) types.add(t);
        for(int t:List.of(2,3,4,5,6,8)) if(!types.contains(t)) types.add(t);
        boolean legacyFormat=basic==null || basic.getModuleData()==null || !(basic.getModuleData().get("contentSchemaVersion") instanceof Number version) || version.intValue()!=2;
        boolean changed=legacy!=null || legacyFormat;
        for(ModuleTypeEnum type:ModuleTypeEnum.values()) {
            if(!legacyFormat || type==ModuleTypeEnum.CUSTOM || all.stream().anyMatch(c->c.getModuleType()==type)) continue;
            Map<String,Object> data=new HashMap<>();
            if(type==ModuleTypeEnum.BASIC) data.put("intent",Map.of("status","","city","","position","","salary",""));
            else if(type==ModuleTypeEnum.HONORS) {
                Object honors=all.stream().filter(c->c.getModuleType()==ModuleTypeEnum.EDU).map(ResumeContent::getModuleData).filter(Objects::nonNull).map(m->m.get("honors")).filter(Objects::nonNull).findFirst().orElse("");
                data.put("content",honors);
            } else data.put("items",new ArrayList<>());
            ResumeContent c=ResumeContent.builder().resumeId(id).moduleType(type).moduleData(data).sortOrder(type==ModuleTypeEnum.BASIC?0:(types.indexOf(type.getCode())+1)*10).isDeleted((byte)0).build();
            resumeContentRepository.save(c); all.add(c); changed=true;
        }
        List<ResumeContent> expanded=new ArrayList<>();
        for(ResumeContent c:all) {
            if(c.getModuleType()==ModuleTypeEnum.CUSTOM && c.getModuleData()!=null && c.getModuleData().get("items") instanceof List<?> items) {
                for(Object value:items) if(value instanceof Map<?,?> item) {
                    Map<String,Object> data=new HashMap<>(); data.put("title",Objects.toString(item.get("title"),"")); data.put("content",Objects.toString(item.get("content"),""));
                    ResumeContent part=ResumeContent.builder().resumeId(id).moduleType(ModuleTypeEnum.CUSTOM).moduleData(data).sortOrder(c.getSortOrder()).isDeleted((byte)0).build();
                    resumeContentRepository.save(part); expanded.add(part);
                }
                c.setIsDeleted((byte)1); resumeContentRepository.updateById(c); changed=true;
            } else expanded.add(c);
        }
        if(changed) {
            expanded.sort(legacy!=null || legacyFormat ? Comparator.comparingInt(c->c.getModuleType()==ModuleTypeEnum.BASIC?-1:types.indexOf(c.getModuleType().getCode())) : Comparator.comparing(ResumeContent::getSortOrder,Comparator.nullsLast(Integer::compareTo)));
            int order=0;
            for(ResumeContent c:expanded){ c.setSortOrder(c.getModuleType()==ModuleTypeEnum.BASIC?0:(order+=10));
                if(c.getModuleType()==ModuleTypeEnum.BASIC && c.getModuleData()!=null){ Map<String,Object> data=new HashMap<>(c.getModuleData()); data.put("presentation",presentation); data.put("contentSchemaVersion",2); c.setModuleData(data); }
                resumeContentRepository.updateById(c);
            }
        }
    }
}
