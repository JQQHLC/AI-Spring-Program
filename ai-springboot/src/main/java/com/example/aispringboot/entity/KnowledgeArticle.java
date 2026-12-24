package com.example.aispringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 知识文章实体，对应表 knowledge_article。
 * 主键是 36 位 UUID 字符串（不是自增数字）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("knowledge_article")
public class KnowledgeArticle {

    /** 文章ID(UUID)，由前端生成或后端补生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 分类ID */
    @TableField("category_id")
    private Long categoryId;

    /** 文章标题 */
    private String title;

    /** 文章摘要 */
    private String summary;

    /** 文章内容(HTML) */
    private String content;

    /** 封面图片相对路径 */
    @TableField("cover_image")
    private String coverImage;

    /** 标签，逗号分隔 */
    private String tags;

    /** 作者ID */
    @TableField("author_id")
    private Long authorId;

    /** 阅读次数 */
    @TableField("read_count")
    private Integer readCount;

    /** 状态 0:草稿 1:已发布 2:已下线 */
    private Integer status;

    /** 发布时间 */
    @TableField("published_at")
    private LocalDateTime publishedAt;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
