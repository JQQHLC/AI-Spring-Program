"""周报工作流的状态定义。"""

from __future__ import annotations

from typing import Any, TypedDict


class WeeklyState(TypedDict, total=False):
    user_id: int
    days: int
    diaries: list[dict[str, Any]]

    stats: dict[str, Any]
    risk_level: int
    query: str
    references: list[dict[str, Any]]

    report: dict[str, Any]
    generated_by: str
    needs_human_review: bool
