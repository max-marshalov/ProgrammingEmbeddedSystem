#!/usr/bin/env python3
"""Deep research helper: source pool, web search, and decision scaffolding."""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from datetime import UTC, datetime
from html import unescape
from pathlib import Path
from typing import Any
from urllib.parse import parse_qs, quote_plus, unquote, urlencode, urlparse
from urllib.request import Request, urlopen


REPO_ROOT = Path(__file__).resolve().parents[3]
SOURCE_POOL_PATH = REPO_ROOT / "skills" / "deep-research" / "source-pool.json"
CACHE_DIR = REPO_ROOT / "agent-memory" / ".cache" / "research"
KB_ROOT = REPO_ROOT / "knowledge-base"
SCRIPT_CACHE_VERSION = "2026-05-04"

USER_AGENT = "SimpleUsbKey-DeepResearch/1.0 (+local-script)"


def enable_utf8_stdio() -> None:
    for stream_name in ("stdout", "stderr"):
        stream = getattr(sys, stream_name)
        reconfigure = getattr(stream, "reconfigure", None)
        if callable(reconfigure):
            try:
                reconfigure(encoding="utf-8", errors="replace")
            except Exception:  # noqa: BLE001
                pass


enable_utf8_stdio()


def read_json(path: Path) -> dict[str, Any]:
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: Path, payload: dict[str, Any]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, ensure_ascii=True), encoding="utf-8")


def normalize_whitespace(value: str) -> str:
    return re.sub(r"\s+", " ", value.strip())


def tokenize(value: str) -> list[str]:
    return re.findall(r"[a-z0-9_]+", value.lower())


def slugify(value: str) -> str:
    value = re.sub(r"[^a-z0-9]+", "-", value.lower())
    return re.sub(r"-+", "-", value).strip("-") or "topic"


def cache_key(query: str, preset: str | None, sources: list[dict[str, Any]], limit: int) -> str:
    payload = {
        "version": SCRIPT_CACHE_VERSION,
        "query": query,
        "preset": preset,
        "sources": [source["id"] for source in sources],
        "limit": limit,
    }
    digest = hashlib.sha256(json.dumps(payload, sort_keys=True).encode("utf-8")).hexdigest()[:16]
    return f"{slugify(query)[:48]}-{digest}.json"


def load_cached_search(key: str) -> dict[str, Any] | None:
    path = CACHE_DIR / key
    if not path.exists():
        return None
    try:
        payload = read_json(path)
    except Exception:  # noqa: BLE001
        return None
    payload["cache"] = {"hit": True, "path": path.relative_to(REPO_ROOT).as_posix()}
    return payload


def save_cached_search(key: str, payload: dict[str, Any]) -> None:
    cached_payload = dict(payload)
    cached_payload["cache"] = {"hit": False, "path": (CACHE_DIR / key).relative_to(REPO_ROOT).as_posix()}
    write_json(CACHE_DIR / key, cached_payload)


def http_get(url: str, accept: str = "application/json, text/html;q=0.9") -> str:
    request = Request(url, headers={"User-Agent": USER_AGENT, "Accept": accept})
    with urlopen(request, timeout=30) as response:
        return response.read().decode("utf-8", errors="replace")


def load_pool() -> dict[str, Any]:
    return read_json(SOURCE_POOL_PATH)


def source_map() -> dict[str, dict[str, Any]]:
    pool = load_pool()
    return {source["id"]: source for source in pool["sources"]}


def select_sources(args_sources: list[str] | None, preset: str | None) -> list[dict[str, Any]]:
    pool = load_pool()
    sources = {source["id"]: source for source in pool["sources"]}
    ids: list[str] = []
    if preset:
      ids.extend(pool.get("presets", {}).get(preset, []))
    if args_sources:
      ids.extend(args_sources)
    if not ids:
      ids.extend(pool.get("presets", {}).get("general", []))
    seen = set()
    result = []
    for source_id in ids:
      if source_id in sources and source_id not in seen:
        result.append(sources[source_id])
        seen.add(source_id)
    return result


def normalize_ddg_href(href: str) -> str:
    href = unescape(href)
    if href.startswith("//duckduckgo.com/l/") or href.startswith("https://duckduckgo.com/l/"):
        parsed = urlparse(href if href.startswith("http") else f"https:{href}")
        uddg = parse_qs(parsed.query).get("uddg", [])
        if uddg:
            return unquote(uddg[0])
    if href.startswith("//"):
        return f"https:{href}"
    return href


