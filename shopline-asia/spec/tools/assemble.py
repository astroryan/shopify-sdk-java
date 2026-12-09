#!/usr/bin/env python3
"""Assembles the SHOPLINE Asia specification files from the reference pages that collect.py cached.

    python3 -I shopline-asia/spec/tools/assemble.py <cache-dir>

No network. Every reference page of the documentation index embeds one OpenAPI 3.0.0 fragment (one
operation and the component schemas it uses). The script unions the fragments of each API section of
the index into one document and writes, next to this directory:

    openapi.json          the Open API (https://open.shopline.io/v1)
    storefront.json       the Storefront API section
    assemble-report.md    what was read, what did not parse, every conflict between fragments

A component that two fragments define differently is a conflict: it is listed in the report, nothing
but the report is written, and the exit status is 1. Before a file is replaced, the differences to the
file that is there are printed (operations and components added, removed or changed). The same cache
gives the same bytes.
"""
import argparse
import hashlib
import json
import pathlib
import re
import sys

SITE = "https://open-api.docs.shoplineapp.com"
SECTIONS = {
    "API Reference: SHOPLINE Open API": "openapi.json",
    "API Reference: SHOPLINE Storefront API": "storefront.json",
}
REFERENCE_LINK = re.compile(r"\[(.*?)\]\(" + re.escape(SITE) + r"/reference/([A-Za-z0-9_.-]+?)(?:\.md)?\)")
DEFINITION = re.compile(r"^# OpenAPI definition\s*\n+```json\n(.*?)\n```", re.S | re.M)
UPDATED_AT = re.compile(r"^updatedAt: (\S+)", re.M)
METHODS = ("get", "put", "post", "delete", "options", "head", "patch", "trace")
# Added to every operation: the reference page it came from (SITE/reference/<slug>)
PAGE = "x-shopline-page"


def read_index(cache):
    """The reference pages of each section, in index order: {section: [(slug, title)]}."""
    sections, current = {}, None
    for line in (cache / "llms.txt").read_text(encoding="utf-8").splitlines():
        if line.startswith("## "):
            current = line[3:].strip()
        link = REFERENCE_LINK.search(line)
        if link and current in SECTIONS:
            pages = sections.setdefault(current, [])
            if link.group(2) not in [slug for slug, _ in pages]:
                pages.append((link.group(2), link.group(1)))
    return sections


def read_fragment(cache, slug):
    """(fragment, updatedAt, problem): the fragment is None when the page has no usable definition."""
    page = cache / "reference" / (slug + ".md")
    if not page.exists():
        return None, None, "the page is not in the cache"
    text = page.read_text(encoding="utf-8")
    updated = UPDATED_AT.search(text)
    block = DEFINITION.search(text)
    if not block:
        return None, updated and updated.group(1), "no OpenAPI definition block"
    try:
        fragment = json.loads(block.group(1))
    except ValueError as error:
        return None, updated and updated.group(1), f"the definition is not JSON: {error}"
    operations = [(path, method) for path, item in fragment.get("paths", {}).items() for method in item if method in METHODS]
    if len(operations) != 1:
        return None, updated and updated.group(1), f"{len(operations)} operations instead of one"
    return fragment, updated and updated.group(1), None


def assemble(cache, pages):
    """One document from the fragments of a section, and the facts for the report."""
    document = None
    paths, components, tags = {}, {}, {}
    owners = {}  # (kind, name) -> slug of the first page that defined it
    facts = {"read": len(pages), "parsed": 0, "problems": [], "conflicts": [], "updated": [],
             "forms": {}, "methods": {}, "by_tag": {}}

    def form(name):
        facts["forms"][name] = facts["forms"].get(name, 0) + 1

    for slug, title in pages:
        fragment, updated, problem = read_fragment(cache, slug)
        if updated:
            facts["updated"].append(updated)
        if problem:
            facts["problems"].append(f"`{slug}` ({title}): {problem}")
            continue
        facts["parsed"] += 1
        if document is None:
            document = {key: value for key, value in fragment.items() if key not in ("paths", "components", "tags")}
        form(f"openapi {fragment.get('openapi')}")
        form(f"documentation build {fragment.get('info', {}).get('version')}")
        for server in fragment.get("servers", []):
            form(f"server {server.get('url')}")

        for path, item in fragment["paths"].items():
            for method, operation in item.items():
                where = f"{method.upper()} {path}"
                if (where, "") in owners:
                    facts["conflicts"].append(f"operation `{where}`: page `{slug}` and page `{owners[(where, '')]}` both define it")
                    continue
                owners[(where, "")] = slug
                form("operation with operationId" if "operationId" in operation else "operation without operationId")
                form(f"operation with {len(operation.get('tags', []))} tag(s)")
                facts["methods"][method.upper()] = facts["methods"].get(method.upper(), 0) + 1
                for tag in operation.get("tags", ["(none)"]):
                    facts["by_tag"][tag] = facts["by_tag"].get(tag, 0) + 1
                operation = {**operation, PAGE: slug}
                # The document keeps the server and the security of its first fragment; an operation
                # whose fragment names another one carries its own
                for key in ("servers", "security"):
                    if fragment.get(key) != document.get(key):
                        operation.setdefault(key, fragment.get(key))
                paths.setdefault(path, {})[method] = operation
        for tag in fragment.get("tags", []):
            tags.setdefault(tag["name"], tag)
        for kind, entries in fragment.get("components", {}).items():
            for name, definition in entries.items():
                known = components.setdefault(kind, {})
                if name not in known:
                    known[name] = definition
                    owners[(kind, name)] = slug
                elif known[name] != definition:
                    facts["conflicts"].append(
                        f"`components.{kind}.{name}`: page `{slug}` differs from page `{owners[(kind, name)]}`")

    if document is None:
        return None, facts
    document["tags"] = [tags[name] for name in sorted(tags)]
    document["paths"] = {path: {method: paths[path][method] for method in METHODS if method in paths[path]}
                         for path in sorted(paths)}
    document["components"] = {kind: {name: components[kind][name] for name in sorted(components[kind])}
                              for kind in sorted(components)}
    facts["schemas"] = len(components.get("schemas", {}))
    return document, facts


