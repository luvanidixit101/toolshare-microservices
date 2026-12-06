"""Unit tests for the standalone ToolShare Python AI Service."""

from __future__ import annotations

import os
import unittest
import uuid
from unittest.mock import AsyncMock, patch

import jwt
from fastapi.testclient import TestClient

os.environ.setdefault("JWT_SECRET", "test-secret-key-at-least-32-bytes-long-123456")
os.environ.setdefault("EUREKA_ENABLED", "false")

import main  # noqa: E402


class AiServiceTests(unittest.TestCase):
    def setUp(self) -> None:
        self.client = TestClient(main.app)
        self.user_id = str(uuid.uuid4())
        self.token = jwt.encode(
            {"sub": self.user_id},
            os.environ["JWT_SECRET"],
            algorithm="HS256",
        )

    def test_health_endpoints(self) -> None:
        for path in ("/health", "/actuator/health"):
            resp = self.client.get(path)
            self.assertEqual(resp.status_code, 200)
            self.assertEqual(resp.json(), {"status": "UP"})

    def test_chat_requires_bearer_token(self) -> None:
        resp = self.client.post("/api/ai/chat", json={"message": "Hello"})
        self.assertEqual(resp.status_code, 401)
        self.assertEqual(resp.json()["success"], False)

    @patch("main.init_tables")
    @patch("main.get_or_create_conversation", side_effect=Exception("db offline"))
    @patch("assistant.fetch_live_tools", new_callable=AsyncMock, return_value=[])
    def test_chat_returns_realistic_website_answer(
        self,
        _mock_tools: AsyncMock,
        _mock_conv: object,
        _mock_init: object,
    ) -> None:
        with patch.dict(os.environ, {"GEMINI_API_KEY": ""}, clear=False):
            resp = self.client.post(
                "/api/ai/chat",
                headers={"Authorization": f"Bearer {self.token}"},
                json={"message": "How does 20 KM nearby search and Razorpay deposit work?"},
            )
        self.assertEqual(resp.status_code, 200)
        body = resp.json()
        self.assertIn("20 KM", body["message"])
        self.assertIn("Razorpay", body["message"])
        self.assertTrue(body["conversationId"])


if __name__ == "__main__":
    unittest.main()
