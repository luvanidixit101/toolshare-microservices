"""FastAPI entrypoint for the standalone ToolShare Python AI Service (port 8086)."""

from __future__ import annotations

import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path

from dotenv import load_dotenv
from fastapi import Depends, FastAPI, HTTPException, Request, status
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

# Load root .env if present (useful for local development)
_PARENTS = Path(__file__).resolve().parents
_ROOT_ENV = _PARENTS[2] / ".env" if len(_PARENTS) > 2 else None
if _ROOT_ENV is not None and _ROOT_ENV.exists():
    load_dotenv(_ROOT_ENV, override=False)

from assistant import generate_assistant_reply  # noqa: E402
from auth import AuthenticatedUser, get_current_user  # noqa: E402
from db import get_or_create_conversation, init_tables, load_history, save_message  # noqa: E402
from eureka import EurekaRegistrar  # noqa: E402

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger("toolshare.ai.main")

PORT = int(os.getenv("PORT", "8086"))
eureka = EurekaRegistrar(app_name="AI-SERVICE", port=PORT)


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_tables()
    await eureka.start()
    try:
        yield
    finally:
        await eureka.stop()


app = FastAPI(
    title="ToolShare AI Service",
    version="2.0.0",
    description="Python FastAPI AI Assistant for ToolShare.",
    lifespan=lifespan,
)


@app.exception_handler(HTTPException)
async def http_exception_handler(_: Request, exc: HTTPException) -> JSONResponse:
    return JSONResponse(
        status_code=exc.status_code,
        content={"success": False, "message": str(exc.detail)},
    )


class AiChatRequest(BaseModel):
    message: str = Field(..., min_length=1, max_length=4000)
    conversationId: str | None = None
    latitude: float | None = None
    longitude: float | None = None


class AiChatResponse(BaseModel):
    message: str
    conversationId: str


@app.get("/health")
@app.get("/actuator/health")
async def health() -> dict[str, str]:
    return {"status": "UP"}


@app.get("/actuator/info")
async def info() -> dict[str, str]:
    return {"service": "ai-service", "runtime": "python-fastapi"}


@app.post("/api/ai/chat", response_model=AiChatResponse)
async def chat(
    request: AiChatRequest,
    current_user: AuthenticatedUser = Depends(get_current_user),
) -> AiChatResponse:
    trimmed_msg = request.message.strip()
    if not trimmed_msg:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Message must not be blank.",
        )

    conv_id: str | None = None
    history: list[dict[str, str]] = []
    db_available = True

    try:
        conv_id = get_or_create_conversation(request.conversationId, current_user.user_id)
        save_message(conv_id, "USER", trimmed_msg)
        history = load_history(conv_id, limit=20)
    except ValueError as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Invalid or unknown conversation.",
        ) from exc
    except Exception as exc:
        db_available = False
        logger.warning("Database persistence unavailable, continuing statelessly: %s", exc)
        conv_id = request.conversationId or f"conv-{current_user.user_id[:8]}"
        history = [{"role": "USER", "content": trimmed_msg}]

    reply = await generate_assistant_reply(
        message=trimmed_msg,
        history=history,
        auth_header=current_user.auth_header,
        latitude=request.latitude,
        longitude=request.longitude,
    )

    if db_available and conv_id:
        try:
            save_message(conv_id, "MODEL", reply)
        except Exception as exc:
            logger.warning("Failed to save AI reply to DB: %s", exc)

    return AiChatResponse(message=reply, conversationId=conv_id or "")


if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host="0.0.0.0", port=PORT, reload=False)