def operations_of(document):
    return {f"{method.upper()} {path}": operation
            for path, item in document.get("paths", {}).items() for method, operation in item.items()}


def components_of(document):
    return {f"components.{kind}.{name}": definition
            for kind, entries in document.get("components", {}).items() for name, definition in entries.items()}


def print_differences(target, document):
    if not target.exists():
        print(f"{target.name}: new file, {len(operations_of(document))} operations")
        return
    before = json.loads(target.read_text(encoding="utf-8"))
    lines = []
    for label, old, new in (("operation", operations_of(before), operations_of(document)),
                            ("component", components_of(before), components_of(document))):
        lines += [f"  added {label} {name}" for name in sorted(new.keys() - old.keys())]
        lines += [f"  removed {label} {name}" for name in sorted(old.keys() - new.keys())]
        lines += [f"  changed {label} {name}" for name in sorted(old.keys() & new.keys()) if old[name] != new[name]]
    if before.get("info") != document.get("info"):
        lines.append(f"  info: {before.get('info', {}).get('version')} -> {document.get('info', {}).get('version')}")
    print(f"{target.name}: " + ("no difference to the file that was there" if not lines else f"{len(lines)} differences"))
    print("\n".join(lines), end="\n" if lines else "")


def serialise(document):
    return (json.dumps(document, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


def report_section(title, file_name, facts, digest):
    lines = [f"## {title} (`{file_name}`)", "",
             f"- Reference pages in the index: **{facts['read']}**",
             f"- Fragments parsed: **{facts['parsed']}**",
             f"- Fragments not usable: **{len(facts['problems'])}**",
             f"- Conflicts between fragments: **{len(facts['conflicts'])}**",
             f"- Operations: {sum(facts['methods'].values())} ("
             + ", ".join(f"{method} {count}" for method, count in sorted(facts["methods"].items())) + ")",
             f"- Named component schemas: {facts.get('schemas', 0)}"]
    if facts["updated"]:
        lines.append(f"- Pages last updated between {min(facts['updated'])} and {max(facts['updated'])}")
    lines.append(f"- SHA-256 of the file: `{digest}`" if digest else "- The file was not written.")
    lines += ["", "Form of the fragments:", ""] + [f"- {count} × {name}" for name, count in sorted(facts["forms"].items())]
    lines += ["", "Operations per tag:", "", "| Tag | Operations |", "| - | - |"]
    lines += [f"| {tag} | {count} |" for tag, count in sorted(facts["by_tag"].items())]
    for heading, entries in (("Fragments not usable", facts["problems"]), ("Conflicts", facts["conflicts"])):
        lines += ["", f"{heading}:", ""] + ([f"- {entry}" for entry in entries] or ["- none"])
    return lines + [""]


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("cache", type=pathlib.Path, help="the directory collect.py filled")
    args = parser.parse_args()
    spec = pathlib.Path(__file__).resolve().parent.parent

    index = read_index(args.cache)
    results = {section: assemble(args.cache, index.get(section, [])) for section in SECTIONS}
    conflicts = sum(len(facts["conflicts"]) for _, facts in results.values())

    report = ["# Assemble report: SHOPLINE Asia", "",
              "Written by `tools/assemble.py` from the cached reference pages of", SITE + "/llms.txt .",
              "It is rewritten on every run; the same pages give the same report.", ""]
    for section, file_name in SECTIONS.items():
        document, facts = results[section]
        digest = None
        if document is not None and conflicts == 0:
            content = serialise(document)
            digest = hashlib.sha256(content).hexdigest()
            print_differences(spec / file_name, document)
            (spec / file_name).write_bytes(content)
        report += report_section(section, file_name, facts, digest)
        print(f"{file_name}: {facts['read']} pages, {facts['parsed']} parsed, {len(facts['problems'])} not usable, "
              f"{len(facts['conflicts'])} conflicts")
    (spec / "assemble-report.md").write_bytes("\n".join(report).encode("utf-8"))
    if conflicts:
        print("Conflicts between fragments: see assemble-report.md. No specification file was written.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
