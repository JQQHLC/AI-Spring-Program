package com.example.aispringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.aispringboot.entity.EmotionDiary;
import org.apache.ibatis.annotations.Mapper;

/**
 * 情绪日记 Mapper。
 */
@Mapper
public interface EmotionDiaryMapper extends BaseMapper<EmotionDiary> {
}
