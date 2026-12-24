package com.example.aispringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.common.PageUtil;
import com.example.aispringboot.dto.command.EmotionDiaryCreateDTO;
import com.example.aispringboot.dto.response.EmotionDiaryResponseDTO;
import com.example.aispringboot.entity.EmotionDiary;
import com.example.aispringboot.entity.User;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.EmotionDiaryMapper;
import com.example.aispringboot.mapper.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 情绪日记业务逻辑。
 */
@Service
public class EmotionDiaryService {

    @Resource
    private EmotionDiaryMapper emotionDiaryMapper;

    @Resource
    private UserMapper userMapper;

    /**
     * 保存当天情绪日记。
     * 表上有 (user_id, diary_date) 唯一索引，所以同一天重复提交要改成更新，否则会报唯一键冲突。
     */
    @Transactional(rollbackFor = Exception.class)
    public EmotionDiaryResponseDTO saveOrUpdate(Long userId, EmotionDiaryCreateDTO dto) {
        if (userId == null) {
            throw new BusinessException("未登录，无法记录情绪日记");
        }
        LocalDate diaryDate = dto.getDiaryDate() == null ? LocalDate.now() : dto.getDiaryDate();
        LocalDateTime now = LocalDateTime.now();

        EmotionDiary existing = emotionDiaryMapper.selectOne(new LambdaQueryWrapper<EmotionDiary>()
                .eq(EmotionDiary::getUserId, userId)
                .eq(EmotionDiary::getDiaryDate, diaryDate));

        if (existing != null) {
            existing.setMoodScore(dto.getMoodScore());
            existing.setDominantEmotion(dto.getDominantEmotion());
            existing.setEmotionTriggers(dto.getEmotionTriggers());
            existing.setDiaryContent(dto.getDiaryContent());
            existing.setSleepQuality(dto.getSleepQuality());
            existing.setStressLevel(dto.getStressLevel());
            existing.setUpdatedAt(now);
            emotionDiaryMapper.updateById(existing);
            return EmotionDiaryResponseDTO.from(existing);
        }

        EmotionDiary diary = EmotionDiary.builder()
                .userId(userId)
                .diaryDate(diaryDate)
                .moodScore(dto.getMoodScore())
                .dominantEmotion(dto.getDominantEmotion())
                .emotionTriggers(dto.getEmotionTriggers())
                .diaryContent(dto.getDiaryContent())
                .sleepQuality(dto.getSleepQuality())
                .stressLevel(dto.getStressLevel())
                .createdAt(now)
                .updatedAt(now)
                .build();
        emotionDiaryMapper.insert(diary);
        return EmotionDiaryResponseDTO.from(diary);
    }

    /**
     * 后台分页查询。
     *
     * @param current      页码
     * @param size         每页条数
     * @param userId       按用户过滤，可空
     * @param moodScoreRange 情绪评分区间，形如 "1-3"、"4-6"、"7-10"，可空
     */
    public IPage<EmotionDiaryResponseDTO> page(long current, long size, Long userId, String moodScoreRange) {
        LambdaQueryWrapper<EmotionDiary> wrapper = new LambdaQueryWrapper<>();
        if (userId != null) {
            wrapper.eq(EmotionDiary::getUserId, userId);
        }
        applyMoodScoreRange(wrapper, moodScoreRange);
        wrapper.orderByDesc(EmotionDiary::getDiaryDate).orderByDesc(EmotionDiary::getId);

        List<EmotionDiary> records = emotionDiaryMapper.selectList(wrapper);
        Map<Long, User> userMap = loadUsers(records);

        List<EmotionDiaryResponseDTO> dtos = records.stream().map(diary -> {
            EmotionDiaryResponseDTO dto = EmotionDiaryResponseDTO.from(diary);
            User user = userMap.get(diary.getUserId());
            if (user != null) {
                dto.setUsername(user.getUsername());
                dto.setNickname(user.getDisplayName());
            }
            return dto;
        }).toList();

        return PageUtil.slice(dtos, current, size);
    }

    /**
     * 删除日记（后台）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteById(Long id) {
        EmotionDiary diary = emotionDiaryMapper.selectById(id);
        if (diary == null) {
            throw new BusinessException("情绪日志不存在");
        }
        emotionDiaryMapper.deleteById(id);
    }

    private void applyMoodScoreRange(LambdaQueryWrapper<EmotionDiary> wrapper, String range) {
        if (range == null || range.isBlank()) {
            return;
        }
        String[] parts = range.split("-");
        if (parts.length != 2) {
            return;
        }
        try {
            int min = Integer.parseInt(parts[0].trim());
            int max = Integer.parseInt(parts[1].trim());
            wrapper.between(EmotionDiary::getMoodScore, min, max);
        } catch (NumberFormatException ignored) {
            // 参数格式不对就不做过滤，避免整个查询报错
        }
    }

    private Map<Long, User> loadUsers(List<EmotionDiary> diaries) {
        if (diaries == null || diaries.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> ids = diaries.stream().map(EmotionDiary::getUserId).collect(Collectors.toSet());
        List<User> users = userMapper.selectBatchIds(ids);
        return users.stream().collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));
    }
}
