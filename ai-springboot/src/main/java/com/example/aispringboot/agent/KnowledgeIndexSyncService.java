package com.example.aispringboot.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.entity.KnowledgeArticle;
import com.example.aispringboot.entity.KnowledgeCategory;
import com.example.aispringboot.mapper.KnowledgeArticleMapper;
import com.example.aispringboot.mapper.KnowledgeCategoryMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

/**
 * 知识库 -> 向量索引的同步。
 *
 * 只在“已发布”状态下入索引；草稿/下线/删除都会把旧块清掉。
 * 同步失败只记日志，不影响文章本身的保存。
 */
@Service
public class KnowledgeIndexSyncService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeIndexSyncService.class);

    private final AiAgentClient client;
    private final KnowledgeArticleMapper articleMapper;
    private final KnowledgeCategoryMapper categoryMapper;
    private final Executor executor;

    public KnowledgeIndexSyncService(AiAgentClient client,
                                     KnowledgeArticleMapper articleMapper,
                                     KnowledgeCategoryMapper categoryMapper,
                                     @Qualifier("agentSyncExecutor") Executor executor) {
        this.client = client;
        this.articleMapper = articleMapper;
        this.categoryMapper = categoryMapper;
        this.executor = executor;
    }

    /**
     * 在事务提交后再同步，避免事务回滚了索引却已经更新。
     */
    public void syncAfterCommit(KnowledgeArticle article, String categoryName) {
        if (article == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit(article, categoryName);
                }
            });
        } else {
            submit(article, categoryName);
        }
    }

    public void deleteAfterCommit(String articleId) {
        if (articleId == null || articleId.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(() -> client.delete(articleId));
                }
            });
        } else {
            executor.execute(() -> client.delete(articleId));
        }
    }

    private void submit(KnowledgeArticle article, String categoryName) {
        executor.execute(() -> {
            try {
                if (article.getStatus() != null && article.getStatus() == 1) {
                    client.upsert(toAgentArticle(article, categoryName));
                } else {
                    client.delete(article.getId());
                }
            } catch (Exception e) {
                log.warn("索引同步异常 article={}：{}", article.getId(), e.getMessage());
            }
        });
    }

    /**
     * 全量重建：把已发布文章全部推给 Python。返回写入块数，失败返回 -1。
     */
    public int rebuildNow() {
        List<KnowledgeArticle> articles = articleMapper.selectList(
                new LambdaQueryWrapper<KnowledgeArticle>().eq(KnowledgeArticle::getStatus, 1));
        Map<Long, String> categoryNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgeCategory::getId, KnowledgeCategory::getCategoryName,
                        (left, right) -> left));

        List<AgentDtos.AgentArticle> payload = articles.stream()
                .map(article -> toAgentArticle(article, categoryNames.get(article.getCategoryId())))
                .toList();

        int chunks = client.rebuild(payload);
        log.info("全量重建索引：文章 {} 篇，块 {} 个", payload.size(), chunks);
        return chunks;
    }

    private AgentDtos.AgentArticle toAgentArticle(KnowledgeArticle article, String categoryName) {
        return new AgentDtos.AgentArticle(
                article.getId(),
                article.getTitle(),
                article.getContent(),
                article.getCategoryId(),
                categoryName,
                article.getTags());
    }
}
