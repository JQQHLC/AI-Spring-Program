"""知识库文档解析：PDF / DOCX / TXT / MD -> 纯文本。

只负责把文件变成文字，切片和向量化仍走 indexer。
"""

from __future__ import annotations

import re
from io import BytesIO
from pathlib import Path

ALLOWED_EXTENSIONS = {".pdf", ".txt", ".md", ".docx"}
MAX_BYTES = 10 * 1024 * 1024


def _pdf_text(data: bytes) -> str:
    from pypdf import PdfReader

    reader = PdfReader(BytesIO(data))
    pages = [(page.extract_text() or "") for page in reader.pages]
    return "\n\n".join(pages)


def _docx_text(data: bytes) -> str:
    from docx import Document

    document = Document(BytesIO(data))
    parts = [paragraph.text for paragraph in document.paragraphs]
    for table in document.tables:
        for row in table.rows:
            parts.append(" | ".join(cell.text for cell in row.cells))
    return "\n".join(parts)


def _plain_text(data: bytes) -> str:
    for encoding in ("utf-8-sig", "utf-8", "gb18030"):
        try:
            return data.decode(encoding)
        except UnicodeDecodeError:
            continue
    raise ValueError("无法识别文件编码，请另存为 UTF-8 或 GBK 后重试")


def _normalize(text: str) -> str:
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    text = re.sub(r"[ \t\u3000]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def extract_text(filename: str, data: bytes) -> tuple[str, str]:
    """返回 (标题, 正文)。标题取文件名去掉扩展名。"""
    suffix = Path(filename).suffix.lower()
    if suffix not in ALLOWED_EXTENSIONS:
        raise ValueError("只支持 PDF / TXT / MD / DOCX 格式")
    if len(data) > MAX_BYTES:
        raise ValueError("文件不能超过 10MB")
    if not data:
        raise ValueError("文件内容为空")

    if suffix == ".pdf":
        text = _pdf_text(data)
    elif suffix == ".docx":
        text = _docx_text(data)
    else:
        text = _plain_text(data)

    text = _normalize(text)
    if not text:
        raise ValueError("没有提取到文本，扫描版 PDF 需要先做 OCR")
    return Path(filename).stem, text
