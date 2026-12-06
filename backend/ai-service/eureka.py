"""Lightweight Eureka client registration & heartbeat for Python AI Service."""

from __future__ import annotations

import asyncio
import logging
import os
import socket

import httpx

logger = logging.getLogger("toolshare.ai.eureka")


class EurekaRegistrar:
    def __init__(self, app_name: str = "AI-SERVICE", port: int = 8086) -> None:
        self.app_name = app_name.upper()
        self.port = port
        self.eureka_url = os.getenv("EUREKA_SERVER_URL", "http://localhost:8761/eureka/").rstrip("/")
        self.hostname = os.getenv("HOSTNAME") or socket.gethostname()
        try:
            self.ip_addr = socket.gethostbyname(self.hostname)
        except Exception:
            self.ip_addr = "127.0.0.1"
        self.instance_id = f"{self.ip_addr}:{self.app_name.lower()}:{self.port}"
        self._task: asyncio.Task[None] | None = None
        self._running = False

    def _registration_payload(self) -> dict:
        base_url = f"http://{self.ip_addr}:{self.port}"
        return {
            "instance": {
                "instanceId": self.instance_id,
                "hostName": self.ip_addr,
                "app": self.app_name,
                "ipAddr": self.ip_addr,
                "status": "UP",
                "overriddenStatus": "UNKNOWN",
                "port": {"$": self.port, "@enabled": "true"},
                "securePort": {"$": 443, "@enabled": "false"},
                "countryId": 1,
                "dataCenterInfo": {
                    "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
                    "name": "MyOwn",
                },
                "homePageUrl": f"{base_url}/",
                "statusPageUrl": f"{base_url}/actuator/info",
                "healthCheckUrl": f"{base_url}/actuator/health",
                "vipAddress": self.app_name.lower(),
                "secureVipAddress": self.app_name.lower(),
            }
        }

    async def start(self) -> None:
        if os.getenv("EUREKA_ENABLED", "true").lower() == "false":
            return
        self._running = True
        self._task = asyncio.create_task(self._loop())

    async def _loop(self) -> None:
        async with httpx.AsyncClient(timeout=4.0) as client:
            registered = False
            while self._running:
                try:
                    if not registered:
                        resp = await client.post(
                            f"{self.eureka_url}/apps/{self.app_name}",
                            json=self._registration_payload(),
                            headers={"Content-Type": "application/json"},
                        )
                        if resp.status_code in (200, 204):
                            registered = True
                            logger.info("Registered %s with Eureka at %s", self.instance_id, self.eureka_url)
                    else:
                        resp = await client.put(
                            f"{self.eureka_url}/apps/{self.app_name}/{self.instance_id}",
                        )
                        if resp.status_code == 404:
                            registered = False
                except Exception as exc:
                    logger.debug("Eureka registration/heartbeat skipped: %s", exc)
                await asyncio.sleep(30)

    async def stop(self) -> None:
        self._running = False
        if self._task:
            self._task.cancel()
        try:
            async with httpx.AsyncClient(timeout=2.0) as client:
                await client.delete(
                    f"{self.eureka_url}/apps/{self.app_name}/{self.instance_id}"
                )
        except Exception:
            pass
