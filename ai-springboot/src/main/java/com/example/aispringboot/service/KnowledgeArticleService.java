package com.example.aispringboot.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.agent.KnowledgeIndexSyncService;
import com.example.aispringboot.common.PageUtil;
import com.example.aispringboot.dto.command.KnowledgeArticleSaveDTO;
import com.example.aispringboot.dto.response.KnowledgeArticleResponseDTO;
import com.example.aispringboot.entity.KnowledgeArticle;
import com.example.aispringboot.entity.KnowledgeCategory;
import com.example.aispringboot.entity.User;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.KnowledgeArticleMapper;
import com.example.aispringboot.mapper.KnowledgeCategoryMapper;
import com.example.aispringboot.mapper.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 知识文章业务逻辑（列表、详情、新增、编辑、上下架、删除）。
 */
@Service
public class KnowledgeArticleService {

    /** 文章状态：草稿 */
    public static final int STATUS_DRAFT = 0;
    /** 文章状态：已发布 */
    public static final int STATUS_PUBLISHED = 1;
    /** 文章状态：已下线 */
    public static final int STATUS_OFFLINE = 2;

    @Resource
    private KnowledgeArticleMapper knowledgeArticleMapper;

    @Resource
    private KnowledgeCategoryMapper knowledgeCategoryMapper;

    @Resource
    private UserMapper userMapper;

    /** 文章发布/下线/删除后，把变化同步到 Python 侧的向量索引 */
    @Resource
    private KnowledgeIndexSyncService knowledgeIndexSyncService;

    /**
     * 分页查询。
     *
     * @param onlyPublished 只看已发布（前台知识库用），后台传 false 可以看草稿/已下线
     */
    public IPage<KnowledgeArticleResponseDTO> page(long current, long size, String title, Long categoryId,
                                                   Integer status, String sortField, String sortDirection,
                                                   boolean onlyPublished) {
        LambdaQueryWrapper<KnowledgeArticle> wrapper = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(title)) {
            wrapper.like(KnowledgeArticle::getTitle, title.trim());
        }
        if (categoryId != null) {
            wrapper.eq(KnowledgeArticle::getCategoryId, categoryId);
        }
        if (onlyPublished) {
            wrapper.eq(KnowledgeArticle::getStatus, STATUS_PUBLISHED);
        } else if (status != null) {
            wrapper.eq(KnowledgeArticle::getStatus, status);
        }

        boolean asc = "asc".equalsIgnoreCase(sortDirection);
        String field = StrUtil.blankToDefault(sortField, "updatedAt");
        switch (field) {
            case "readCount" -> wrapper.orderBy(true, asc, KnowledgeArticle::getReadCount);
            case "publishedAt" -> wrapper.orderBy(true, asc, KnowledgeArticle::getPublishedAt);
            case "createdAt" -> wrapper.orderBy(true, asc, KnowledgeArticle::getCreatedAt);
            default -> wrapper.orderBy(true, asc, KnowledgeArticle::getUpdatedAt);
        }

        List<KnowledgeArticle> records = knowledgeArticleMapper.selectList(wrapper);
        Map<Long, String> categoryNames = loadCategoryNames();
        Map<Long, String> authorNames = loadAuthorNames(records);

        List<KnowledgeArticleResponseDTO> dtos = records.stream()
                .map(article -> KnowledgeArticleResponseDTO.from(
                        article,
                        categoryNames.get(article.getCategoryId()),
                        authorNames.get(article.getAuthorId())))
                .toList();

