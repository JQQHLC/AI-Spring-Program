package com.example.aispringboot.dto.response;

import cn.hutool.core.util.StrUtil;
import com.example.aispringboot.common.TimeFormatter;
import com.example.aispringboot.entity.KnowledgeArticle;
import lombok.Data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 知识文章返回结构（列表、详情、编辑回显共用）。
 * tagArray 是把 tags 逗号串拆开后的数组，前端详情页直接遍历它。
 */
@Data
public class KnowledgeArticleResponseDTO {

    private String id;

    private Long categoryId;

    /** 分类名称，列表页直接展示 */
    private String categoryName;

    private String title;

    private String summary;

    /** 正文(HTML) */
    private String content;

    private String coverImage;

    /** 原始标签串 */
    private String tags;

    /** 拆分后的标签数组 */
    private List<String> tagArray;

    private Long authorId;

    /** 作者名称 */
    private String authorName;

    private Integer readCount;

    private Integer status;

    private String publishedAt;

    private String createdAt;

    private String updatedAt;

    public static KnowledgeArticleResponseDTO from(KnowledgeArticle article, String categoryName, String authorName) {
        if (article == null) {
            return null;
        }
        KnowledgeArticleResponseDTO dto = new KnowledgeArticleResponseDTO();
        dto.setId(article.getId());
        dto.setCategoryId(article.getCategoryId());
        dto.setCategoryName(categoryName);
        dto.setTitle(article.getTitle());
        dto.setSummary(article.getSummary());
        dto.setContent(article.getContent());
        dto.setCoverImage(article.getCoverImage());
        dto.setTags(article.getTags());
        dto.setTagArray(splitTags(article.getTags()));
        dto.setAuthorId(article.getAuthorId());
        dto.setAuthorName(authorName);
        dto.setReadCount(article.getReadCount() == null ? 0 : article.getReadCount());
        dto.setStatus(article.getStatus());
        dto.setPublishedAt(TimeFormatter.format(article.getPublishedAt()));
        dto.setCreatedAt(TimeFormatter.format(article.getCreatedAt()));
        dto.setUpdatedAt(TimeFormatter.format(article.getUpdatedAt()));
        return dto;
    }

    /** 把 "焦虑,情绪管理" 这样的标签串拆成数组 */
    public static List<String> splitTags(String tags) {
        if (StrUtil.isBlank(tags)) {
            return new ArrayList<>();
        }
        return Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .toList();
    }
}
