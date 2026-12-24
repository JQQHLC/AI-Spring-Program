"""编译并运行周报状态图。"""

from __future__ import annotations

from uuid import uuid4

from langgraph.checkpoint.memory import MemorySaver
from langgraph.graph import END, START, StateGraph

from .nodes import (
    analyze_node,
    crisis_node,
    generate_node,
    retrieve_node,
    risk_gate_node,
    route_after_risk,
)
from .state import WeeklyState


def build_graph():
    builder = StateGraph(WeeklyState)
    builder.add_node("analyze", analyze_node)
    builder.add_node("retrieve", retrieve_node)
    builder.add_node("generate", generate_node)
    builder.add_node("risk_gate", risk_gate_node)
    builder.add_node("crisis", crisis_node)

    builder.add_edge(START, "analyze")
    builder.add_edge("analyze", "retrieve")
    builder.add_edge("retrieve", "generate")
    builder.add_edge("generate", "risk_gate")
    builder.add_conditional_edges(
        "risk_gate",
        route_after_risk,
        {"crisis": "crisis", "done": END},
    )
    builder.add_edge("crisis", END)
    return builder.compile(checkpointer=MemorySaver())


weekly_graph = build_graph()


def run_weekly(user_id: int, days: int, diaries: list[dict]) -> dict:
    """每次请求用独立 thread_id，避免不同周的数据在 checkpoint 里串起来。"""
    thread_id = f"weekly-{user_id}-{uuid4().hex[:8]}"
    state: WeeklyState = {
        "user_id": user_id,
        "days": days,
        "diaries": diaries,
    }
    result = weekly_graph.invoke(state, {"configurable": {"thread_id": thread_id}})
    result["thread_id"] = thread_id
    return result
