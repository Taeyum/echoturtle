"""HTTP static file transport handlers for the robot control server."""

from __future__ import annotations

import asyncio
import logging
import mimetypes
from pathlib import Path
from urllib.parse import unquote


def build_http_handler(web_dir: Path):
    async def http_handler(reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        peer = writer.get_extra_info("peername")
        try:
            request_line = await reader.readline()
            if not request_line:
                return

            parts = request_line.decode("iso-8859-1").strip().split()
            if len(parts) < 2:
                await write_response(writer, 400, b"Bad Request", "text/plain")
                return

            while True:
                header = await reader.readline()
                if header in (b"\r\n", b"\n", b""):
                    break

            await serve_web_path(writer, parts[1], web_dir)
        except Exception as exc:
            logging.getLogger(__name__).error("HTTP error peer=%s error=%s", peer, exc)
            if not writer.is_closing():
                await write_response(writer, 500, b"Internal Server Error", "text/plain")
        finally:
            writer.close()
            await writer.wait_closed()

    return http_handler


async def serve_web_path(writer: asyncio.StreamWriter, raw_path: str, web_dir: Path) -> None:
    path = unquote(raw_path.split("?", 1)[0])
    if path in ("", "/"):
        path = "/index.html"

    relative_path = path.lstrip("/")
    root = web_dir.resolve()
    file_path = (root / relative_path).resolve()
    if not file_path.is_relative_to(root) or not file_path.is_file():
        await write_response(writer, 404, b"Not Found", "text/plain")
        return

    content_type = mimetypes.guess_type(file_path.name)[0] or "application/octet-stream"
    await write_response(writer, 200, file_path.read_bytes(), content_type)


async def write_response(
    writer: asyncio.StreamWriter,
    status: int,
    body: bytes,
    content_type: str,
) -> None:
    reason = {
        200: "OK",
        400: "Bad Request",
        404: "Not Found",
        500: "Internal Server Error",
    }.get(status, "OK")
    headers = (
        f"HTTP/1.1 {status} {reason}\r\n"
        f"Content-Length: {len(body)}\r\n"
        f"Content-Type: {content_type}; charset=utf-8\r\n"
        "Cache-Control: no-store\r\n"
        "Connection: close\r\n"
        "\r\n"
    ).encode("ascii")
    writer.write(headers + body)
    await writer.drain()
