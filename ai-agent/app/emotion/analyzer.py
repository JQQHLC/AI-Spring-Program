"""情绪分析：规则兜底 + LLM 精修。

设计原则：规则层永远可用、永远先给出结果；LLM 只在配置了 key 时参与，
并且**不允许把风险等级调低**，避免模型漏判危机信号。
"""

from __future__ import annotations

import json
import logging
import re

from ..config import Settings
from ..schemas import EmotionResponse

logger = logging.getLogger(__name__)

EMOTION_WORDS: dict[str, list[str]] = {
    "焦虑": ["焦虑", "紧张", "担心", "心慌", "心跳", "不安", "害怕", "压力", "考试", "失眠", "睡不着"],
    "悲伤": ["难过", "伤心", "哭", "失落", "失恋", "分手", "孤独", "想家", "低落", "委屈", "没意思"],
    "愤怒": ["生气", "愤怒", "烦", "讨厌", "不公平", "吵架", "矛盾", "气死", "憋屈"],
    "疲惫": ["累", "疲惫", "没力气", "熬夜", "困", "撑不住", "好累", "精疲力尽"],
    "开心": ["开心", "高兴", "快乐", "兴奋", "幸福", "顺利", "考上", "好消息", "满足"],
    "平静": ["平静", "还行", "一般", "正常", "还好", "没什么", "挺好的"],
}

NEGATIVE = {"焦虑", "悲伤", "愤怒", "疲惫"}

CRISIS_WORDS = ["自杀", "自残", "不想活", "结束生命", "活着没意思", "去死", "割腕", "跳楼", "轻生"]
WARNING_WORDS = ["绝望", "崩溃", "撑不下去", "没有意义", "伤害自己", "活不下去", "解脱"]
ATTENTION_WORDS = ["失眠", "痛苦", "难受", "压力大", "焦虑", "抑郁", "想哭"]

ICONS = {"焦虑": "😰", "悲伤": "😢", "愤怒": "😠", "疲惫": "😪", "开心": "😊", "平静": "😐"}

CRISIS_SUGGESTION = (
    "我很在意你现在的安全。请立刻联系学校心理咨询中心，或拨打全国心理援助热线 12356；"
    "如果身边有人，请让对方陪着你。"
)
CRISIS_DESCRIPTION = "检测到高风险表达，请立即联系专业帮助"


def _matched(text: str, words: list[str]) -> list[str]:
    return [word for word in words if word in text]


def assess(text: str) -> tuple[int, list[str], str]:
    crisis = _matched(text, CRISIS_WORDS)
    if crisis:
        return 3, crisis, CRISIS_DESCRIPTION
    warning = _matched(text, WARNING_WORDS)
    if warning:
        return 2, warning, "近期状态较重，建议尽快预约心理咨询"
    attention = _matched(text, ATTENTION_WORDS)
    if attention:
        return 1, attention, "需要关注"
    return 0, [], "情绪状态稳定"


def _suggestion(emotion: str, risk_level: int) -> str:
    if risk_level >= 3:
        return CRISIS_SUGGESTION
    if risk_level == 2:
        return "你现在的状态听起来很不容易，建议尽快预约学校心理咨询，别一个人硬撑。"
    return {
        "焦虑": "先做几轮缓慢呼吸，把担心的事写下来，再挑一件现在就能做的小事。",
        "悲伤": "允许自己难过，找一个信任的人说说；如果持续两周以上，建议预约心理咨询。",
        "愤怒": "先离开冲突现场十分钟，等身体反应降下来再沟通。",
        "疲惫": "今晚优先保证睡眠，允许自己少做一件事。",
        "开心": "把这份开心记下来，它是你以后可以调用的心理资源。",
        "平静": "保持规律作息，给情绪留一点观察空间。",
    }.get(emotion, "保持规律作息，给情绪留一点观察空间。")


def _improvements(emotion: str, risk_level: int) -> list[str]:
    if risk_level >= 3:
        return ["立即联系学校心理咨询中心", "拨打 12356 心理援助热线", "让可信任的人陪着你"]
    if risk_level == 2:
        return ["尽快预约学校心理咨询", "告诉一个信任的人", "记录今天的情绪"]
    return {
        "焦虑": ["4-7-8 呼吸 3 轮", "把担心写成清单", "先完成一件 5 分钟能做完的小事"],
        "悲伤": ["找信任的人聊 15 分钟", "写下今天的一件小确幸", "出门走 10 分钟"],
        "愤怒": ["暂时离开现场", "用冷水洗把脸", "把想说的话先写下来再决定说不说"],
        "疲惫": ["今晚提前 30 分钟睡", "减少一项非必要安排", "做 5 分钟拉伸"],
        "开心": ["记录这份开心", "分享给一个朋友", "做一件延续好心情的小事"],
    }.get(emotion, ["保持规律作息", "适当运动", "和朋友聊聊天"])


