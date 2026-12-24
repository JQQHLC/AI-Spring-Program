package com.example.aispringboot.service;

import cn.hutool.http.HtmlUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.agent.AgentDtos;
import com.example.aispringboot.agent.AiAgentClient;
import com.example.aispringboot.dto.command.KnowledgeArticleSaveDTO;
import com.example.aispringboot.dto.response.KnowledgeArticleResponseDTO;
import com.example.aispringboot.entity.KnowledgeCategory;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.KnowledgeCategoryMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * 知识库文件上传：PDF / DOCX / TXT / MD -> Python 解析 -> 建成知识文章 -> 自动切片入索引。
 *
 * 上传的文档会作为「上传文档」分类下的普通文章存在，因此后台可以直接编辑、上下线、删除，
 * 删除时会走已有的索引清理逻辑，不需要额外维护一套文档表。
 */
@Service
public class KnowledgeDocumentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "txt", "md", "docx");
    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final int MAX_CONTENT_CHARS = 200_000;
    private static final String CATEGORY_CODE = "uploaded_docs";

    @Resource
    private KnowledgeArticleService knowledgeArticleService;

    @Resource
    private KnowledgeCategoryMapper knowledgeCategoryMapper;

    @Resource
    private AiAgentClient aiAgentClient;

    @Transactional(rollbackFor = Exception.class)
    public KnowledgeArticleResponseDTO upload(MultipartFile file, Long authorId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要上传的文档");
        }
        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename()
                : "document.txt";
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException("只支持 PDF / TXT / MD / DOCX 格式");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException("文档不能超过 10MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException("读取上传文件失败：" + e.getMessage());
        }

        AgentDtos.ExtractedDocument extracted = aiAgentClient.extractDocument(originalName, bytes)
                .orElseThrow(() -> new BusinessException("文档解析失败，请确认 ai-agent 服务已启动"));

        String text = extracted.text() == null ? "" : extracted.text().trim();
        if (text.isBlank()) {
            throw new BusinessException("没有从文档中提取到文字，扫描版 PDF 请先做 OCR");
        }
        if (text.length() > MAX_CONTENT_CHARS) {
            text = text.substring(0, MAX_CONTENT_CHARS) + "\n\n（文档过长，已截断）";
        }

        Long categoryId = ensureUploadCategory();
        KnowledgeArticleSaveDTO dto = new KnowledgeArticleSaveDTO();
        dto.setCategoryId(categoryId);
        dto.setTitle(truncate(StringUtils.hasText(extracted.title()) ? extracted.title() : originalName, 200));
        dto.setSummary(truncate(text.replaceAll("\\s+", " "), 500));
        dto.setContent(toHtml(text));
        dto.setTags("上传文档," + extension);
        dto.setStatus(1);
        return knowledgeArticleService.create(dto, authorId);
    }

    /**
     * 上传文档统一放进「上传文档」分类，找不到就自动创建，避免要求管理员先建分类。
     */
    private Long ensureUploadCategory() {
        KnowledgeCategory existing = knowledgeCategoryMapper.selectOne(
                new LambdaQueryWrapper<KnowledgeCategory>()
                        .eq(KnowledgeCategory::getCategoryCode, CATEGORY_CODE));
        if (existing != null) {
            return existing.getId();
        }
        KnowledgeCategory category = KnowledgeCategory.builder()
                .parentId(0L)
                .categoryName("上传文档")
                .categoryCode(CATEGORY_CODE)
                .description("通过 PDF / TXT / MD / DOCX 上传自动入库的文档")
                .sortOrder(99)
                .status(1)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        knowledgeCategoryMapper.insert(category);
        return category.getId();
    }

    private String toHtml(String text) {
        return "<p>" + HtmlUtil.escape(text).replace("\n", "<br>") + "</p>";
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        String value = text.trim();
        return value.length() <= max ? value : value.substring(0, max);
    }

    private String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        return index < 0 ? "" : filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }
}