def ddg_search(query: str, site: str | None, limit: int) -> list[dict[str, Any]]:
    site_terms = [None]
    if site:
        site_terms = [term.strip() for term in site.split("OR") if term.strip()]
    hits = []
    seen = set()
    for site_term in site_terms:
        full_query = query if not site_term else f"{query} site:{site_term}"
        url = f"https://lite.duckduckgo.com/lite/?q={quote_plus(full_query)}"
        html = http_get(url, accept="text/html")
        pattern = re.compile(r"<a[^>]*href=\"(?P<href>[^\"]+)\"[^>]*class='result-link'[^>]*>(?P<title>.*?)</a>", re.DOTALL)
        for match in pattern.finditer(html):
            href = normalize_ddg_href(match.group("href"))
            title = normalize_whitespace(re.sub(r"<.*?>", "", unescape(match.group("title"))))
            if not href or "duckduckgo.com/y.js" in href or href in seen:
                continue
            seen.add(href)
            hits.append({
                "title": title,
                "url": href,
                "snippet": f"site={site_term}" if site_term else "",
                "source": "ddg_lite",
            })
            if len(hits) >= limit:
                return hits
    return hits


def github_repo_search(query: str, limit: int) -> list[dict[str, Any]]:
    url = f"https://api.github.com/search/repositories?q={quote_plus(query)}&per_page={limit}"
    data = json.loads(http_get(url))
    return [{
        "title": item["full_name"],
        "url": item["html_url"],
        "snippet": normalize_whitespace(item.get("description") or ""),
        "source": "github_repositories",
        "stars": item.get("stargazers_count", 0)
    } for item in data.get("items", [])[:limit]]


def github_issue_search(query: str, limit: int) -> list[dict[str, Any]]:
    q = f"{query} is:issue"
    url = f"https://api.github.com/search/issues?q={quote_plus(q)}&per_page={limit}"
    data = json.loads(http_get(url))
    return [{
        "title": item["title"],
        "url": item["html_url"],
        "snippet": normalize_whitespace(item.get("body") or "")[:240],
        "source": "github_issues",
        "state": item.get("state", "")
    } for item in data.get("items", [])[:limit]]


def stackexchange_search(query: str, site: str, limit: int) -> list[dict[str, Any]]:
    params = urlencode({"order": "desc", "sort": "relevance", "site": site, "q": query, "pagesize": limit})
    data = json.loads(http_get(f"https://api.stackexchange.com/2.3/search/advanced?{params}"))
    return [{
        "title": unescape(item["title"]),
        "url": item["link"],
        "snippet": f"score={item.get('score', 0)} answers={item.get('answer_count', 0)} views={item.get('view_count', 0)} tags={','.join(item.get('tags', []))}",
        "source": f"stackexchange:{site}"
    } for item in data.get("items", [])[:limit]]


def npm_search(query: str, limit: int) -> list[dict[str, Any]]:
    url = f"https://registry.npmjs.org/-/v1/search?text={quote_plus(query)}&size={limit}"
    data = json.loads(http_get(url))
    hits = []
    for obj in data.get("objects", [])[:limit]:
        pkg = obj.get("package", {})
        hits.append({
            "title": pkg.get("name", ""),
            "url": pkg.get("links", {}).get("npm", ""),
            "snippet": normalize_whitespace(pkg.get("description") or ""),
            "source": "npm_registry",
            "version": pkg.get("version", "")
        })
    return hits


def crates_search(query: str, limit: int) -> list[dict[str, Any]]:
    url = f"https://crates.io/api/v1/crates?page=1&per_page={limit}&q={quote_plus(query)}"
    data = json.loads(http_get(url))
    return [{
        "title": item["name"],
        "url": item.get("repository") or f"https://crates.io/crates/{item['name']}",
        "snippet": normalize_whitespace(item.get("description") or ""),
        "source": "crates_io",
        "version": item.get("max_stable_version", "")
    } for item in data.get("crates", [])[:limit]]


def openalex_search(query: str, limit: int) -> list[dict[str, Any]]:
    url = f"https://api.openalex.org/works?search={quote_plus(query)}&per-page={limit}&mailto=none@example.com"
    data = json.loads(http_get(url))
    hits = []
    for item in data.get("results", [])[:limit]:
        hits.append({
            "title": item.get("display_name", ""),
            "url": item.get("primary_location", {}).get("landing_page_url") or item.get("id", ""),
            "snippet": f"cited_by={item.get('cited_by_count', 0)} year={item.get('publication_year', '')}",
            "source": "openalex"
        })
    return hits


