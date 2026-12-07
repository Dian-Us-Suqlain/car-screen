"""Serves build/out on the local network so the head unit can download the APK in Chrome.

Usage: python3 serve.py [port]
"""
import functools
import http.server
import os
import sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "build", "out")
PAGE = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Car Screen</title>
<style>body{background:#000;color:#fff;font:20px sans-serif;display:grid;place-items:center;min-height:100vh;margin:0;text-align:center}
a{display:inline-block;background:#0a84ff;color:#fff;padding:24px 44px;border-radius:20px;text-decoration:none;font-weight:700;font-size:28px}
p{color:rgba(235,235,245,.6)}</style></head>
<body><div><h1>Car Screen launcher</h1><a href="car-launcher.apk" download>Download &amp; install</a>
<p>After installing, press Home and choose Car Screen &rarr; Always.</p></div></body></html>"""


class Handler(http.server.SimpleHTTPRequestHandler):
    extensions_map = {
        **http.server.SimpleHTTPRequestHandler.extensions_map,
        ".apk": "application/vnd.android.package-archive",
    }


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8000
    if not os.path.isfile(os.path.join(OUT, "car-launcher.apk")):
        sys.exit("No APK yet - run ./build.sh first.")
    with open(os.path.join(OUT, "index.html"), "w", encoding="utf-8") as f:
        f.write(PAGE)
    handler = functools.partial(Handler, directory=OUT)
    server = http.server.ThreadingHTTPServer(("0.0.0.0", port), handler)
    print(f"Serving {OUT} on port {port}", flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
