package com.example.aispringboot.dto.command;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增/编辑知识文章的请求参数。
 * 前端 ArticleDialog.vue 提交的字段名与这里保持一致。
 */
@Data
public class KnowledgeArticleSaveDTO {

    /** 文章ID，新增时前端可能已经用 crypto.randomUUID() 生成，也可能不传 */
    @Size(max = 36, message = "文章ID长度不能超过36个字符")
    private String id;

    /** 分类ID */
    @NotNull(message = "请选择文章分类")
    private Long categoryId;

    /** 标题 */
    @NotBlank(message = "文章标题不能为空")
    @Size(max = 200, message = "文章标题最多200个字符")
    private String title;

    /** 摘要 */
    @Size(max = 1000, message = "文章摘要最多1000个字符")
    private String summary;

    /** 正文(HTML) */
    @NotBlank(message = "文章内容不能为空")
    @Size(max = 200000, message = "文章内容最多200000个字符")
    private String content;

    /** 封面图片相对路径 */
    @Size(max = 500, message = "封面图片路径最多500个字符")
    private String coverImage;

    /** 标签，逗号分隔 */
    @Size(max = 500, message = "标签最多500个字符")
    private String tags;

    /** 状态 0:草稿 1:已发布 2:已下线，新增不传默认草稿 */
    private Integer status;
}
