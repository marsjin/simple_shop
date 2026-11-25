package com.simpleshop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simpleshop.entity.AccessLog;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AccessLogMapper extends BaseMapper<AccessLog> {
}
