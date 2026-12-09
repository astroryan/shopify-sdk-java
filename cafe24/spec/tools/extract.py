"""Rebuilds the three Cafe24 OpenAPI files from the public API reference.

Cafe24 publishes no specification file. Every endpoint page of https://apidocs.cafe24.com embeds one
complete OpenAPI operation (base64 of a zlib-deflated JSON document, in the page's script chunk). This
script reads the sitemap, the site's two bundles (to learn each page's chunk file) and then one chunk per
endpoint page, decodes the operation, and writes one OpenAPI 3 document per API next to this directory,
plus extract-report.md.

usage: python3 -I cafe24/spec/tools/extract.py --cache <directory> [--limit N] [--offline]

  --cache    where fetched pages and chunks are kept; a rerun reads them from there and fetches nothing
             twice. Use a directory outside the repository.
  --limit    read only the first N endpoint pages of each API (a trial run; the files are then partial)
  --offline  never use the network: fail on a page that is not in the cache

The network is used by this script only, one request at a time with a pause in between, and the run stops
at the first HTTP error. The Gradle build never runs it: it reads the committed files.
"""
import argparse
import base64
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
import zlib

SITE = "https://apidocs.cafe24.com"
SITEMAP = SITE + "/en/sitemap.xml"
VERSION = "2026-09-01"
USER_AGENT = "commerce-sdk-spec-extract/1.0 (one sequential read of the API reference)"
PAUSE_SECONDS = 0.5

# Section of the reference site -> (file name, number of operations the sidebar lists for 2026-09-01)
APIS = {
    "admin": ("admin", 533),
    "front": ("front", 18),
    "oidc": ("customer", 6),
}

# Parts of an embedded operation that are not part of an OpenAPI operation
PAGE_ONLY_KEYS = ("method", "path", "servers", "securitySchemes", "info", "postman", "extensions",
                  "x-codeSamples", "jsonRequestBodyExample")


class Fetcher:
    def __init__(self, cache, offline):
        self.cache = cache
        self.offline = offline
        self.requests = 0

    def get(self, url, cache_name):
        path = os.path.join(self.cache, cache_name)
        if os.path.isfile(path):
            with open(path, "rb") as f:
                return f.read()
        if self.offline:
            raise SystemExit("not in the cache and --offline is set: " + url)
        if self.requests:
            time.sleep(PAUSE_SECONDS)
        self.requests += 1
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                body = response.read()
        except urllib.error.HTTPError as e:
            raise SystemExit("stopped: HTTP %d for %s (run again later; the cache keeps what was read)" % (e.code, url))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(body)
        return body


def decode_operation(chunk_text):
    """The operation embedded in a page chunk, or None when the chunk has none."""
    match = re.search(r'"?api"?:"([A-Za-z0-9+/=]+)"', chunk_text)
    if not match:
        return None
    blob = base64.b64decode(match.group(1))
    try:
        text = zlib.decompress(blob)
    except zlib.error:
        text = zlib.decompress(blob, -15)
    return json.loads(text)


def read_chunk_table(fetcher, any_page):
    """Maps (section, slug) to the URL of the page's script chunk.

    The static HTML of a page names only the site's two bundles. The main bundle maps each route to the
    name of its content chunk, and the runtime bundle maps chunk names to the content hash in the file name.
    Both hashes change with every deploy of the reference, so they are read, never stored.
    """
    html = fetcher.get("%s/en/docs/%s/%s" % ((SITE,) + any_page), "pages/%s/%s.html" % any_page).decode("utf-8")
    bundles = {}
    for src in re.findall(r'<script[^>]+src="(/en/assets/js/[^"]+\.js)"', html):
        name = src.rsplit("/", 1)[-1]
        bundles[name.split(".")[0]] = fetcher.get(SITE + src, "chunks/" + name).decode("utf-8")
    if "main" not in bundles or "runtime~main" not in bundles:
        raise SystemExit("stopped: the page does not name the main and runtime bundles; the site has changed")
    names = dict(re.findall(r'(\d+):"([0-9a-f]{8})"', bundles["runtime~main"].split('[e]||e)+"."+')[0]))
    hashes = dict(re.findall(r'(\d+):"([0-9a-f]{8})"', bundles["runtime~main"].split('[e]||e)+"."+')[1].split('+".js"')[0]))
    files = {names.get(chunk_id, chunk_id): "%s.%s.js" % (names.get(chunk_id, chunk_id), hashes[chunk_id])
             for chunk_id in hashes}
    table = {}
    for section, slug, content in re.findall(
            r'"/en/docs/(admin|front|oidc)/([^"/]+)-[0-9a-f]{3}":\{"__comp":"[^"]+","content":"([0-9a-f]+)"\}',
            bundles["main"]):
        if content in files:
            table[(section, slug)] = "/en/assets/js/" + files[content]
    return table


