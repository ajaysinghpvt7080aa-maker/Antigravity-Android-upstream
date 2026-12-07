#!/usr/bin/env python3
"""
Antigravity Android - Cloud Engine Server

Run this lightweight server on GitHub Codespaces, Google Colab, or any Cloud Linux VM
to offload heavy shell commands, builds, video rendering (ffmpeg/moviepy), and tool
execution from your Android phone to Cloud vCPU / RAM / GPU.

Usage:
    python3 tools/cloud-engine/cloud_engine_server.py --port 57734 --token my-secret-token
"""

from __future__ import annotations

import argparse
import json
import os
import secrets
import shutil
import subprocess
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Optional


def get_cloud_stats() -> dict:
    """Collects Cloud CPU, RAM, and GPU stats without failing if optional tools are absent."""
    cpu_count = os.cpu_count() or 1
    mem_total_mb = 0
    mem_avail_mb = 0
    try:
        with open("/proc/meminfo", "r", encoding="utf-8") as f:
            for line in f:
                if line.startswith("MemTotal:"):
                    mem_total_mb = int(line.split()[1]) // 1024
                elif line.startswith("MemAvailable:"):
                    mem_avail_mb = int(line.split()[1]) // 1024
    except OSError:
        pass

    gpu_info = "none"
    if shutil.which("nvidia-smi"):
        try:
            res = subprocess.run(
                ["nvidia-smi", "--query-gpu=name,memory.total", "--format=csv,noheader"],
                capture_output=True,
                text=True,
                timeout=5,
            )
            if res.returncode == 0 and res.stdout.strip():
                gpu_info = res.stdout.strip()
        except Exception:
            pass

    return {
        "cpuCores": cpu_count,
        "memTotalMb": mem_total_mb,
        "memAvailableMb": mem_avail_mb,
        "gpu": gpu_info,
    }


def make_handler(auth_token: str, work_dir: str, upstream_hub: Optional[str]):
    class CloudEngineHandler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, format: str, *args) -> None:
            print(f"[CloudEngine] {self.address_string()} - {format % args}")

        def _send_json(self, status_code: int, payload: dict) -> None:
            body = json.dumps(payload).encode("utf-8")
            self.send_response(status_code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)

        def _is_authorized(self) -> bool:
            token = self.headers.get("x-codeium-csrf-token", "")
            return bool(token) and secrets.compare_digest(token, auth_token)

        def _read_body(self) -> bytes:
            length = int(self.headers.get("Content-Length", "0") or "0")
            return self.rfile.read(length) if length > 0 else b""

        def do_GET(self) -> None:
            if self.path == "/cloud/stats":
                if not self._is_authorized():
                    self._send_json(401, {"error": "Unauthorized"})
                    return
                self._send_json(200, get_cloud_stats())
                return
            if self.path == "/health":
                self._send_json(200, {"status": "ok", "engine": "cloud-engine"})
                return
            self._send_json(404, {"error": "Not found"})

        def do_POST(self) -> None:
            if not self._is_authorized():
                self._send_json(401, {"error": "Unauthorized: invalid x-codeium-csrf-token"})
                return

            raw_body = self._read_body()

            if self.path == "/cloud/exec":
                try:
                    req_json = json.loads(raw_body.decode("utf-8") or "{}")
                except Exception as exc:
                    self._send_json(400, {"error": f"Invalid JSON: {exc}"})
                    return

                cmd = str(req_json.get("command", "")).strip()
                if not cmd:
                    self._send_json(400, {"error": "Missing command"})
                    return

                try:
                    proc = subprocess.run(
                        cmd,
                        shell=True,
                        cwd=work_dir,
                        capture_output=True,
                        text=True,
                        timeout=300,
                    )
                    self._send_json(
                        200,
                        {
                            "stdout": proc.stdout,
                            "stderr": proc.stderr,
                            "exitCode": proc.returncode,
                        },
                    )
                except subprocess.TimeoutExpired:
                    self._send_json(
                        200,
                        {
                            "stdout": "",
                            "stderr": "Command timed out after 300s",
                            "exitCode": 124,
                        },
                    )
                except Exception as exc:
                    self._send_json(500, {"error": str(exc)})
                return

            if self.path == "/exa.language_server_pb.LanguageServerService/GetUserStatus":
                stats = get_cloud_stats()
                self._send_json(
                    200,
                    {
                        "userStatus": {
                            "name": "Cloud Engine",
                            "email": f"cloud@{stats['cpuCores']}cpu-{stats['memTotalMb']}mb",
                            "planStatus": {
                                "planInfo": {
                                    "planName": f"Cloud Engine ({stats['cpuCores']} vCPU, {stats['memTotalMb'] // 1024}GB RAM)",
                                    "teamsTier": "CLOUD_ENGINE",
                                }
                            },
                            "cascadeModelConfigData": {
                                "clientModelConfigs": [
                                    {"label": "Cloud Engine Remote Shell"}
                                ]
                            },
                        }
                    },
                )
                return

            if self.path == "/exa.language_server_pb.LanguageServerService/GetStatus":
                self._send_json(200, {"status": "OK", "cloudStats": get_cloud_stats()})
                return

            if upstream_hub:
                target = upstream_hub.rstrip("/") + self.path
                req = urllib.request.Request(
                    target,
                    data=raw_body,
                    method="POST",
                    headers={
                        "Content-Type": self.headers.get("Content-Type", "application/json"),
                        "x-codeium-csrf-token": auth_token,
                        "Connect-Protocol-Version": self.headers.get("Connect-Protocol-Version", "1"),
                    },
                )
                try:
                    with urllib.request.urlopen(req, timeout=60) as resp:
                        data = resp.read()
                        self.send_response(resp.status)
                        self.send_header(
                            "Content-Type",
                            resp.headers.get("Content-Type", "application/json"),
                        )
                        self.send_header("Content-Length", str(len(data)))
                        self.end_headers()
                        self.wfile.write(data)
                except Exception as exc:
                    self._send_json(502, {"error": f"Upstream hub error: {exc}"})
                return

            self._send_json(404, {"error": f"Unsupported Cloud Engine RPC: {self.path}"})

    return CloudEngineHandler


