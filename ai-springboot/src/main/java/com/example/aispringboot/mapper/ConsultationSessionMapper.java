package com.example.aispringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.aispringboot.entity.ConsultationSession;
import org.apache.ibatis.annotations.Mapper;

/**
 * 咨询会话表 Mapper。
 * 注意：漏写 @Mapper 会导致 Spring 启动时找不到该 Bean，整个应用启动失败。
 */
@Mapper
public interface ConsultationSessionMapper extends BaseMapper<ConsultationSession> {
}
