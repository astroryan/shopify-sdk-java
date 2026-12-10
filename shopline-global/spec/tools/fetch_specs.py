#!/usr/bin/env python3
"""Rebuilds the stored SHOPLINE global schema files from SHOPLINE's own registry.

    python3 -I shopline-global/spec/tools/fetch_specs.py <cache-dir> [version]

The registry of SHOPLINE's developer MCP package lists, per API version, the URL of a gzip file and its
MD5 tag. This script reads the registry, downloads the files of one version (default v20260901), checks
each against its tag and writes

    shopline-global/spec/openapi-<version>.json      the Admin REST OpenAPI document, as published
    shopline-global/spec/storefront-<version>.json   the Storefront GraphQL introspection result, as published
    shopline-global/spec/sources.json                URL, MD5 tag and SHA-256 of what was written

Only this script uses the network, and only when a person runs it; a build reads the stored files.
Requests are sequential with a pause; every response is kept in <cache-dir>, so a rerun fetches nothing.
The script stops at the first response that is not 200.
"""
import gzip
import hashlib
import json
import pathlib
import sys
import time
import urllib.request

REGISTRY = "https://dev-mcp.myshopline.com/dev/resources.json?agent=@shoplineos/shopline-developer-mcp"
KINDS = ("openapi", "storefront")
PAUSE_SECONDS = 2
SPEC_DIR = pathlib.Path(__file__).resolve().parent.parent


def fetch(url, cache_dir):
    cached = cache_dir / hashlib.sha256(url.encode()).hexdigest()
    if cached.exists():
        return cached.read_bytes()
    time.sleep(PAUSE_SECONDS)
    request = urllib.request.Request(url, headers={"User-Agent": "commerce-sdk-spec-fetch/1 (one-time download)"})
    with urllib.request.urlopen(request, timeout=60) as response:
        if response.status != 200:
            sys.exit(f"{url} answered {response.status}; stopping")
        data = response.read()
    cached.write_bytes(data)
    return data


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    cache_dir = pathlib.Path(sys.argv[1])
    cache_dir.mkdir(parents=True, exist_ok=True)
    version = sys.argv[2] if len(sys.argv) > 2 else "v20260901"

    registry = json.loads(fetch(REGISTRY, cache_dir))
    sources = {"registry": REGISTRY, "version": version, "files": {}}
    for kind in KINDS:
        # the registry: {"openapi": {"latest": "v…", "url": {version: url}, "tag": {version: md5}}, "storefront": {…}}
        url = registry[kind]["url"].get(version)
        tag = registry[kind]["tag"].get(version)
        if url is None or tag is None:
            sys.exit(f"the registry lists no {kind} file for {version}; stopping")
        packed = fetch(url, cache_dir)
        md5 = hashlib.md5(packed).hexdigest()
        if md5 != tag:
            sys.exit(f"{url}: MD5 {md5} is not the registry's tag {tag}; stopping")
        data = gzip.decompress(packed)
        json.loads(data)
        target = SPEC_DIR / f"{kind}-{version}.json"
        target.write_bytes(data)
        sources["files"][target.name] = {
            "url": url,
            "registryTagMd5OfGzip": tag,
            "registryLatest": registry[kind].get("latest"),
            "sha256": hashlib.sha256(data).hexdigest(),
            "bytes": len(data),
        }
        print(f"{target.name}: {len(data)} bytes, gzip MD5 {md5} equals the registry's tag")
    (SPEC_DIR / "sources.json").write_text(json.dumps(sources, indent=2, sort_keys=True) + "\n")


if __name__ == "__main__":
    main()