def pypi_search(query: str, limit: int) -> list[dict[str, Any]]:
    url = f"https://pypi.org/search/?q={quote_plus(query)}"
    html = http_get(url, accept="text/html")
    hits = []
    pattern = re.compile(r'<a class="package-snippet" href="(?P<href>[^"]+)">(?P<body>.*?)</a>', re.DOTALL)
    for match in pattern.finditer(html):
        body = match.group("body")
        title_match = re.search(r'package-snippet__name">([^<]+)<', body)
        desc_match = re.search(r'package-snippet__description">([^<]*)<', body)
        if not title_match:
            continue
        hits.append({
            "title": normalize_whitespace(unescape(title_match.group(1))),
            "url": f"https://pypi.org{unescape(match.group('href'))}",
            "snippet": normalize_whitespace(unescape(desc_match.group(1) if desc_match else "")),
            "source": "pypi"
        })
        if len(hits) >= limit:
            break
    return hits


def probe_llms(domain_or_url: str) -> dict[str, Any]:
    parsed = urlparse(domain_or_url if "://" in domain_or_url else f"https://{domain_or_url}")
    base = f"{parsed.scheme}://{parsed.netloc}"
    llms_url = f"{base}/llms.txt"
    try:
        text = http_get(llms_url, accept="text/plain, text/markdown, text/html;q=0.8")
        title = text.splitlines()[0] if text else ""
        return {"url": llms_url, "available": True, "title": normalize_whitespace(title), "preview": normalize_whitespace(text[:300])}
    except Exception as exc:  # noqa: BLE001
        return {"url": llms_url, "available": False, "error": str(exc)}


def run_source_search(source: dict[str, Any], query: str, limit: int) -> list[dict[str, Any]]:
    handler = source["handler"]
    if handler == "ddg_lite":
        return ddg_search(query, None, limit)
    if handler == "ddg_lite_site":
        return ddg_search(query, source.get("site"), limit)
    if handler == "github_repositories":
        return github_repo_search(query, limit)
    if handler == "github_issues":
        return github_issue_search(query, limit)
    if handler == "stackexchange":
        return stackexchange_search(query, source.get("site", "stackoverflow"), limit)
    if handler == "npm_search":
        return npm_search(query, limit)
    if handler == "crates_search":
        return crates_search(query, limit)
    if handler == "openalex_search":
        return openalex_search(query, limit)
    if handler == "pypi_search":
        return pypi_search(query, limit)
    if handler == "llms_probe":
        result = probe_llms(query)
        return [{"title": result.get("title", "llms.txt probe"), "url": result["url"], "snippet": result.get("preview") or result.get("error", ""), "source": "llms_probe", "available": result.get("available", False)}]
    raise ValueError(f"Unsupported handler: {handler}")


def infer_presets(question: str) -> list[str]:
    tokens = set(tokenize(question))
    presets = []
    if tokens & {"stm32", "usb", "hal", "cubemx", "cmsis", "firmware", "embedded"}:
        presets.append("embedded")
    if tokens & {"python", "pip", "pypi", "django", "fastapi"}:
        presets.append("python")
    if tokens & {"node", "npm", "javascript", "typescript", "react", "vite"}:
        presets.append("javascript")
    if tokens & {"rust", "crate", "crates", "cargo"}:
        presets.append("rust")
    if tokens & {"rfc", "spec", "protocol", "standard", "w3c", "whatwg"}:
        presets.append("standards")
    if tokens & {"paper", "research", "study", "benchmark", "academic"}:
        presets.append("research")
    if not presets:
        presets.append("general")
    return presets


def cmd_sources(args: argparse.Namespace) -> int:
    pool = load_pool()
    sources = pool["sources"]
    if args.category:
        sources = [source for source in sources if source["category"] == args.category]
    if args.json:
        print(json.dumps({"sources": sources, "presets": pool.get("presets", {})}, indent=2, ensure_ascii=True))
        return 0
    for source in sources:
        print(f"- {source['id']} [{source['trust_tier']}] {source['name']}")
        print(f"  Category: {source['category']}")
        print(f"  Use: {source['description']}")
    return 0


