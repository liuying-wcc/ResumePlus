package com.wcc.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wcc.pojo.entity.Company;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CompanyMapper extends BaseMapper<Company> {
}
