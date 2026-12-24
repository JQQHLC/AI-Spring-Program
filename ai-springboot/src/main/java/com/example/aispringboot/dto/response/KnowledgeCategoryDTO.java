package com.example.aispringboot.dto.response;

import com.example.aispringboot.entity.KnowledgeCategory;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 知识分类返回结构（树形）。
 */
@Data
public class KnowledgeCategoryDTO {

    private Long id;

    private Long parentId;

    private String categoryName;

    private String categoryCode;

    private String description;

    private Integer sortOrder;

    /** 子分类 */
    private List<KnowledgeCategoryDTO> children = new ArrayList<>();

    public static KnowledgeCategoryDTO from(KnowledgeCategory category) {
        KnowledgeCategoryDTO dto = new KnowledgeCategoryDTO();
        dto.setId(category.getId());
        dto.setParentId(category.getParentId());
        dto.setCategoryName(category.getCategoryName());
        dto.setCategoryCode(category.getCategoryCode());
        dto.setDescription(category.getDescription());
        dto.setSortOrder(category.getSortOrder());
        return dto;
    }
}
