package com.example.aispringboot.dto.response;

import com.example.aispringboot.common.TimeFormatter;
import com.example.aispringboot.entity.ConsultationMessage;
import lombok.Data;

/**
 * 咨询消息返回结构。
 */
@Data
public class ConsultationMessageResponseDTO {

    // 消息ID
    private Long id;

    // 会话ID
    private Long sessionId;

    // 发送者类型 1:用户 2:AI助手
    private Integer senderType;

    // 发送者类型描述
    private String senderTypeDesc;

    // 消息类型 1:文本
    private Integer messageType;

    // 消息类型描述
    private String messageTypeDesc;

    // 消息内容
    private String content;

    // 情绪标签
    private String emotionTag;

    // 使用的AI模型
    private String aiModel;

    // 创建时间
    private String createdAt;

    // 消息长度
    private Integer contentLength;

    /**
     * 计算消息长度
     */
    public void calculateContentLength() {
        this.contentLength = content != null ? content.length() : 0;
    }

    /**
     * 实体转 DTO，避免各处重复赋值。
     */
    public static ConsultationMessageResponseDTO from(ConsultationMessage message) {
        if (message == null) {
            return null;
        }
        ConsultationMessageResponseDTO dto = new ConsultationMessageResponseDTO();
        dto.setId(message.getId());
        dto.setSessionId(message.getSessionId());
        dto.setSenderType(message.getSenderType());
        dto.setSenderTypeDesc(message.getSenderTypeDesc());
        dto.setMessageType(message.getMessageType());
        dto.setMessageTypeDesc(message.getMessageTypeDesc());
        dto.setContent(message.getContent());
        dto.setEmotionTag(message.getEmotionTag());
        dto.setAiModel(message.getAiModel());
        dto.setCreatedAt(TimeFormatter.format(message.getCreatedAt()));
        dto.calculateContentLength();
        return dto;
    }
}
