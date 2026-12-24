"""周报工作流的节点：分析趋势 -> 检索知识 -> 生成报告 -> 风险复核。"""

from __future__ import annotations

import json
import logging
import re
from collections import Counter

from ..config import get_settings
from ..emotion.analyzer import assess
from ..rag.retriever import retrieve as retrieve_refs
from ..runtime import get_runtime
from .state import WeeklyState

logger = logging.getLogger(__name__)

CRISIS_LINE = (
    "如果最近出现伤害自己的念头，请立即联系学校心理咨询中心，"
    "或拨打全国心理援助热线 12356，让身边的人陪着你。"
)


def _average(values: list[float]) -> float:
    return round(sum(values) / len(values), 1) if values else 0.0


def analyze_node(state: WeeklyState) -> dict:
    diaries = state.get("diaries") or []
    moods = [d["moodScore"] for d in diaries if d.get("moodScore") is not None]
    sleeps = [d["sleepQuality"] for d in diaries if d.get("sleepQuality") is not None]
    stresses = [d["stressLevel"] for d in diaries if d.get("stressLevel") is not None]
    emotions = [d.get("dominantEmotion") for d in diaries if d.get("dominantEmotion")]
    top_emotion = Counter(emotions).most_common(1)[0][0] if emotions else "未标注"

    risk_level = 0
    risk_keywords: list[str] = []
    for diary in diaries:
        text = f"{diary.get('content') or ''} {diary.get('triggers') or ''}"
        level, keywords, _ = assess(text)
        if level > risk_level:
            risk_level = level
            risk_keywords = keywords

    triggers = " ".join(
        str(d.get("triggers") or "") for d in diaries[:10]
    ).strip()
    query = " ".join(filter(None, [top_emotion if top_emotion != "未标注" else "", triggers[:60]])) or "情绪调节 压力"

    stats = {
        "count": len(diaries),
        "averageMood": _average(moods),
        "dominantEmotion": top_emotion,
        "averageSleep": _average(sleeps),
        "averageStress": _average(stresses),
        "riskKeywords": risk_keywords,
    }
    return {"stats": stats, "risk_level": risk_level, "query": query}


def retrieve_node(state: WeeklyState) -> dict:
    settings = get_settings()
    runtime = get_runtime()
    references, _ = retrieve_refs(
        query=state.get("query") or "情绪调节",
        store=runtime.store,
        embedder=runtime.embedder,
        settings=settings,
        top_k=3,
    )
    return {
        "references": [
            {
                "articleId": ref.article_id,
                "title": ref.title,
                "categoryName": ref.category_name,
                "score": ref.score,
                "snippet": ref.snippet,
            }
            for ref in references
        ]
    }


def _template_report(state: WeeklyState) -> dict:
    stats = state.get("stats") or {}
    risk_level = int(state.get("risk_level") or 0)
    references = state.get("references") or []
    count = stats.get("count", 0)
    dominant = stats.get("dominantEmotion", "未标注")

    if count == 0:
        summary = "这段时间还没有情绪日记记录。先从每天一条开始，哪怕只写一句话，也更容易看出情绪的变化。"
        highlights = ["暂无记录"]
        suggestions = ["每天记录一次情绪", "优先保证睡眠", "有需要时和信任的人聊聊"]
    else:
        summary = (
            f"最近 {state.get('days', 0)} 天你记录了 {count} 条情绪日记，"
            f"平均情绪分 {stats.get('averageMood', 0)}，出现最多的情绪是「{dominant}」。"
            f"睡眠均值 {stats.get('averageSleep', 0)}/5，压力均值 {stats.get('averageStress', 0)}/5。"
        )
        highlights = [
            f"记录最多的情绪：{dominant}",
            f"平均睡眠质量：{stats.get('averageSleep', 0)}/5",
            f"平均压力水平：{stats.get('averageStress', 0)}/5",
        ]
        suggestions = ["保持规律作息，固定上床时间", "把担心的事写下来，再挑一件今天能完成的小事"]
        if references:
            suggestions.append(f"可以看看《{references[0]['title']}》，里面有针对性的方法")

    if risk_level >= 2:
        summary += " 这段时间出现了需要重点关注的表达，建议尽快预约学校心理咨询。"
        suggestions.insert(0, "尽快预约学校心理咨询")
    if risk_level >= 3:
        suggestions.insert(0, CRISIS_LINE)

    return {
        "summary": summary,
        "highlights": highlights,
        "suggestions": suggestions,
        "riskLevel": risk_level,
        "needsHumanReview": risk_level >= 2,
        "generatedBy": "template",
        "references": references,
        "stats": stats,
        "days": state.get("days", 0),
    }


