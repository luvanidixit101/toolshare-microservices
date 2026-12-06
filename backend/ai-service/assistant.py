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
    """Conversational, human-like fallback when Gemini API is unavailable."""
    q = message.lower().strip()

    # 1. Greetings
    if q in ("hi", "hii", "hello", "hey", "namaste", "kem cho", "good morning", "good evening", "good afternoon"):
        count_note = (
            f" We currently have **{len(tools)}** tool{'s' if len(tools) != 1 else ''} listed."
            if tools
            else ""
        )
        return (
            f"Hi there! I'm your ToolShare Assistant.{count_note} "
            "Are you looking to rent a tool nearby, check rental prices, list your own equipment, or get help with a booking?"
        )

    # 2. Thanks / closing
    if any(w in q for w in ("thank", "thanks", "thx", "ok bye", "bye")):
        return "You're welcome! Let me know anytime if you need help finding a tool or managing a booking on ToolShare."

    # 2b. Playful / off-topic / "secret"
    if any(w in q for w in ("secret", "joke", "who are you", "your name", "are you human", "real person")):
        return (
            "Haha, no secrets here—I'm the ToolShare AI Assistant! "
            "I'm here to help you find tools near you, check rental rates and deposits, or walk you through listing and booking equipment. "
            "What would you like to check?"
        )

    # 2c. "other info" / "more info" / "about" / "features"
    if any(w in q for w in ("other info", "more info", "about toolshare", "features", "what can you do", "tell me more")):
        return (
            "Here's a quick overview of what you can do on **ToolShare**:\n"
            "- **Find Nearby Tools (20 KM):** Browse Tools automatically uses your location to show available tools within 20 KM (adjustable 5–50 KM).\n"
            "- **List & Earn:** Owners can list idle tools with daily rates, security deposits, and GPS/manual location.\n"
            "- **Safe Bookings & Payments:** Book up to 30 days with conflict checks, pay in INR via **Razorpay**, and get your security deposit back after return.\n"
            "- **Direct Chat:** Message owners/renters directly to coordinate pickup."
        )

    parts: list[str] = []

    # 3. User bookings
    if _needs_booking_context(message):
        if bookings:
            parts.append("Here are your recent bookings on ToolShare:")
            for b in bookings[:5]:
                tool_name = b.get("toolName") or b.get("toolTitle") or "Tool"
                status = b.get("status") or "PENDING"
                start = b.get("startDate") or "?"
                end = b.get("endDate") or "?"
                parts.append(f"- **{tool_name}** — `{status}` ({start} to {end})")
        else:
            parts.append(
                "You don't have any active bookings right now. "
                "You can browse available tools on the **Browse Tools** page and pick your rental dates to book one!"
            )

    # 4. Website / platform FAQ
    faq = match_website_faq(message)
    if faq:
        parts.append(faq)

    # 5. Tool count, pricing, or "other tools"
    asks_other_tools = any(kw in q for kw in ("other tool", "more tool", "another tool", "else"))
    asks_count_or_price = any(
        kw in q
        for kw in (
            "how many", "price", "cost", "rate", "charge", "kitna", "ketla",
            "tool", "drill", "saw", "hammer", "ladder", "available", "rent",
            "catalog", "near", "find", "show", "list",
        )
    )

    if asks_other_tools:
        if len(tools) > 1:
            lines = [f"Besides the first listing, here are all **{len(tools)}** tools currently available:"]
            for t in tools[:8]:
                name = t.get("name") or t.get("title") or "Tool"
                price = t.get("pricePerDay") or t.get("price") or "N/A"
                deposit = t.get("securityDeposit") or t.get("deposit") or "N/A"
                city = t.get("city") or t.get("location") or "Local"
                lines.append(f"- **{name}** — ₹{price}/day (Deposit: ₹{deposit}) · {city}")
            parts.append("\n".join(lines))
        elif len(tools) == 1:
            only = tools[0]
            name = only.get("name") or only.get("title") or "Tool"
            price = only.get("pricePerDay") or only.get("price") or "N/A"
            parts.append(
                f"Right now, **{name}** (₹{price}/day) is the only active tool listed in the catalog. "
                "As soon as owners add and approve more tools, they'll show up on **Browse Tools**!"
            )
        else:
            parts.append(
                "There aren't any other tools listed in the catalog right now. "
                "You can check back soon on **Browse Tools** or list a tool yourself from **List a Tool**!"
            )
    elif asks_count_or_price and not faq:
        if tools:
            header = (
                f"Right now there is **1** active tool available on ToolShare:"
                if len(tools) == 1
                else f"There are currently **{len(tools)}** tools available on ToolShare:"
            )
            lines = [header]
            for t in tools[:8]:
                name = t.get("name") or t.get("title") or "Tool"
                price = t.get("pricePerDay") or t.get("price") or "N/A"
                deposit = t.get("securityDeposit") or t.get("deposit") or "N/A"
                city = t.get("city") or t.get("location") or "Local"
                dist = t.get("distanceKm")
                dist_str = f" · {dist:.1f} km away" if isinstance(dist, (int, float)) else ""
                lines.append(f"- **{name}**: ₹{price}/day (Security deposit: ₹{deposit}) · {city}{dist_str}")
            parts.append("\n".join(lines))
        else:
            parts.append(
                "There are currently **0** tools listed in the live catalog right now. "
                "You can check **Browse Tools** (20 KM radius) or be the first to list one under **List a Tool**!"
            )

    if not parts:
        if len(q) <= 8 or "?" in q:
            return (
                f"Sorry, I didn't quite catch \"{message.strip()}\". "
                "Did you want to check available tool prices, how the 20 KM nearby search works, or how to book/list a tool?"
            )
        return (
            "I'm not sure I understood that completely, but I'd love to help! "
            "Try asking something like \"What tools are available?\", \"How do I list a tool?\", or \"How does the security deposit work?\""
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
