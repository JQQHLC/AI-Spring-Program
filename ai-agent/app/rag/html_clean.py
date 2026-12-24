"""把知识文章的富文本转成适合切片的纯文本。"""

import html
import re

_BLOCK_TAG = re.compile(r"</(?:p|div|section|article|h[1-6]|li|tr|blockquote)>", re.I)
_BR_TAG = re.compile(r"<br\s*/?>", re.I)
_SCRIPT = re.compile(r"<(script|style)[^>]*>.*?</\1>", re.I | re.S)
_ANY_TAG = re.compile(r"<[^>]+>")


def clean_html(raw: str | None) -> str:
    """去标签、反转义、压缩空白，保留段落换行。"""
    if not raw:
        return ""

    text = _SCRIPT.sub(" ", raw)
    text = _BR_TAG.sub("\n", text)
    text = _BLOCK_TAG.sub("\n", text)
    text = _ANY_TAG.sub(" ", text)
    text = html.unescape(text)
    text = text.replace("\u00a0", " ").replace("\u3000", " ")

    # 行内空白压缩，但保留段落分隔
    lines = [re.sub(r"[ \t]+", " ", line).strip() for line in text.split("\n")]
    text = "\n".join(line for line in lines if line)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def truncate(text: str, limit: int) -> str:
    text = text.strip()
    if len(text) <= limit:
        return text
    return text[:limit].rstrip() + "…"