def _llm_report(state: WeeklyState) -> dict | None:
    settings = get_settings()
    key = settings.resolved_llm_key
    if not key:
        return None
    from openai import OpenAI

    stats = state.get("stats") or {}
    diaries = (state.get("diaries") or [])[:10]
    references = state.get("references") or []
    prompt = f"""你是心理健康助手的周报模块。根据下面的数据生成一份温和、具体、不诊断的周报。
只输出 JSON，字段：summary（120 字以内）、highlights（3 条）、suggestions（3 条）。
如果数据里出现自杀、自残等表达，summary 里要表达关心并建议联系学校心理咨询中心或拨打 12356。
不要做医学诊断，不要给药物建议。

统计：{json.dumps(stats, ensure_ascii=False)}
最近日记：{json.dumps(diaries, ensure_ascii=False)}
知识库资料：{json.dumps(references, ensure_ascii=False)}
"""
    client = OpenAI(base_url=settings.llm_base_url, api_key=key, timeout=settings.llm_timeout_seconds)
    response = client.chat.completions.create(
        model=settings.llm_model,
        messages=[
            {"role": "system", "content": "你是严谨、温和的心理健康周报助手。"},
            {"role": "user", "content": prompt},
        ],
        temperature=0.3,
        response_format={"type": "json_object"},
    )
    content = response.choices[0].message.content or ""
    content = re.sub(r"^```(?:json)?", "", content.strip()).strip()
    content = re.sub(r"```$", "", content).strip()
    payload = json.loads(content)
    return {
        "summary": str(payload.get("summary") or ""),
        "highlights": [str(item) for item in (payload.get("highlights") or [])][:5],
        "suggestions": [str(item) for item in (payload.get("suggestions") or [])][:5],
        "riskLevel": int(state.get("risk_level") or 0),
        "needsHumanReview": int(state.get("risk_level") or 0) >= 2,
        "generatedBy": "llm",
        "references": state.get("references") or [],
        "stats": state.get("stats") or {},
        "days": state.get("days", 0),
    }


def generate_node(state: WeeklyState) -> dict:
    try:
        report = _llm_report(state)
        if report and report["summary"]:
            return {"report": report, "generated_by": "llm"}
    except Exception as exc:
        logger.warning("LLM 周报生成失败，退回模板：%s", exc)
    report = _template_report(state)
    return {"report": report, "generated_by": "template"}


def risk_gate_node(state: WeeklyState) -> dict:
    risk_level = int(state.get("risk_level") or 0)
    report = dict(state.get("report") or {})
    report["riskLevel"] = risk_level
    report["needsHumanReview"] = risk_level >= 2
    return {"report": report, "needs_human_review": risk_level >= 2}


def crisis_node(state: WeeklyState) -> dict:
    """风险 3 级时的兜底节点：固定话术，不依赖模型。"""
    report = dict(state.get("report") or {})
    suggestions = list(report.get("suggestions") or [])
    if CRISIS_LINE not in suggestions:
        suggestions.insert(0, CRISIS_LINE)
    report["suggestions"] = suggestions
    report["needsHumanReview"] = True
    report["summary"] = (report.get("summary") or "") + " " + CRISIS_LINE
    return {"report": report, "needs_human_review": True}


def route_after_risk(state: WeeklyState) -> str:
    return "crisis" if int(state.get("risk_level") or 0) >= 3 else "done"
