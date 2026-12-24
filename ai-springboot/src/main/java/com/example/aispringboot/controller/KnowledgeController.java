package com.example.aispringboot.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.agent.KnowledgeIndexSyncService;
import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.command.KnowledgeArticleSaveDTO;
import com.example.aispringboot.dto.command.KnowledgeArticleStatusDTO;
import com.example.aispringboot.dto.response.KnowledgeArticleResponseDTO;
import com.example.aispringboot.dto.response.KnowledgeCategoryDTO;
import com.example.aispringboot.service.KnowledgeArticleService;
import com.example.aispringboot.service.KnowledgeCategoryService;
import com.example.aispringboot.service.KnowledgeDocumentService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 知识库接口：分类树 + 文章增删改查、上下架。
 */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    @Resource
    private KnowledgeArticleService knowledgeArticleService;

    @Resource
    private KnowledgeCategoryService knowledgeCategoryService;

    @Resource
    private KnowledgeIndexSyncService knowledgeIndexSyncService;

    @Resource
    private KnowledgeDocumentService knowledgeDocumentService;

    /**
     * 分类树（前台/后台共用，只返回启用中的分类）。
     */
    @GetMapping("/category/tree")
    public Result<List<KnowledgeCategoryDTO>> categoryTree() {
        return Result.ok(knowledgeCategoryService.tree());
    }

    /**
     * 文章分页。
     * 管理员能看到草稿和已下线；普通用户/未登录只返回已发布文章。
     */
    @GetMapping("/article/page")
    public Result<IPage<KnowledgeArticleResponseDTO>> articlePage(
            @RequestParam(required = false) Long current,
            @RequestParam(required = false) Long currentPage,
            @RequestParam(defaultValue = "10") Long size,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String sortField,
            @RequestParam(required = false) String sortDirection) {

        long pageNum = firstNonNull(current, currentPage, 1L);
        boolean onlyPublished = !JwtTokenUtil.isCurrentUserAdmin();
        Integer effectiveStatus = onlyPublished ? null : status;
        return Result.ok(knowledgeArticleService.page(
                pageNum, size, title, categoryId, effectiveStatus, sortField, sortDirection, onlyPublished));
    }

    /**
     * 文章详情。
     */
    @GetMapping("/article/{id}")
    public Result<KnowledgeArticleResponseDTO> articleDetail(@PathVariable String id) {
        return Result.ok(knowledgeArticleService.detail(id));
    }

    /**
     * 新增文章（管理员）。
     */
    @PostMapping("/article")
    public Result<KnowledgeArticleResponseDTO> create(@Valid @RequestBody KnowledgeArticleSaveDTO dto) {
        Long authorId = JwtTokenUtil.requireCurrentUserId();
        JwtTokenUtil.requireAdmin();
        return Result.ok(knowledgeArticleService.create(dto, authorId));
    }

    /**
     * 编辑文章（管理员）。
     */
    @PutMapping("/article/{id}")
    public Result<KnowledgeArticleResponseDTO> update(@PathVariable String id,
                                                      @Valid @RequestBody KnowledgeArticleSaveDTO dto) {
        JwtTokenUtil.requireAdmin();
        return Result.ok(knowledgeArticleService.update(id, dto));
    }

    /**
     * 发布 / 下线（管理员）。
     */
    @PutMapping("/article/{id}/status")
    public Result<Void> changeStatus(@PathVariable String id,
                                     @Valid @RequestBody KnowledgeArticleStatusDTO dto) {
        JwtTokenUtil.requireAdmin();
        knowledgeArticleService.changeStatus(id, dto.getStatus());
        return Result.ok();
    }

    /**
     * 删除文章（管理员）。
     */
    @DeleteMapping("/article/{id}")
    public Result<Void> delete(@PathVariable String id) {
        JwtTokenUtil.requireAdmin();
        knowledgeArticleService.delete(id);
        return Result.ok();
    }

    /**
     * 上传知识库文档（管理员）：PDF / TXT / MD / DOCX。
     * 解析后自动创建为「上传文档」分类下的文章，并触发切片入索引。
     */
    @PostMapping("/document/upload")
    public Result<KnowledgeArticleResponseDTO> uploadDocument(@RequestParam("file") MultipartFile file) {
        JwtTokenUtil.requireAdmin();
        Long authorId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(knowledgeDocumentService.upload(file, authorId));
    }

    /**
     * 重建向量索引（管理员）。
     * 文章发布/编辑会自动增量同步，这里是换模型、换环境或首次启动时的兜底入口。
     */
    @PostMapping("/index/rebuild")
    public Result<Map<String, Object>> rebuildIndex() {
        JwtTokenUtil.requireAdmin();
        int chunks = knowledgeIndexSyncService.rebuildNow();
        return Result.ok(Map.of("chunks", chunks));
    }

    private long firstNonNull(Long... values) {
        for (Long value : values) {
            if (Objects.nonNull(value)) {
                return value;
            }
        }
        return 1L;
    }
}