def cmd_plan(args: argparse.Namespace) -> int:
    pool = load_pool()
    presets = infer_presets(args.question)
    recommended_ids = []
    seen = set()
    for preset in presets:
        for source_id in pool.get("presets", {}).get(preset, []):
            if source_id not in seen:
                recommended_ids.append(source_id)
                seen.add(source_id)
    source_lookup = {source["id"]: source for source in pool["sources"]}
    plan = {
        "question": args.question,
        "recommended_presets": presets,
        "recommended_sources": [source_lookup[source_id] for source_id in recommended_ids if source_id in source_lookup],
        "workflow": [
            "Start with authoritative docs/vendor/standards sources.",
            "Use GitHub Issues and Stack Overflow to find real-world breakages and workarounds.",
            "Use package registries when the decision involves library/package choice.",
            "Cross-check critical claims before making a recommendation.",
            "End with a decision memo that separates facts, assumptions, and unknowns."
        ]
    }
    if args.json:
        print(json.dumps(plan, indent=2, ensure_ascii=True))
        return 0
    print(f"Question: {args.question}")
    print(f"Recommended presets: {', '.join(presets)}")
    print("Recommended sources:")
    for source in plan["recommended_sources"]:
        print(f"- {source['id']}: {source['name']} ({source['category']}, trust={source['trust_tier']})")
    print("Workflow:")
    for step in plan["workflow"]:
        print(f"- {step}")
    return 0


def cmd_search(args: argparse.Namespace) -> int:
    sources = select_sources(args.sources, args.preset)
    key = cache_key(args.query, args.preset, sources, args.limit)
    if not args.no_cache:
        cached = load_cached_search(key)
        if cached is not None:
            return print_search_payload(cached, args.json)
    all_results = []
    for source in sources:
        try:
            results = run_source_search(source, args.query, args.limit)
            all_results.append({"source": source["id"], "name": source["name"], "results": results})
        except Exception as exc:  # noqa: BLE001
            all_results.append({"source": source["id"], "name": source["name"], "error": str(exc), "results": []})
    payload = {
        "generated_at": datetime.now(UTC).isoformat(timespec="seconds").replace("+00:00", "Z"),
        "query": args.query,
        "preset": args.preset,
        "sources": [source["id"] for source in sources],
        "results": all_results,
        "cache": {"hit": False, "path": (CACHE_DIR / key).relative_to(REPO_ROOT).as_posix()}
    }
    if not args.no_cache:
        save_cached_search(key, payload)
    return print_search_payload(payload, args.json)


def print_search_payload(payload: dict[str, Any], as_json: bool) -> int:
    all_results = payload["results"]
    if as_json:
        print(json.dumps(payload, indent=2, ensure_ascii=True))
        return 0
    cache = payload.get("cache", {})
    print(f"Query: {payload['query']}")
    if cache.get("path"):
        label = "hit" if cache.get("hit") else "stored"
        print(f"Cache: {label} ({cache['path']})")
    for block in all_results:
        print(f"\n## {block['source']} ({block['name']})")
        if block.get("error"):
            print(f"- ERROR: {block['error']}")
            continue
        if not block["results"]:
            print("- No results")
            continue
        for idx, result in enumerate(block["results"], start=1):
            print(f"{idx}. {result.get('title', '')}")
            print(f"   URL: {result.get('url', '')}")
            if result.get("snippet"):
                print(f"   Note: {normalize_whitespace(result['snippet'])[:220]}")
    return 0


def cmd_probe_llms(args: argparse.Namespace) -> int:
    result = probe_llms(args.domain)
    if args.json:
        print(json.dumps(result, indent=2, ensure_ascii=True))
        return 0
    print(f"URL: {result['url']}")
    print(f"Available: {result['available']}")
    if result.get("title"):
        print(f"Title: {result['title']}")
    if result.get("preview"):
        print(f"Preview: {result['preview']}")
    if result.get("error"):
        print(f"Error: {result['error']}")
    return 0


def cmd_local_first(args: argparse.Namespace) -> int:
    """Check the local knowledge library before going to the web.

    Prints a summary and returns exit 0 (sufficient) or 1 (go to web).
    """
    try:
        from knowledge_library import KB_ROOT as _KB, tokenize, score, load_meta  # type: ignore
    except ImportError:
        print("knowledge_library not available; proceed with web search.")
        return 1
    if not _KB.exists():
        print("No local knowledge-base yet. Proceed with web search and store findings afterwards.")
        return 1
    terms = tokenize(args.query)
    results = []
    for d in _KB.iterdir():
        if not d.is_dir() or d.name.startswith("."):
            continue
        s = score(d, terms, args.query)
        if s > 0:
            results.append((s, d.name))
    results.sort(reverse=True)
    if not results:
        print(f"No local knowledge for '{args.query}'. Proceed with web search.")
        return 1
    print(f"Local knowledge found for '{args.query}':")
    for s, slug in results[: args.top]:
        meta = load_meta(slug)
        print(f"  [{s:.0f}] {meta.get('title', slug)}")
        print(f"        knowledge-base/{slug}/findings.md")
    print()
    if results[0][0] >= args.threshold:
        print("Sufficient local knowledge — skip web search or use it to fill gaps only.")
        return 0
    print("Partial local knowledge — supplement with web search.")
    return 1


