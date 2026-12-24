package com.example.aispringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.aispringboot.entity.KnowledgeCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 知识文章分类 Mapper。
 */
@Mapper
public interface KnowledgeCategoryMapper extends BaseMapper<KnowledgeCategory> {
}
