package com.example.aispringboot.controller;

import com.example.aispringboot.agent.AgentDtos;
import com.example.aispringboot.agent.AiAgentClient;
import com.example.aispringboot.agent.PsychologicalToolFactory;
import com.example.aispringboot.agent.RagService;
import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.command.AiTextRequest;
import com.example.aispringboot.emotion.CrisisAssessment;
import com.example.aispringboot.emotion.EmotionRuleEngine;
import com.example.aispringboot.emotion.EmotionSnapshot;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * AI 能力中心：把后端已有的 RAG、情绪、危机、工具能力直接暴露成可操作的接口，
 * 方便演示与联调，不依赖大模型 key。
 */
@RestController
@RequestMapping("/api/ai")
public class AiCapabilityController {

    @Resource
    private AiAgentClient aiAgentClient;

    @Resource
    private RagService ragService;

    @Resource
    private EmotionRuleEngine emotionRuleEngine;

    @Resource
    private PsychologicalToolFactory toolFactory;

    /**
     * 智能层状态：是否在线、索引了多少个知识块。
     */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Optional<AgentDtos.HealthResponse> health = aiAgentClient.healthInfo();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("agentOnline", health.map(item -> "ok".equalsIgnoreCase(item.status())).orElse(false));
        data.put("indexedChunks", health.map(AgentDtos.HealthResponse::indexedChunks).orElse(0));
        return Result.ok(data);
    }

    /**
     * RAG 检索：返回 Top-K 片段、拼装好的上下文和耗时。
     */
    @GetMapping("/search")
    public Result<Map<String, Object>> search(@RequestParam String q,
                                              @RequestParam(defaultValue = "4") int topK) {
        long started = System.nanoTime();
        RagService.RagResult result = ragService.retrieve(q, topK);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("query", q);
        data.put("references", result.references());
        data.put("context", result.context());
        data.put("latencyMs", (System.nanoTime() - started) / 1_000_000);
        return Result.ok(data);
    }

    /**
     * 结构化情绪分析（规则层，毫秒级，不依赖大模型）。
     */
    @PostMapping("/emotion")
    public Result<EmotionSnapshot> emotion(@RequestBody AiTextRequest request) {
        return Result.ok(emotionRuleEngine.analyze(request.text()));
    }

    /**
     * 危机评估（规则层）。
     */
    @PostMapping("/risk")
    public Result<CrisisAssessment> risk(@RequestBody AiTextRequest request) {
        return Result.ok(emotionRuleEngine.assess(request.text()));
    }

    /**
     * 工具层：情绪趋势（userId 从 JWT 取，不接受前端传）。
     */
    @GetMapping("/tools/emotion-trend")
    public Result<Map<String, String>> emotionTrend(@RequestParam(defaultValue = "7") int days) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(Map.of("output", toolFactory.forUser(userId).emotionTrend(days)));
    }

    /**
     * 工具层：知识检索。
     */
    @GetMapping("/tools/knowledge")
    public Result<Map<String, String>> knowledge(@RequestParam String q) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(Map.of("output", toolFactory.forUser(userId).searchKnowledge(q)));
    }

    /**
     * 工具层：危机评估（带处理建议）。
     */
    @PostMapping("/tools/risk")
    public Result<Map<String, String>> riskTool(@RequestBody AiTextRequest request) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(Map.of("output", toolFactory.forUser(userId).assessRisk(request.text())));
    }
}
