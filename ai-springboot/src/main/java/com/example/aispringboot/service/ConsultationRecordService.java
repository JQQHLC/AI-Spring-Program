package com.example.aispringboot.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.common.PageUtil;
import com.example.aispringboot.common.TimeFormatter;
import com.example.aispringboot.dto.response.ConsultationMessageResponseDTO;
import com.example.aispringboot.dto.response.ConsultationSessionResponseDTO;
import com.example.aispringboot.entity.ConsultationMessage;
import com.example.aispringboot.entity.ConsultationSession;
import com.example.aispringboot.entity.User;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.ConsultationMessageMapper;
import com.example.aispringboot.mapper.ConsultationSessionMapper;
import com.example.aispringboot.mapper.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 咨询记录相关业务：会话列表、会话消息、情绪花园、删除会话。
 */
@Service
public class ConsultationRecordService {

    @Resource
    private ConsultationSessionMapper consultationSessionMapper;

    @Resource
    private ConsultationMessageMapper consultationMessageMapper;

    @Resource
    private UserMapper userMapper;

    /**
     * 分页查询会话。
     *
     * @param userId 非空时只看该用户的会话（普通用户），管理员看全部
     */
    public IPage<ConsultationSessionResponseDTO> page(long pageNum, long pageSize, Long userId) {
        LambdaQueryWrapper<ConsultationSession> wrapper = new LambdaQueryWrapper<>();
        if (userId != null) {
            wrapper.eq(ConsultationSession::getUserId, userId);
        }
        wrapper.orderByDesc(ConsultationSession::getStartedAt).orderByDesc(ConsultationSession::getId);

        List<ConsultationSession> records = consultationSessionMapper.selectList(wrapper);
        List<ConsultationSessionResponseDTO> dtos = records.stream().map(this::toSessionDto).toList();
        return PageUtil.slice(dtos, pageNum, pageSize);
    }

    /**
     * 会话消息列表，按时间正序。
     */
    public List<ConsultationMessageResponseDTO> messages(Long sessionId) {
        ConsultationSession session = consultationSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException("会话不存在");
        }
        List<ConsultationMessage> messages = consultationMessageMapper.selectList(
                new LambdaQueryWrapper<ConsultationMessage>()
                        .eq(ConsultationMessage::getSessionId, sessionId)
                        .orderByAsc(ConsultationMessage::getCreatedAt)
                        .orderByAsc(ConsultationMessage::getId));

        return messages.stream().map(this::toMessageDto).toList();
    }

    /**
     * 会话的情绪花园数据。
     * 前端传过来的可能是 "session_17" 这种带前缀的ID，这里统一去掉前缀再查。
     */
    public Object emotion(String rawSessionId) {
        Long sessionId = parseSessionId(rawSessionId);
        ConsultationSession session = consultationSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException("会话不存在");
        }
        String json = session.getLastEmotionAnalysis();
        if (StrUtil.isBlank(json)) {
            return defaultEmotion();
        }
        try {
            JSONObject parsed = JSONUtil.parseObj(json);
            // 补齐前端会用到的字段，避免某次分析结果缺字段导致页面渲染异常
            if (!parsed.containsKey("improvementSuggestions")) {
                parsed.set("improvementSuggestions", new ArrayList<>());
            }
            if (!parsed.containsKey("riskLevel")) {
                parsed.set("riskLevel", 0);
            }
            return parsed;
        } catch (Exception e) {
            return defaultEmotion();
        }
    }

    /**
     * 删除会话，会话下的消息由数据库外键级联删除。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long sessionId, Long currentUserId, boolean isAdmin) {
        ConsultationSession session = consultationSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException("会话不存在");
        }
        if (!isAdmin && currentUserId != null && !currentUserId.equals(session.getUserId())) {
            throw new BusinessException("不能删除别人的会话");
        }
        consultationSessionMapper.deleteById(sessionId);
    }

    /**
     * 校验当前用户是否有权访问该会话：管理员随便看，普通用户只能看自己的。
     */
    public void checkAccess(Long sessionId, Long currentUserId, boolean isAdmin) {
        ConsultationSession session = consultationSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException("会话不存在");
        }
        if (!isAdmin && currentUserId != null && !currentUserId.equals(session.getUserId())) {
            throw new BusinessException("无权访问该会话");
        }
    }

    /**
     * 把 "session_17" / "17" 统一解析成 17。
     */
    public static Long parseSessionId(String raw) {
        if (StrUtil.isBlank(raw)) {
            throw new BusinessException("会话ID不能为空");
        }
        String numeric = raw.trim();
        if (numeric.startsWith("session_")) {
            numeric = numeric.substring("session_".length());
        }
        try {
            return Long.parseLong(numeric);
        } catch (NumberFormatException e) {
            throw new BusinessException("会话ID格式不正确：" + raw);
        }
    }

    private ConsultationSessionResponseDTO toSessionDto(ConsultationSession session) {
        ConsultationSessionResponseDTO dto = new ConsultationSessionResponseDTO();
        dto.setId(session.getId());
        dto.setUserId(session.getUserId());
        dto.setSessionTitle(session.getSessionTitle());
        dto.setStartedAt(TimeFormatter.format(session.getStartedAt()));

        User user = session.getUserId() == null ? null : userMapper.selectById(session.getUserId());
        if (user != null) {
            dto.setUserNickname(user.getDisplayName());
        }

        List<ConsultationMessage> messages = consultationMessageMapper.selectList(
                new LambdaQueryWrapper<ConsultationMessage>()
                        .eq(ConsultationMessage::getSessionId, session.getId())
                        .orderByDesc(ConsultationMessage::getCreatedAt)
                        .orderByDesc(ConsultationMessage::getId));

        dto.setMessageCount(messages.size());
        if (!messages.isEmpty()) {
            dto.setLastMessageContent(messages.get(0).getContent());
            dto.setLastMessageTime(TimeFormatter.format(messages.get(0).getCreatedAt()));
            // 会话时长 = 首条消息到末条消息的分钟数
            ConsultationMessage first = messages.get(messages.size() - 1);
            if (first.getCreatedAt() != null && messages.get(0).getCreatedAt() != null) {
                dto.setDurationMinutes(Duration.between(first.getCreatedAt(), messages.get(0).getCreatedAt()).toMinutes());
            }
        } else {
            dto.setDurationMinutes(0L);
        }
        return dto;
    }

    private ConsultationMessageResponseDTO toMessageDto(ConsultationMessage message) {
        return ConsultationMessageResponseDTO.from(message);
    }

    private Map<String, Object> defaultEmotion() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("primaryEmotion", "中性");
        map.put("emotionScore", 50);
        map.put("isNegative", false);
        map.put("riskLevel", 0);
        map.put("suggestion", "情绪状态平稳，慢慢来就好");
        map.put("riskDescription", "当前情绪状态稳定");
        map.put("icon", "😐");
        map.put("label", "平静");
        map.put("keywords", Collections.emptyList());
        map.put("improvementSuggestions", Collections.emptyList());
        return map;
    }
}