def read_operation(fetcher, chunks, section, slug):
    """Returns (operation, None), or (None, reason) for a page without a decodable operation."""
    src = chunks.get((section, slug))
    if src is None:
        return None, "the site's route table names no chunk for the page"
    chunk = fetcher.get(SITE + src, "chunks/" + src.rsplit("/", 1)[-1])
    try:
        operation = decode_operation(chunk.decode("utf-8", "replace"))
    except (ValueError, zlib.error) as e:
        return None, "the embedded operation cannot be decoded: %s" % e
    if operation is None:
        return None, "no embedded operation"
    return operation, None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache", required=True)
    parser.add_argument("--limit", type=int)
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    fetcher = Fetcher(args.cache, args.offline)
    spec_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

    sitemap = fetcher.get(SITEMAP, "sitemap.xml").decode("utf-8")
    pages = {section: [] for section in APIS}
    for section, slug in re.findall(r"<loc>%s/en/docs/(admin|front|oidc)/([^/<]+)</loc>" % re.escape(SITE), sitemap):
        pages[section].append(slug)
    chunks = read_chunk_table(fetcher, ("admin", sorted(pages["admin"])[0]))

    report = ["# Extract report", "",
              "Written by `tools/extract.py`. Source: the endpoint pages of %s/en/docs/ (version %s)." % (SITE, VERSION),
              ""]
    summary = []
    for section, (name, expected) in APIS.items():
        slugs = sorted(pages[section])[:args.limit]
        paths, servers, schemes, info = {}, [], {}, None
        failed, without = [], []
        for number, slug in enumerate(slugs, 1):
            operation, reason = read_operation(fetcher, chunks, section, slug)
            if number % 50 == 0:
                print("%s: %d of %d pages" % (name, number, len(slugs)), flush=True)
            if operation is None:
                (without if reason.startswith("no embedded") else failed).append((slug, reason))
                continue
            method, path = operation.get("method"), operation.get("path")
            if not method or not path:
                failed.append((slug, "the operation has no method or path"))
                continue
            if method in paths.setdefault(path, {}):
                failed.append((slug, "%s %s is already defined by another page" % (method.upper(), path)))
                continue
            paths[path][method] = {k: v for k, v in operation.items() if k not in PAGE_ONLY_KEYS}
            # The title of the page ("Retrieve a list of orders") is only in the Postman request
            title = (operation.get("postman") or {}).get("name")
            if title:
                paths[path][method].setdefault("summary", title)
            for server in operation.get("servers") or []:
                if server not in servers:
                    servers.append(server)
            schemes.update(operation.get("securitySchemes") or {})
            info = info or operation.get("info")
        count = sum(len(methods) for methods in paths.values())
        document = {
            "openapi": "3.0.3",
            "info": dict(info or {}, version=VERSION),
            "servers": servers,
            "paths": {path: paths[path] for path in sorted(paths)},
            "components": {"securitySchemes": schemes},
        }
        file_name = "%s-%s.json" % (name, VERSION)
        data = json.dumps(document, ensure_ascii=False, indent=1, sort_keys=True).encode("utf-8") + b"\n"
        with open(os.path.join(spec_dir, file_name), "wb") as f:
            f.write(data)

        methods = {}
        for item in paths.values():
            for method in item:
                methods[method.upper()] = methods.get(method.upper(), 0) + 1
        summary.append("%s: %d of %d operations decoded, %d failed" % (name, count, expected, len(failed)))
        report += ["## %s" % file_name, "",
                   "- Pages in the sitemap under `/en/docs/%s/`: %d" % (section, len(pages[section])),
                   "- Operations decoded: **%d** (the sidebar of the reference lists %d)" % (count, expected),
                   "- By method: " + ", ".join("%s %d" % (m, methods[m]) for m in sorted(methods)),
                   "- Servers: " + ", ".join("`%s`" % s.get("url") for s in servers),
                   "- SHA-256: `%s`, %d bytes" % (hashlib.sha256(data).hexdigest(), len(data)),
                   "- Pages without an embedded operation (introductions): "
                   + (", ".join("`%s`" % slug for slug, _ in without) or "none"),
                   "- Failed: " + ("none" if not failed else ""), ""]
        report += ["  - `%s`: %s" % item for item in failed] + ([""] if failed else [])

    if args.limit:
        report += ["**Partial run (`--limit %d`): the files are not complete.**" % args.limit, ""]
    with open(os.path.join(spec_dir, "extract-report.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(report))
    print("\n".join(summary))
    print("requests sent: %d" % fetcher.requests)


if __name__ == "__main__":
    sys.exit(main())
