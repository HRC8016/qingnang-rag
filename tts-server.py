#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
青囊智答 · 鲸鱼娘神经语音服务
------------------------------------------------
本地 HTTP 服务（默认 3002），把文字交给 Edge 神经网络 TTS，
返回 MP3 给前端播放。默认音色：zh-CN-XiaoyiNeural（Cartoon / Lively），
比浏览器自带的中文机械音更自然，也不至于太娇柔。

启动：python tts-server.py
接口：
  GET  /health
  POST /tts    JSON: {"text": "...", "voice": "zh-CN-XiaoyiNeural"}
"""

from __future__ import annotations

import asyncio
import hashlib
import json
import os
import sys
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

import edge_tts

ROOT = Path(__file__).resolve().parent
CACHE_DIR = ROOT / "tts-cache"
CACHE_DIR.mkdir(exist_ok=True)

HOST = "127.0.0.1"
PORT = 3002
DEFAULT_VOICE = "zh-CN-XiaoyiNeural"
VOICES = {
    "zh-CN-XiaoyiNeural": {"label": "小伊 · 活泼卡通", "rate": "+5%", "pitch": "+0Hz"},
    "zh-CN-XiaoxiaoNeural": {"label": "晓晓 · 温柔自然", "rate": "+4%", "pitch": "+1Hz"},
}
MAX_TEXT = 3600


def log(message: str) -> None:
    print(time.strftime("[%H:%M:%S] ") + message, flush=True)


async def _synth(text: str, voice: str, rate: str, pitch: str) -> bytes:
    communicate = edge_tts.Communicate(text, voice, rate=rate, pitch=pitch)
    audio = bytearray()
    async for chunk in communicate.stream():
        if chunk.get("type") == "audio" and chunk.get("data"):
            audio.extend(chunk["data"])
    if not audio:
        raise RuntimeError("Edge TTS 没有返回音频")
    return bytes(audio)


def synthesize(text: str, voice: str) -> bytes:
    meta = VOICES.get(voice) or VOICES[DEFAULT_VOICE]
    voice = voice if voice in VOICES else DEFAULT_VOICE
    key = hashlib.sha1(
        (voice + "|" + meta["rate"] + "|" + meta["pitch"] + "|" + text).encode("utf-8")
    ).hexdigest()
    cache_file = CACHE_DIR / (key + ".mp3")
    if cache_file.exists() and cache_file.stat().st_size > 0:
        return cache_file.read_bytes()

    audio = asyncio.run(_synth(text, voice, meta["rate"], meta["pitch"]))
    cache_file.write_bytes(audio)
    return audio


class Handler(BaseHTTPRequestHandler):
    server_version = "HLK-TTS/1.0"

    def _cors(self) -> None:
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Cache-Control", "no-store")

    def _send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def _send_bytes(self, code: int, body: bytes, content_type: str = "audio/mpeg") -> None:
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self) -> None:
        self.send_response(204)
        self._cors()
        self.end_headers()

    def do_GET(self) -> None:
        path = self.path.split("?", 1)[0]
        if path == "/health":
            self._send_json(200, {"ok": True, "voice": DEFAULT_VOICE, "voices": VOICES})
        elif path == "/voices":
            self._send_json(200, {"default": DEFAULT_VOICE, "voices": VOICES})
        else:
            self._send_json(404, {"ok": False, "error": "not_found"})

    def do_POST(self) -> None:
        if self.path.split("?", 1)[0] != "/tts":
            self._send_json(404, {"ok": False, "error": "not_found"})
            return

        try:
            length = int(self.headers.get("Content-Length") or "0")
            if length <= 0 or length > 500_000:
                raise ValueError("请求体为空或过大")
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
            text = str(payload.get("text") or "").strip()
            voice = str(payload.get("voice") or DEFAULT_VOICE)
            if not text:
                raise ValueError("text 不能为空")
            if len(text) > MAX_TEXT:
                text = text[:MAX_TEXT]
            started = time.time()
            audio = synthesize(text, voice)
            log("tts %s chars / %s / %.1fs / %d bytes" % (len(text), voice, time.time() - started, len(audio)))
            self._send_bytes(200, audio)
        except Exception as exc:  # noqa: BLE001
            log("tts failed: %s" % exc)
            self._send_json(503, {"ok": False, "error": "tts_failed", "message": str(exc)})

    def log_message(self, fmt: str, *args) -> None:
        # 不打印每个请求的默认访问日志，只保留合成日志
        return


def main() -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    log("TTS service listening on http://%s:%d" % (HOST, PORT))
    log("default voice: %s (%s)" % (DEFAULT_VOICE, VOICES[DEFAULT_VOICE]["label"]))
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        log("stopped")
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
