package com.example.aispringboot.controller;


import cn.hutool.json.JSONUtil;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.agent.ChatStreamEvent;
import com.example.aispringboot.agent.KnowledgeReference;
import com.example.aispringboot.aiservice.PsychologicalSupportService;
import com.example.aispringboot.aiservice.StructOutPut;
import com.example.aispringboot.common.Result;
import com.example.aispringboot.common.ResultCode;
import com.example.aispringboot.dto.command.ConsultationSessionCreateDTO;
import com.example.aispringboot.dto.command.ConsultationStreamDTO;
import com.example.aispringboot.dto.response.ConsultationMessageResponseDTO;
import com.example.aispringboot.dto.response.ConsultationSessionResponseDTO;
import com.example.aispringboot.service.ConsultationRecordService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/psychological-chat")
public class PsychologicalChat {
    @Autowired
    private PsychologicalSupportService psychologicalSupportService;

    @Autowired
    private ConsultationRecordService consultationRecordService;

    @PostMapping("/session/start")
    public Result<StructOutPut.StreamChatSession> startSession(@Valid @RequestBody ConsultationSessionCreateDTO createDTO) {
        // 获取当前用户
        String token = JwtTokenUtil.getCurrentToken();
        DecodedJWT jwt = JwtTokenUtil.verifyToken(token);
        Long userId = jwt.getClaim("userId").asLong();
        StructOutPut.StreamChatSession session = psychologicalSupportService.startSession(userId, createDTO);
        return Result.ok(session);
    }

    /**
     * 流式对话。
     *
     * SSE 事件约定：
     * - meta    : 正文前推送引用来源（references）
     * - message : 正文片段（保持旧的 {code,msg,data.content} 结构）
     * - error   : 出错时推送，前端显示可读原因
     * - done    : 结束标记
     *
     * 注意：这里不能再对每个事件做 delayElements(50ms)——那会给每个 token 额外加 50ms，
     * 一条长回复会被拖慢十几秒。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamChat(@Valid @RequestBody ConsultationStreamDTO streamDTO) {
        // 获取当前用户
        String token = JwtTokenUtil.getCurrentToken();
        DecodedJWT jwt = JwtTokenUtil.verifyToken(token);
        Long userId = jwt.getClaim("userId").asLong();

        if (userId == null) {
            return Flux.just(ServerSentEvent.<String>builder()
                    .event("error")
                    .data(JSONUtil.toJsonStr(Result.error(ResultCode.UNAUTHORIZED.getCode(), ResultCode.UNAUTHORIZED.getMessage(), "用户未登录")))
                    .build());
        }

        return psychologicalSupportService.streamPsychologicalChat(userId, streamDTO.getSessionId(), streamDTO.getUserMessage())
                .map(this::toServerSentEvent)
                // AI 调用失败（key 失效、额度用完、网络异常）时必须转成一条 error 事件，
                // 不能直接让 Flux 抛错：那样 Spring 会拿 text/event-stream 去序列化错误体，
                // 抛 HttpMessageNotWritableException，前端只收到一个断掉的连接。
                .onErrorResume(error -> Flux.just(errorEvent("AI 服务调用失败：" + rootMessage(error))))
                .concatWith(Flux.just(ServerSentEvent.<String>builder()
                        .event("done")
                        .data("{}")
                        .build()
                ));
    }

    private ServerSentEvent<String> toServerSentEvent(ChatStreamEvent event) {
        return switch (event.type()) {
            case META -> ServerSentEvent.<String>builder()
                    .event("meta")
                    .data(JSONUtil.toJsonStr(Result.ok(Map.of(
                            "references", referenceMaps(event.references()),
                            "riskLevel", event.riskLevel()))))
                    .build();
            case TOKEN -> ServerSentEvent.<String>builder()
                    .event("message")
                    .data(JSONUtil.toJsonStr(Result.ok(Map.of("content", event.content(), "type", "normal"))))
                    .build();
            case ERROR -> errorEvent(event.error());
        };
    }

    /**
     * Hutool 对 record 的序列化支持不稳定，这里显式转成 Map，保证前端能拿到 articleId。
     */
    private List<Map<String, Object>> referenceMaps(List<KnowledgeReference> references) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (references == null) {
            return result;
        }
        for (KnowledgeReference reference : references) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("articleId", reference.articleId());
            item.put("title", reference.title());
            item.put("categoryName", reference.categoryName());
            item.put("score", reference.score());
            item.put("snippet", reference.snippet());
            result.add(item);
        }
        return result;
    }

    private ServerSentEvent<String> errorEvent(String message) {
        return ServerSentEvent.<String>builder()
                .event("error")
                .data(JSONUtil.toJsonStr(Result.error(ResultCode.SYSTEM_ERROR.getCode(), message, null)))
                .build();
    }

    /**
     * 取出异常最里层的信息，避免把整条 Reactor 包装异常抛给前端。
     */
    private String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    /**
     * 会话列表。
     * 管理员看全部，普通用户只看自己的会话。
     * 前端两个页面传的参数名不一样（consultation.vue 用 pageNum/pageSize，
     * consultations.vue 用 currentPage/size），所以两种名字都收。
     */
    @GetMapping("/sessions")
    public Result<IPage<ConsultationSessionResponseDTO>> sessions(
            @RequestParam(required = false) Long pageNum,
            @RequestParam(required = false) Long pageSize,
            @RequestParam(required = false) Long currentPage,
            @RequestParam(required = false) Long size) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        boolean admin = JwtTokenUtil.isCurrentUserAdmin();

        long num = pageNum != null ? pageNum : (currentPage != null ? currentPage : 1L);
        long sz = pageSize != null ? pageSize : (size != null ? size : 10L);
        return Result.ok(consultationRecordService.page(num, sz, admin ? null : userId));
    }

    /**
     * 删除会话（消息由数据库外键级联删除）。
     */
    @DeleteMapping("/sessions/{id}")
    public Result<Void> deleteSession(@PathVariable Long id) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        consultationRecordService.delete(id, userId, JwtTokenUtil.isCurrentUserAdmin());
        return Result.ok();
    }

    /**
     * 会话消息列表。
     */
    @GetMapping("/sessions/{id}/messages")
    public Result<List<ConsultationMessageResponseDTO>> messages(@PathVariable Long id) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        boolean admin = JwtTokenUtil.isCurrentUserAdmin();
        consultationRecordService.checkAccess(id, userId, admin);
        return Result.ok(consultationRecordService.messages(id));
    }

    /**
     * 会话的情绪花园数据。
     * 路径里的 id 可能是 "session_17" 这种带前缀的格式，服务层会处理。
     */
    @GetMapping("/session/{id}/emotion")
    public Result<Object> sessionEmotion(@PathVariable String id) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        boolean admin = JwtTokenUtil.isCurrentUserAdmin();
        Long sessionId = ConsultationRecordService.parseSessionId(id);
        consultationRecordService.checkAccess(sessionId, userId, admin);
        return Result.ok(consultationRecordService.emotion(id));
    }
}