        return PageUtil.slice(dtos, current, size);
    }

    /**
     * 文章详情（含正文），编辑回显与前台详情页共用。
     */
    public KnowledgeArticleResponseDTO detail(String id) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException("文章不存在");
        }
        return KnowledgeArticleResponseDTO.from(
                article,
                loadCategoryNames().get(article.getCategoryId()),
                loadAuthorNames(List.of(article)).get(article.getAuthorId()));
    }

    /**
     * 新增文章。前端可能已经生成 UUID（上传封面时生成的 businessId），没有就后端补一个。
     */
    @Transactional(rollbackFor = Exception.class)
    public KnowledgeArticleResponseDTO create(KnowledgeArticleSaveDTO dto, Long authorId) {
        if (!categoryExists(dto.getCategoryId())) {
            throw new BusinessException("分类不存在，请重新选择");
        }
        String id = StrUtil.isNotBlank(dto.getId()) ? dto.getId() : UUID.randomUUID().toString();
        if (knowledgeArticleMapper.selectById(id) != null) {
            throw new BusinessException("文章已存在，请刷新后重试");
        }

        LocalDateTime now = LocalDateTime.now();
        int status = dto.getStatus() == null ? STATUS_DRAFT : dto.getStatus();

        KnowledgeArticle article = KnowledgeArticle.builder()
                .id(id)
                .categoryId(dto.getCategoryId())
                .title(dto.getTitle().trim())
                .summary(dto.getSummary())
                .content(dto.getContent())
                .coverImage(dto.getCoverImage())
                .tags(dto.getTags())
                .authorId(authorId)
                .readCount(0)
                .status(status)
                .publishedAt(status == STATUS_PUBLISHED ? now : null)
                .createdAt(now)
                .updatedAt(now)
                .build();
        knowledgeArticleMapper.insert(article);
        knowledgeIndexSyncService.syncAfterCommit(article, loadCategoryNames().get(article.getCategoryId()));

        return KnowledgeArticleResponseDTO.from(article,
                loadCategoryNames().get(article.getCategoryId()),
                loadAuthorNames(List.of(article)).get(article.getAuthorId()));
    }

    /**
     * 编辑文章。
     */
    @Transactional(rollbackFor = Exception.class)
    public KnowledgeArticleResponseDTO update(String id, KnowledgeArticleSaveDTO dto) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException("文章不存在");
        }
        if (!categoryExists(dto.getCategoryId())) {
            throw new BusinessException("分类不存在，请重新选择");
        }

        article.setCategoryId(dto.getCategoryId());
        article.setTitle(dto.getTitle().trim());
        article.setSummary(dto.getSummary());
        article.setContent(dto.getContent());
        article.setCoverImage(dto.getCoverImage());
        article.setTags(dto.getTags());
        if (dto.getStatus() != null) {
            article.setStatus(dto.getStatus());
            if (dto.getStatus() == STATUS_PUBLISHED && article.getPublishedAt() == null) {
                article.setPublishedAt(LocalDateTime.now());
            }
        }
        article.setUpdatedAt(LocalDateTime.now());
        knowledgeArticleMapper.updateById(article);

        String categoryName = loadCategoryNames().get(article.getCategoryId());
        knowledgeIndexSyncService.syncAfterCommit(article, categoryName);

        return KnowledgeArticleResponseDTO.from(article,
                categoryName,
                loadAuthorNames(List.of(article)).get(article.getAuthorId()));
    }

    /**
     * 发布 / 下线。
     */
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(String id, Integer status) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException("文章不存在");
        }
        article.setStatus(status);
        if (status == STATUS_PUBLISHED && article.getPublishedAt() == null) {
            article.setPublishedAt(LocalDateTime.now());
        }
        article.setUpdatedAt(LocalDateTime.now());
        knowledgeArticleMapper.updateById(article);
        knowledgeIndexSyncService.syncAfterCommit(article, loadCategoryNames().get(article.getCategoryId()));
    }

    /**
     * 删除文章。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        KnowledgeArticle article = knowledgeArticleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException("文章不存在");
        }
        knowledgeArticleMapper.deleteById(id);
        knowledgeIndexSyncService.deleteAfterCommit(id);
    }

    private boolean categoryExists(Long categoryId) {
        return categoryId != null && knowledgeCategoryMapper.selectById(categoryId) != null;
    }

    private Map<Long, String> loadCategoryNames() {
        List<KnowledgeCategory> categories = knowledgeCategoryMapper.selectList(null);
        return categories.stream().collect(Collectors.toMap(
                KnowledgeCategory::getId, KnowledgeCategory::getCategoryName, (a, b) -> a));
    }

    private Map<Long, String> loadAuthorNames(List<KnowledgeArticle> articles) {
        if (articles == null || articles.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> authorIds = articles.stream()
                .map(KnowledgeArticle::getAuthorId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        if (authorIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<User> users = userMapper.selectBatchIds(authorIds);
        return users.stream().collect(Collectors.toMap(
                User::getId, User::getDisplayName, (a, b) -> a));
    }
}
