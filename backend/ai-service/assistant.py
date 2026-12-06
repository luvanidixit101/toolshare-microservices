"""Core Python AI assistant combining ToolShare knowledge, live data, and Gemini."""

from __future__ import annotations

import logging
import os
from typing import Any

from google import genai
from google.genai import types

from knowledge_base import PLATFORM_KNOWLEDGE, match_website_faq
from tools_client import (
    fetch_live_tools,
    fetch_user_bookings,
    format_bookings_context,
    format_tools_context,
)

logger = logging.getLogger("toolshare.ai.assistant")

GEMINI_MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash")

SYSTEM_PROMPT = f"""You are **ToolShare Assistant**, a helpful, realistic customer & platform assistant for the ToolShare website.

Your responsibilities:
1. Answer questions about how the ToolShare website works (finding nearby tools within 20 KM, listing a tool, bookings, Razorpay payments & security deposits, mobile verification, profile/chat) accurately using the Platform Guide below.
2. Answer tool availability, pricing, deposit, and distance/location questions using ONLY the Live Tool Catalog and User Bookings provided in the context.
3. Never invent tool prices, listings, or booking statuses. If no tools match or the catalog is empty, tell the user honestly and suggest checking the Browse Tools page or listing a tool.
4. Be concise, friendly, and practical—use bullet points or short steps when explaining website workflows.
5. Support English, Hindi, or Gujarati naturally if the user writes in those languages.

{PLATFORM_KNOWLEDGE}
"""


def _needs_booking_context(message: str) -> bool:
    q = message.lower()
    return any(
        kw in q
        for kw in ("my booking", "my rental", "booking status", "bookings", "my order", "rented", "reservation")
    )


def _extract_search_hint(message: str) -> str | None:
    q = message.lower()
    tool_words = (
        "drill", "saw", "hammer", "ladder", "grinder", "wrench", "mower",
        "washer", "sander", "welder", "compressor", "cutter", "trimmer", "multimeter",
    )
    for word in tool_words:
        if word in q:
            return word
    return None


def _build_fallback_reply(
    message: str,
    tools: list[dict[str, Any]],
    bookings: list[dict[str, Any]],
) -> str:
    """Deterministic, realistic fallback when Gemini API is unavailable."""
    parts: list[str] = []

    if _needs_booking_context(message) and bookings:
        parts.append("Here are your recent bookings on ToolShare:")
        for b in bookings[:5]:
            tool_name = b.get("toolName") or b.get("toolTitle") or "Tool"
            status = b.get("status") or "PENDING"
            start = b.get("startDate") or "?"
            end = b.get("endDate") or "?"
            parts.append(f"- **{tool_name}** — `{status}` ({start} to {end})")

    faq = match_website_faq(message)
    if faq:
        parts.append(faq)

    q = message.lower()
    asks_tools = any(
        kw in q
        for kw in ("tool", "drill", "saw", "ladder", "available", "price", "rent", "catalog", "near", "find")
    )
    if asks_tools:
        if tools:
            parts.append("Here are currently available tools on ToolShare:")
            for t in tools[:5]:
                name = t.get("name") or t.get("title") or "Tool"
                price = t.get("pricePerDay") or t.get("price") or "N/A"
                city = t.get("city") or t.get("location") or "Local"
                dist = t.get("distanceKm")
                dist_str = f" ({dist:.1f} km away)" if isinstance(dist, (int, float)) else ""
                parts.append(f"- **{name}** — ₹{price}/day · {city}{dist_str}")
        else:
            parts.append(
                "There are currently no matching tools listed in the live catalog. "
                "You can check **Browse Tools** (20 KM radius) or list your first tool from **List a Tool**!"
            )

    if not parts:
        return (
            "Hello! I'm the **ToolShare Assistant**. I can help you with:\n"
            "- Finding available tools near you (default **20 KM** radius on **Browse Tools**)\n"
            "- Listing your own tools and setting location/pricing\n"
            "- Booking steps, **Razorpay** payments, and refundable security deposits\n"
            "- Checking your current bookings or profile requirements\n\n"
            "What would you like help with?"
        )

    return "\n\n".join(parts)


async def generate_assistant_reply(
    message: str,
    history: list[dict[str, str]],
    auth_header: str | None = None,
    latitude: float | None = None,
    longitude: float | None = None,
) -> str:
    """Gather live ToolShare context and generate a grounded response via Gemini."""
    search_hint = _extract_search_hint(message)
    tools = await fetch_live_tools(
        query=search_hint,
        latitude=latitude,
        longitude=longitude,
    )
    bookings = (
        await fetch_user_bookings(auth_header)
        if _needs_booking_context(message)
        else []
    )

    api_key = os.getenv("GEMINI_API_KEY", "").strip()
    if not api_key or api_key == "replace-with-gemini-api-key":
        logger.info("GEMINI_API_KEY not configured; using grounded Python fallback.")
        return _build_fallback_reply(message, tools, bookings)

    live_context_parts = [format_tools_context(tools)]
    bookings_ctx = format_bookings_context(bookings)
    if bookings_ctx:
        live_context_parts.append(bookings_ctx)

    system_instruction = SYSTEM_PROMPT + "\n\n" + "\n\n".join(live_context_parts)

    contents: list[types.Content] = []
    for item in history[-18:]:
        role = "model" if item.get("role", "").upper() == "MODEL" else "user"
        text = (item.get("content") or "").strip()
        if text:
            contents.append(types.Content(role=role, parts=[types.Part.from_text(text=text)]))

    if not contents or contents[-1].role != "user":
        contents.append(types.Content(role="user", parts=[types.Part.from_text(text=message)]))

    try:
        client = genai.Client(api_key=api_key)
        response = await client.aio.models.generate_content(
            model=GEMINI_MODEL,
            contents=contents,
            config=types.GenerateContentConfig(
                system_instruction=system_instruction,
                temperature=0.4,
                max_output_tokens=700,
            ),
        )
        reply = (response.text or "").strip()
        if reply:
            return reply
    except Exception as exc:
        logger.warning("Gemini API call failed, falling back to Python assistant: %s", exc)

    return _build_fallback_reply(message, tools, bookings)
