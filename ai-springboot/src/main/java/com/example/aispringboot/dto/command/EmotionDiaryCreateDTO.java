package com.example.aispringboot.dto.command;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/**
 * 新增/修改情绪日记的请求参数。
 * 用户ID不从这里传，统一从登录 token 里解析，避免前端伪造别人的日记。
 */
@Data
public class EmotionDiaryCreateDTO {

    /** 日记日期，不传默认今天 */
    private LocalDate diaryDate;

    /** 情绪评分 1-10 */
    @NotNull(message = "请选择情绪评分")
    @Min(value = 1, message = "情绪评分最小为1")
    @Max(value = 10, message = "情绪评分最大为10")
    private Integer moodScore;

    /** 主要情绪 */
    @Size(max = 50, message = "主要情绪长度不能超过50个字符")
    private String dominantEmotion;

    /** 情绪触发因素 */
    @Size(max = 1000, message = "情绪触发因素长度不能超过1000个字符")
    private String emotionTriggers;

    /** 日记内容 */
    @Size(max = 2000, message = "日记内容长度不能超过2000个字符")
    private String diaryContent;

    /** 睡眠质量 1-5 */
    @Min(value = 1, message = "睡眠质量最小为1")
    @Max(value = 5, message = "睡眠质量最大为5")
    private Integer sleepQuality;

    /** 压力水平 1-5 */
    @Min(value = 1, message = "压力水平最小为1")
    @Max(value = 5, message = "压力水平最大为5")
    private Integer stressLevel;
}
