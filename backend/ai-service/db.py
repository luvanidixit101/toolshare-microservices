"""PostgreSQL persistence for AI conversations and messages."""

from __future__ import annotations

import logging
import os
import uuid
from contextlib import contextmanager
from typing import Iterator

import psycopg
from psycopg.rows import dict_row

logger = logging.getLogger("toolshare.ai.db")


def _build_dsn() -> str:
    host = os.getenv("DB_HOST") or os.getenv("POSTGRES_HOST") or "localhost"
    port = os.getenv("DB_PORT") or os.getenv("POSTGRES_PORT") or "5432"
    user = os.getenv("DB_USERNAME") or os.getenv("POSTGRES_USER") or "admin"
    password = os.getenv("DB_PASSWORD") or os.getenv("POSTGRES_PASSWORD") or "admin"
    db_raw = os.getenv("AI_DB_NAME") or "toolshare_ai"

    if "?" in db_raw:
        db_name, query = db_raw.split("?", 1)
        query_suffix = f"?{query}"
    else:
        db_name, query_suffix = db_raw, ""

    return f"postgresql://{user}:{password}@{host}:{port}/{db_name}{query_suffix}"


@contextmanager
def get_connection() -> Iterator[psycopg.Connection]:
    dsn = _build_dsn()
    conn = psycopg.connect(dsn, row_factory=dict_row, connect_timeout=5)
    try:
        yield conn
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        conn.close()


def init_tables() -> None:
    """Ensure ai_conversations and ai_messages exist (matches existing schema)."""
    try:
        with get_connection() as conn:
            with conn.cursor() as cur:
                cur.execute(
                    """
                    CREATE TABLE IF NOT EXISTS ai_conversations (
                        id UUID PRIMARY KEY,
                        owner_id UUID NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                    );
                    """
                )
                cur.execute(
                    """
                    CREATE TABLE IF NOT EXISTS ai_messages (
                        id UUID PRIMARY KEY,
                        conversation_id UUID NOT NULL REFERENCES ai_conversations(id) ON DELETE CASCADE,
                        role VARCHAR(16) NOT NULL,
                        content VARCHAR(4000) NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
                    );
                    """
                )
        logger.info("AI database tables verified.")
    except Exception as exc:
        logger.warning("Could not initialize AI database tables at startup: %s", exc)


def get_or_create_conversation(conversation_id: str | None, owner_id: str) -> str:
    owner_uuid = uuid.UUID(owner_id)
    with get_connection() as conn:
        with conn.cursor() as cur:
            if not conversation_id or not conversation_id.strip():
                new_id = uuid.uuid4()
                cur.execute(
                    "INSERT INTO ai_conversations (id, owner_id) VALUES (%s, %s)",
                    (new_id, owner_uuid),
                )
                return str(new_id)

            conv_uuid = uuid.UUID(conversation_id)
            cur.execute(
                "SELECT id, owner_id FROM ai_conversations WHERE id = %s",
                (conv_uuid,),
            )
            row = cur.fetchone()
            if not row or str(row["owner_id"]) != str(owner_uuid):
                raise ValueError("Conversation not found")
            return str(row["id"])


def save_message(conversation_id: str, role: str, content: str) -> None:
    msg_id = uuid.uuid4()
    conv_uuid = uuid.UUID(conversation_id)
    trimmed = content[:4000]
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(
                "INSERT INTO ai_messages (id, conversation_id, role, content) VALUES (%s, %s, %s, %s)",
                (msg_id, conv_uuid, role, trimmed),
            )


def load_history(conversation_id: str, limit: int = 20) -> list[dict[str, str]]:
    conv_uuid = uuid.UUID(conversation_id)
    with get_connection() as conn:
        with conn.cursor() as cur:
            cur.execute(
                """
                SELECT role, content
                FROM ai_messages
                WHERE conversation_id = %s
                ORDER BY created_at ASC
                """,
                (conv_uuid,),
            )
            rows = cur.fetchall()
    return [{"role": r["role"], "content": r["content"]} for r in rows[-limit:]]