def cmd_store_findings(args: argparse.Namespace) -> int:
    """Store this session's research findings into the knowledge library."""
    import subprocess
    script = Path(__file__).parent / "knowledge_library.py"
    cmd = [sys.executable, str(script), "store", "--topic", args.topic]
    if args.finding:
        cmd += ["--finding", args.finding]
    if args.source:
        cmd += ["--source", args.source]
    if args.source_title:
        cmd += ["--source-title", args.source_title]
    if args.trust:
        cmd += ["--trust", args.trust]
    if args.used_for:
        cmd += ["--used-for", args.used_for]
    if args.tag:
        cmd += ["--tag"] + args.tag
    result = subprocess.run(cmd, capture_output=True, text=True)
    print(result.stdout, end="")
    if result.returncode != 0:
        print(result.stderr, file=sys.stderr, end="")
    return result.returncode


def cmd_decision_template(args: argparse.Namespace) -> int:
    options = args.options or ["Option A", "Option B"]
    criteria = args.criteria or ["Correctness", "Complexity", "Risk", "Performance", "Maintainability"]
    lines = [
        f"# Decision Memo: {args.question}",
        "",
        f"Date: {datetime.now(UTC).date().isoformat()}",
        "",
        "## Decision Question",
        f"- {args.question}",
        "",
        "## Options",
    ]
    for option in options:
        lines.append(f"- {option}")
    lines.extend([
        "",
        "## Evidence Sources",
        "- Official/vendor docs:",
        "- Standards/specs:",
        "- Upstream code/issues:",
        "- Community Q&A:",
        "",
        "## Confirmed Facts",
        "- ",
        "",
        "## Assumptions",
        "- ",
        "",
        "## Unknowns",
        "- ",
        "",
        "## Decision Matrix",
        "| Criterion | " + " | ".join(options) + " |",
        "| --- | " + " | ".join(["---"] * len(options)) + " |",
    ])
    for criterion in criteria:
        lines.append(f"| {criterion} | " + " | ".join([" "] * len(options)) + " |")
    lines.extend([
        "",
        "## Recommendation",
        "- Chosen option:",
        "- Why:",
        "- Tradeoffs accepted:",
        "",
        "## Next Actions",
        "1. ",
        "2. ",
        "3. "
    ])
    content = "\n".join(lines)
    print(content)
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Deep research source pool and internet search helper")
    subparsers = parser.add_subparsers(dest="command", required=True)

    p = subparsers.add_parser("sources", help="list source pool")
    p.add_argument("--category")
    p.add_argument("--json", action="store_true")
    p.set_defaults(func=cmd_sources)

    p = subparsers.add_parser("plan", help="suggest presets and sources for a question")
    p.add_argument("question")
    p.add_argument("--json", action="store_true")
    p.set_defaults(func=cmd_plan)

    p = subparsers.add_parser("search", help="search selected internet sources")
    p.add_argument("query")
    p.add_argument("--preset", choices=sorted(load_pool().get("presets", {}).keys()))
    p.add_argument("--sources", nargs="*")
    p.add_argument("--limit", type=int, default=5)
    p.add_argument("--json", action="store_true")
    p.add_argument("--no-cache", action="store_true", help="ignore and do not write research cache")
    p.set_defaults(func=cmd_search)

    p = subparsers.add_parser("probe-llms", help="probe a domain for /llms.txt")
    p.add_argument("domain")
    p.add_argument("--json", action="store_true")
    p.set_defaults(func=cmd_probe_llms)

    p = subparsers.add_parser("local-first",
        help="check local knowledge library before going to the web")
    p.add_argument("query")
    p.add_argument("--top", type=int, default=5)
    p.add_argument("--threshold", type=float, default=15.0,
                   help="score above which local knowledge is deemed sufficient")
    p.set_defaults(func=cmd_local_first)

    p = subparsers.add_parser("store-findings",
        help="store a research finding/source into the knowledge library")
    p.add_argument("--topic", required=True)
    p.add_argument("--finding", default="")
    p.add_argument("--source", default="")
    p.add_argument("--source-title", default="")
    p.add_argument("--trust", default="T3", choices=["T1", "T2", "T3", "T4"])
    p.add_argument("--used-for", default="")
    p.add_argument("--tag", nargs="*", default=[])
    p.set_defaults(func=cmd_store_findings)

    p = subparsers.add_parser("decision-template", help="print a decision memo template")
    p.add_argument("question")
    p.add_argument("--options", nargs="*")
    p.add_argument("--criteria", nargs="*")
    p.set_defaults(func=cmd_decision_template)

    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
