package com.example.aispringboot.dto.response;

import lombok.Data;

/**
 * 咨询会话列表/详情返回结构，对应前端 consultations.vue 与 consultation.vue。
 */
@Data
public class ConsultationSessionResponseDTO {

    private Long id;

    private Long userId;

    /** 用户昵称，后台列表头像里显示 */
    private String userNickname;

    private String sessionTitle;

    private String startedAt;

    /** 消息条数 */
    private Integer messageCount;

    /** 最后一条消息内容，列表里做预览 */
    private String lastMessageContent;

    /** 最后一条消息时间 */
    private String lastMessageTime;

    /** 会话时长(分钟)，按首尾消息时间估算 */
    private Long durationMinutes;
}
