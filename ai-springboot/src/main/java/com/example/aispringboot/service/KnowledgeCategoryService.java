package com.example.aispringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.dto.response.KnowledgeCategoryDTO;
import com.example.aispringboot.entity.KnowledgeCategory;
import com.example.aispringboot.mapper.KnowledgeCategoryMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识文章分类业务逻辑。
 */
@Service
public class KnowledgeCategoryService {

    @Resource
    private KnowledgeCategoryMapper knowledgeCategoryMapper;

    /**
     * 分类树。顶级分类 parentId = 0，子分类挂到 children 上。
     */
    public List<KnowledgeCategoryDTO> tree() {
        List<KnowledgeCategory> categories = knowledgeCategoryMapper.selectList(
                new LambdaQueryWrapper<KnowledgeCategory>()
                        .eq(KnowledgeCategory::getStatus, 1)
                        .orderByAsc(KnowledgeCategory::getSortOrder)
                        .orderByAsc(KnowledgeCategory::getId));

        List<KnowledgeCategoryDTO> all = categories.stream()
                .map(KnowledgeCategoryDTO::from)
                .toList();

        Map<Long, List<KnowledgeCategoryDTO>> byParent = all.stream()
                .filter(item -> item.getParentId() != null)
                .collect(Collectors.groupingBy(KnowledgeCategoryDTO::getParentId));

        List<KnowledgeCategoryDTO> roots = new ArrayList<>();
        for (KnowledgeCategoryDTO item : all) {
            boolean isRoot = item.getParentId() == null || item.getParentId() == 0L;
            item.setChildren(byParent.getOrDefault(item.getId(), new ArrayList<>()));
            if (isRoot) {
                roots.add(item);
            }
        }
        return roots;
    }

    /**
     * 根据ID取分类名，找不到返回 null（列表展示用）。
     */
    public String getCategoryName(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        KnowledgeCategory category = knowledgeCategoryMapper.selectById(categoryId);
        return category == null ? null : category.getCategoryName();
    }

    /**
     * 分类是否存在且启用。
     */
    public boolean exists(Long categoryId) {
        if (categoryId == null) {
            return false;
        }
        return knowledgeCategoryMapper.selectById(categoryId) != null;
    }
}
