"""Async HTTP client to fetch live ToolShare catalog and user booking data."""

from __future__ import annotations

import logging
import os
from typing import Any

import httpx

logger = logging.getLogger("toolshare.ai.tools_client")

TOOL_SERVICE_URL = os.getenv("TOOL_SERVICE_URL", "http://localhost:8083").rstrip("/")
BOOKING_SERVICE_URL = os.getenv("BOOKING_SERVICE_URL", "http://localhost:8084").rstrip("/")


def _extract_items(payload: Any) -> list[dict[str, Any]]:
    if isinstance(payload, list):
        return [item for item in payload if isinstance(item, dict)]
    if isinstance(payload, dict):
        for key in ("data", "content", "tools", "items"):
            val = payload.get(key)
            if isinstance(val, list):
                return [item for item in val if isinstance(item, dict)]
    return []


async def fetch_live_tools(
    query: str | None = None,
    latitude: float | None = None,
    longitude: float | None = None,
    radius_km: int = 20,
    limit: int = 25,
) -> list[dict[str, Any]]:
    """Fetch live tools from tool-service, preferring nearby search if coordinates exist."""
    async with httpx.AsyncClient(timeout=4.0) as client:
        if latitude is not None and longitude is not None:
            try:
                params: dict[str, Any] = {
                    "lat": latitude,
                    "lng": longitude,
                    "radiusKm": radius_km,
                    "size": limit,
                }
                if query:
                    params["search"] = query
                resp = await client.get(f"{TOOL_SERVICE_URL}/api/v1/tools/nearby", params=params)
                if resp.status_code == 200:
                    items = _extract_items(resp.json())
                    if items:
                        return items[:limit]
            except Exception as exc:
                logger.warning("Nearby tool lookup failed, falling back to /api/v1/tools: %s", exc)

        for path in ("/api/v1/tools", "/api/tools"):
            try:
                params = {"size": limit}
                if query:
                    params["search"] = query
                resp = await client.get(f"{TOOL_SERVICE_URL}{path}", params=params)
                if resp.status_code == 200:
                    items = _extract_items(resp.json())
                    return items[:limit]
            except Exception as exc:
                logger.warning("Tool lookup on %s failed: %s", path, exc)

    return []


async def fetch_user_bookings(auth_header: str | None) -> list[dict[str, Any]]:
    """Fetch the authenticated user's bookings from booking-service if JWT is provided."""
    if not auth_header:
        return []

    headers = {"Authorization": auth_header}
    async with httpx.AsyncClient(timeout=4.0) as client:
        for path in ("/api/bookings/me", "/api/bookings"):
            try:
                resp = await client.get(f"{BOOKING_SERVICE_URL}{path}", headers=headers)
                if resp.status_code == 200:
                    return _extract_items(resp.json())[:10]
            except Exception as exc:
                logger.warning("Booking lookup on %s failed: %s", path, exc)
    return []


def format_tools_context(tools: list[dict[str, Any]]) -> str:
    """Format live tool listings into compact context lines for the LLM."""
    if not tools:
        return "Live Tool Catalog: No matching tools are currently listed or tool-service is empty."

    lines = ["Live Tool Catalog (real-time from ToolShare database):"]
    for t in tools[:20]:
        name = t.get("name") or t.get("title") or "Unnamed Tool"
        category = t.get("category") or "General"
        price = t.get("pricePerDay") or t.get("dailyRate") or t.get("price") or "N/A"
        deposit = t.get("securityDeposit") or t.get("deposit") or "N/A"
        city = t.get("city") or t.get("location") or "Location not specified"
        available = t.get("available", True)
        status = "Available" if available else "Unavailable"
        dist = t.get("distanceKm")
        dist_str = f", {dist:.1f} km away" if isinstance(dist, (int, float)) else ""
        lines.append(
            f"- {name} | Category: {category} | ₹{price}/day | Deposit: ₹{deposit} | {city}{dist_str} | {status}"
        )
    return "\n".join(lines)


def format_bookings_context(bookings: list[dict[str, Any]]) -> str:
    """Format user's live bookings for personalized assistant answers."""
    if not bookings:
        return ""
    lines = ["Current User's Live Bookings:"]
    for b in bookings[:8]:
        tool_name = b.get("toolName") or b.get("toolTitle") or b.get("toolId") or "Tool"
        status = b.get("status") or "UNKNOWN"
        start = b.get("startDate") or "?"
        end = b.get("endDate") or "?"
        total = b.get("totalAmount") or b.get("totalPrice") or ""
        total_str = f" | Total: ₹{total}" if total != "" else ""
        lines.append(f"- {tool_name}: {status} ({start} to {end}{total_str})")
    return "\n".join(lines)
