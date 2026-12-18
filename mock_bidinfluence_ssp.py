#!/usr/bin/env python3
"""Local OpenRTB 2.6 auction for the Variant 3 PoC. Not a production SSP."""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse
import json

HOST = "127.0.0.1"
PORT = 8765

ADM = """<!doctype html><html><body>
<script>
/* OMID verification placeholder.
   TODO(v1.3): replace with the script from the certified OM SDK partner build. */
window.omidBridge = window.omidBridge || {available:false};
</script>
<div id="ad">Bidinfluence PoC banner</div>
</body></html>"""

BAD_ADM = """<!doctype html><html><body>
<div id="ad">Bad-ad probe</div>
<script>
setTimeout(function () {
  window.location = "https://play.google.com/store/apps/details?id=com.bad.ad";
}, 500);
</script>
</body></html>"""


def auction(payload, bad_ad=False):
    request_id = payload.get("id", "poc")
    nobid = payload.get("test", {}).get("nobid") is True
    if nobid:
        return {"id": request_id, "seatbid": []}
    creative = BAD_ADM if bad_ad or payload.get("bad_ad") in (1, "1", True) else ADM
    return {
        "id": request_id,
        "seatbid": [{
            "seat": "bidinfluence",
            "bid": [{
                "id": "bid-poc-1",
                "impid": "23090",
                "price": 1.20,
                "w": 320,
                "h": 50,
                "crid": "creative-poc",
                "adm": creative,
                "nurl": "https://ssp-bcc-ads.com/win?price=${AUCTION_PRICE}",
                "burl": "https://ssp-bcc-ads.com/billing?price=${AUCTION_PRICE}",
                "ext": {
                    "prebid": {
                        "targeting": {
                            "hb_pb": "1.20",
                            "hb_cache_id": "poc-cache-23090",
                            "hb_bidder": "bidinfluence",
                        },
                        "cache": {
                            "bids": {
                                "cacheId": "poc-cache-23090",
                                "url": "https://prebid-cache.example/cache?uuid=poc-cache-23090",
                            }
                        },
                    }
                },
            }],
        }],
    }


class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length) if length else b"{}"
        try:
            payload = json.loads(raw.decode("utf-8") or "{}")
        except json.JSONDecodeError:
            payload = {}
        parsed = urlparse(self.path)
        if parsed.path != "/openrtb2/auction":
            self.send_error(404)
            return
        bad_ad = "1" in parse_qs(parsed.query).get("bad_ad", [])
        body = json.dumps(auction(payload, bad_ad=bad_ad)).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        print("[mock-ssp]", fmt % args)


if __name__ == "__main__":
    server = ThreadingHTTPServer((HOST, PORT), Handler)
    print(f"mock Bidinfluence SSP on http://{HOST}:{PORT}/openrtb2/auction")
    print(f"bad-ad creative: http://{HOST}:{PORT}/openrtb2/auction?bad_ad=1")
    server.serve_forever()