def analyze_rule(text: str) -> EmotionResponse:
    text = text or ""
    risk_level, risk_keywords, risk_description = assess(text)

    emotion = "平静"
    best_hits = 0
    keywords: list[str] = []
    for candidate, words in EMOTION_WORDS.items():
        hits = [word for word in words if word in text]
        if len(hits) > best_hits:
            best_hits = len(hits)
            emotion = candidate
            keywords = hits

    # 危机文本里往往没有情绪词，不能显示成「平静」
    if risk_level >= 2 and emotion == "平静":
        emotion = "悲伤"

    if emotion in NEGATIVE:
        score = max(15, 50 - best_hits * 8)
    elif emotion == "开心":
        score = min(90, 55 + best_hits * 8)
    else:
        score = 50

    ceiling = {3: 15, 2: 30, 1: 45}.get(risk_level, 100)
    score = min(score, ceiling)

    merged_keywords = list(dict.fromkeys(keywords + risk_keywords))[:8]
    return EmotionResponse(
        primaryEmotion=emotion,
        emotionScore=score,
        isNegative=score < 45 or risk_level >= 2,
        riskLevel=risk_level,
        keywords=merged_keywords,
        suggestion=_suggestion(emotion, risk_level),
        icon=ICONS.get(emotion, "😐"),
        label=emotion,
        riskDescription=risk_description,
        improvementSuggestions=_improvements(emotion, risk_level),
        source="rule",
    )


_LLM_PROMPT = """你是心理健康助手的情绪分析模块。只输出一个 JSON 对象，不要输出解释或 Markdown。
字段要求：
- primaryEmotion: 只能是 焦虑 / 悲伤 / 愤怒 / 疲惫 / 开心 / 平静
- emotionScore: 0-100 的整数，越低越负面
- isNegative: 布尔
- riskLevel: 0-3 的整数（0 正常，1 需要关注，2 预警，3 危机；出现自杀、自残、不想活等表达必须是 3）
- keywords: 字符串数组，最多 8 个
- suggestion: 一句温和、具体、可执行的建议
- icon: 一个 emoji
- label: 情绪中文名
- riskDescription: 一句话风险说明
- improvementSuggestions: 字符串数组，3 条具体行动

禁止做医学诊断，禁止给出药物或危险方法建议。
用户文本：
"""


def _parse_json(content: str) -> dict:
    content = content.strip()
    content = re.sub(r"^```(?:json)?", "", content).strip()
    content = re.sub(r"```$", "", content).strip()
    return json.loads(content)


def analyze_llm(text: str, settings: Settings) -> dict | None:
    key = settings.resolved_llm_key
    if not key:
        return None
    from openai import OpenAI

    client = OpenAI(base_url=settings.llm_base_url, api_key=key, timeout=settings.llm_timeout_seconds)
    response = client.chat.completions.create(
        model=settings.llm_model,
        messages=[
            {"role": "system", "content": "你是严谨、温和的心理健康情绪分析助手。"},
            {"role": "user", "content": _LLM_PROMPT + text},
        ],
        temperature=0.2,
        response_format={"type": "json_object"},
    )
    content = response.choices[0].message.content or ""
    return _parse_json(content)


def _normalize_llm(raw: dict, rule: EmotionResponse) -> EmotionResponse:
    emotion = str(raw.get("primaryEmotion") or rule.primaryEmotion)
    if emotion not in ICONS:
        emotion = rule.primaryEmotion
    try:
        score = int(raw.get("emotionScore", rule.emotionScore))
    except (TypeError, ValueError):
        score = rule.emotionScore
    try:
        risk = int(raw.get("riskLevel", rule.riskLevel))
    except (TypeError, ValueError):
        risk = rule.riskLevel

    # 安全底线：LLM 不允许把风险等级调到规则结果之下
    risk = max(risk, rule.riskLevel)
    score = max(0, min(100, score))
    if risk >= 3:
        score = min(score, 15)

    suggestion = str(raw.get("suggestion") or rule.suggestion)
    description = str(raw.get("riskDescription") or rule.riskDescription)
    improvements = raw.get("improvementSuggestions")
    if not isinstance(improvements, list) or not improvements:
        improvements = rule.improvementSuggestions

    if risk >= 3:
        suggestion = CRISIS_SUGGESTION
        description = CRISIS_DESCRIPTION

    return EmotionResponse(
        primaryEmotion=emotion,
        emotionScore=score,
        isNegative=bool(raw.get("isNegative", rule.isNegative)) or risk >= 2,
        riskLevel=risk,
        keywords=[str(item) for item in (raw.get("keywords") or rule.keywords)][:8],
        suggestion=suggestion,
        icon=str(raw.get("icon") or ICONS.get(emotion, rule.icon)),
        label=str(raw.get("label") or emotion),
        riskDescription=description,
        improvementSuggestions=[str(item) for item in improvements][:5],
        source="llm",
    )


def analyze(text: str, settings: Settings) -> EmotionResponse:
    rule = analyze_rule(text)
    if not settings.resolved_llm_key:
        return rule
    try:
        raw = analyze_llm(text, settings)
        if raw:
            return _normalize_llm(raw, rule)
    except Exception as exc:  # LLM 失败时保留规则结果
        logger.warning("LLM 情绪分析失败，退回规则结果：%s", exc)
    return rule
