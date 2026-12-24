package com.example.aispringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.aispringboot.entity.KnowledgeArticle;
import org.apache.ibatis.annotations.Mapper;

/**
 * 知识文章 Mapper。
 */
@Mapper
public interface KnowledgeArticleMapper extends BaseMapper<KnowledgeArticle> {
}