def main() -> None:
    parser = argparse.ArgumentParser(description="Antigravity Android Cloud Engine Server")
    parser.add_argument("--host", default="0.0.0.0", help="Bind address (default: 0.0.0.0)")
    parser.add_argument(
        "--port",
        type=int,
        default=int(os.environ.get("CLOUD_ENGINE_PORT", "57734")),
        help="Listen port (default: 57734)",
    )
    parser.add_argument(
        "--token",
        default=os.environ.get("CLOUD_ENGINE_TOKEN", ""),
        help="Auth CSRF token (auto-generated if omitted)",
    )
    parser.add_argument(
        "--work-dir",
        default=os.getcwd(),
        help="Working directory for remote commands (default: cwd)",
    )
    parser.add_argument(
        "--upstream-hub",
        default=os.environ.get("ANTIGRAVITY_UPSTREAM_HUB", "") or None,
        help="Optional local Antigravity Language Server URL to proxy RPCs to",
    )
    args = parser.parse_args()

    token = args.token.strip() or secrets.token_urlsafe(18)
    stats = get_cloud_stats()
    server = ThreadingHTTPServer((args.host, args.port), make_handler(token, args.work_dir, args.upstream_hub))

    print("=" * 60)
    print("Antigravity Cloud Engine Server Running")
    print(f"Bind:        http://{args.host}:{args.port}")
    print(f"Work Dir:    {args.work_dir}")
    print(f"Cloud Specs: {stats['cpuCores']} vCPU | {stats['memTotalMb']} MB RAM | GPU: {stats['gpu']}")
    print(f"Auth Token:  {token}")
    print("=" * 60)
    print("In Antigravity Android -> Host Settings -> Backend Mode -> Cloud Engine:")
    print("Paste your forwarded HTTPS URL (e.g. https://<codespace>-57734.app.github.dev) and Auth Token.")
    server.serve_forever()


if __name__ == "__main__":
    main()
