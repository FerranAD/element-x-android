"""Regression tests for the curated GIF catalogue."""

from http.server import ThreadingHTTPServer
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread
import unittest
from urllib.request import urlopen

from catalogue import load_catalogue, make_handler, PAGE_SIZE


class CatalogueTest(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.index = self.root / "index.json"
        self.gif = (
            Path(__file__).resolve().parents[2]
            / "libraries/mediaupload/impl/src/test/assets/animated_gif.gif"
        ).read_bytes()

    def write_catalogue(self, entries):
        self.index.write_text(json.dumps(entries), encoding="utf-8")
        for entry in entries:
            (self.root / f"{entry['id']}.gif").write_bytes(self.gif)

    def test_search_pages_and_download_original(self):
        entries = [{"id": str(i), "title": f"Wave {i}"} for i in range(PAGE_SIZE + 1)]
        self.write_catalogue(entries)
        with ThreadingHTTPServer(("127.0.0.1", 0), make_handler(load_catalogue(self.index))) as server:
            thread = Thread(target=server.serve_forever)
            thread.start()
            base_url = f"http://127.0.0.1:{server.server_port}"
            try:
                with urlopen(f"{base_url}/search?q=WAVE", timeout=5) as response:
                    first_page = json.load(response)
                self.assertEqual(len(first_page["items"]), PAGE_SIZE)
                self.assertEqual(first_page["next_cursor"], str(PAGE_SIZE))
                with urlopen(f"{base_url}/search?q=WAVE&cursor={PAGE_SIZE}", timeout=5) as response:
                    last_page = json.load(response)
                self.assertEqual([item["id"] for item in last_page["items"]], [str(PAGE_SIZE)])
                self.assertIsNone(last_page["next_cursor"])
                with urlopen(f"{base_url}/gif/0", timeout=5) as response:
                    self.assertEqual(response.headers.get_content_type(), "image/gif")
                    self.assertEqual(response.read(), self.gif)
            finally:
                server.shutdown()
                thread.join()

    def test_rejects_original_wider_than_android_limit(self):
        self.write_catalogue([{"id": "wave", "title": "Wave"}])
        (self.root / "wave.gif").write_bytes(self.gif[:6] + (2049).to_bytes(2, "little") + self.gif[8:])
        with self.assertRaisesRegex(ValueError, "2048"):
            load_catalogue(self.index)
