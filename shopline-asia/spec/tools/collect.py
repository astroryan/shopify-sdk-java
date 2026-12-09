#!/usr/bin/env python3
"""Collects the SHOPLINE Asia reference pages into a cache directory. The only script that uses the network.

    python3 -I shopline-asia/spec/tools/collect.py <cache-dir> [--pause SECONDS]

It reads the documentation index (llms.txt), then every reference page in its markdown form, one request
at a time with a pause between requests. A page that is already in the cache is not fetched again, so a
rerun continues where the last one stopped. It stops at the first answer that is not HTTP 200.
assemble.py then builds the specification files from the cache, without the network.
"""
import argparse
import pathlib
import re
import sys
import time
import urllib.error
import urllib.request

SITE = "https://open-api.docs.shoplineapp.com"
INDEX = SITE + "/llms.txt"
USER_AGENT = "commerce-sdk-spec-collector/1.0 (one-time documentation read; github.com/astroryan)"
REFERENCE_LINK = re.compile(r"\(" + re.escape(SITE) + r"/reference/([A-Za-z0-9_.-]+?)(?:\.md)?\)")


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "text/markdown, text/plain, */*"})
    with urllib.request.urlopen(request, timeout=60) as response:
        if response.status != 200:
            raise urllib.error.HTTPError(url, response.status, "unexpected status", response.headers, None)
        return response.read()


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("cache", type=pathlib.Path)
    parser.add_argument("--pause", type=float, default=1.0, help="seconds between two requests (default 1.0)")
    args = parser.parse_args()

    pages = args.cache / "reference"
    pages.mkdir(parents=True, exist_ok=True)
    index = args.cache / "llms.txt"
    fetched = 0
    try:
        if not index.exists():
            index.write_bytes(fetch(INDEX))
            fetched += 1
            time.sleep(args.pause)
        slugs = list(dict.fromkeys(REFERENCE_LINK.findall(index.read_text(encoding="utf-8"))))
        for slug in slugs:
            page = pages / (slug + ".md")
            if page.exists():
                continue
            page.write_bytes(fetch(SITE + "/reference/" + slug + ".md"))
            fetched += 1
            time.sleep(args.pause)
    except (urllib.error.URLError, TimeoutError) as error:
        print(f"Stopped after {fetched} requests: {error}", file=sys.stderr)
        return 1
    print(f"{len(slugs)} reference pages in the index, {fetched} requests made, cache {args.cache}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
