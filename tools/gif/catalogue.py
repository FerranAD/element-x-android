#!/usr/bin/env python3
"""Serve an operator-curated GIF catalogue behind an HTTPS reverse proxy."""

import argparse
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from itertools import islice
import json
from pathlib import Path
import re
import shutil
from urllib.parse import parse_qs, urlsplit

PAGE_SIZE = 24
MAX_GIF_BYTES = 8 * 1024 * 1024
MAX_THUMBNAIL_BYTES = 256 * 1024
GIF_ID = re.compile(r"[A-Za-z0-9_-]{1,80}")


def load_catalogue(index):
    root = index.parent.resolve()
    data = json.loads(index.read_text(encoding="utf-8"))
    items = {}
    for entry in data:
        gif_id, title = entry["id"], entry["title"]
        if not GIF_ID.fullmatch(gif_id) or gif_id in items:
            raise ValueError("Invalid or duplicate GIF ID")
        if not 1 <= len(title) <= 160 or not title.isprintable():
            raise ValueError("Invalid GIF title")
        path = validate_media(root, f"{gif_id}.gif", MAX_GIF_BYTES, max_side=2048)
        thumbnail_name = f"{gif_id}.thumb.gif"
        thumbnail = None
        if (root / thumbnail_name).exists():
            thumbnail = validate_media(root, thumbnail_name, MAX_THUMBNAIL_BYTES, max_side=160)
        items[gif_id] = (title, path, thumbnail)
    return items


def validate_media(root, name, max_bytes, max_side):
    path = (root / name).resolve(strict=True)
    if path.parent != root or not path.is_file() or path.stat().st_size > max_bytes:
        raise ValueError("Invalid GIF file location or size")
    with path.open("rb") as media:
        header = media.read(10)
    if len(header) != 10 or header[:6] not in (b"GIF87a", b"GIF89a"):
        raise ValueError("Invalid GIF header")
    width = int.from_bytes(header[6:8], "little")
    height = int.from_bytes(header[8:10], "little")
    if not (1 <= width <= max_side and 1 <= height <= max_side):
        raise ValueError(f"{name}: GIF dimensions must be between 1 and {max_side} pixels")
    return path


def make_handler(catalogue):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, _format, *args):
            # Request paths may contain private search terms.
            pass

        def do_GET(self):
            url = urlsplit(self.path)
            if url.path == "/search":
                self.search(url.query)
            elif url.path.startswith("/gif/"):
                self.send_gif(url.path.removeprefix("/gif/"), thumbnail=False)
            elif url.path.startswith("/thumbnail/"):
                self.send_gif(url.path.removeprefix("/thumbnail/"), thumbnail=True)
            else:
                self.send_error(HTTPStatus.NOT_FOUND)

        def search(self, query):
            try:
                params = parse_qs(query, max_num_fields=4)
                term = params.get("q", [""])[0]
                cursor = params.get("cursor", ["0"])[0]
                if len(term) > 200 or not re.fullmatch(r"[0-9]{1,9}", cursor):
                    raise ValueError
                offset = int(cursor)
                term = term.casefold()
            except ValueError:
                self.send_error(HTTPStatus.BAD_REQUEST)
                return
            matches = (
                {"id": gif_id, "title": title, "has_thumbnail": thumbnail is not None}
                for gif_id, (title, _, thumbnail) in catalogue.items()
                if term in title.casefold()
            )
            end = offset + PAGE_SIZE
            page_items = list(islice(matches, offset, end + 1))
            page = {"items": page_items[:PAGE_SIZE], "next_cursor": str(end) if len(page_items) > PAGE_SIZE else None}
            payload = json.dumps(page, ensure_ascii=False).encode("utf-8")
            self.send_headers("application/json", len(payload))
            self.wfile.write(payload)

        def send_gif(self, gif_id, thumbnail):
            entry = catalogue.get(gif_id)
            path = None if entry is None else entry[2 if thumbnail else 1]
            if path is None:
                self.send_error(HTTPStatus.NOT_FOUND)
                return
            max_bytes = MAX_THUMBNAIL_BYTES if thumbnail else MAX_GIF_BYTES
            try:
                media = path.open("rb")
            except OSError:
                self.send_error(HTTPStatus.NOT_FOUND)
                return
            with media:
                size = media.seek(0, 2)
                if size > max_bytes:
                    self.send_error(HTTPStatus.NOT_FOUND)
                    return
                media.seek(0)
                self.send_headers("image/gif", size)
                shutil.copyfileobj(media, self.wfile, length=64 * 1024)

        def send_headers(self, content_type, length):
            self.send_response(HTTPStatus.OK)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(length))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()

    return Handler


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("index", type=Path, help="JSON index alongside the GIF files")
    parser.add_argument("--port", type=int, default=8765)
    options = parser.parse_args()
    handler = make_handler(load_catalogue(options.index))
    with ThreadingHTTPServer(("127.0.0.1", options.port), handler) as server:
        server.serve_forever()


if __name__ == "__main__":
    main()
