"""中文友好的字符级切片：先按段落合并，超长段落再按固定窗口切开。"""

import re


def _normalize(text: str) -> str:
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    text = re.sub(r"[ \t]+", " ", text)
    return text.strip()


def split_text(text: str, chunk_size: int = 400, overlap: int = 80) -> list[str]:
    """按 300-500 字的粒度切片，块间保留少量重叠，避免答案被切断。"""
    if not text:
        return []

    if chunk_size <= 0:
        raise ValueError("chunk_size must be positive")
    overlap = max(0, min(overlap, chunk_size // 2))

    paragraphs = [p.strip() for p in re.split(r"\n\s*\n", _normalize(text)) if p.strip()]
    chunks: list[str] = []
    current = ""

    def flush() -> None:
        nonlocal current
        if current.strip():
            chunks.append(current.strip())
        current = ""

    for paragraph in paragraphs:
        if len(paragraph) <= chunk_size:
            if not current:
                current = paragraph
            elif len(current) + 1 + len(paragraph) <= chunk_size:
                current = f"{current}\n{paragraph}"
            else:
                tail = current[-overlap:] if overlap else ""
                flush()
                current = f"{tail}\n{paragraph}" if tail else paragraph
                if len(current) > chunk_size:
                    # 交集过长时退回硬切，避免块无限膨胀
                    chunks.append(current[:chunk_size].strip())
                    current = current[chunk_size - overlap :]
            continue

        # 超长段落：先冲掉当前块，再按窗口硬切
        flush()
        start = 0
        length = len(paragraph)
        while start < length:
            end = min(start + chunk_size, length)
            piece = paragraph[start:end].strip()
            if piece:
                chunks.append(piece)
            if end >= length:
                break
            start = max(end - overlap, start + 1)

    flush()
    return [chunk for chunk in chunks if len(chunk) >= 10]
