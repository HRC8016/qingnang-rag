#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
青囊智答 · RAG 检索回归测试
只依赖 Python 标准库，直接调用本机后端的 /api/kb/rag/retrieve。

用法：
  py tests/rag_regression.py
  py tests/rag_regression.py --url http://127.0.0.1:8080/api/kb/rag/retrieve
  py tests/rag_regression.py --cases tests/rag_cases.json --verbose
"""
from __future__ import annotations

import argparse
import json
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CASES = ROOT / "tests" / "rag_cases.json"
DEFAULT_REPORT = ROOT / "tests" / "rag_regression_report.json"
DEFAULT_URL = "http://127.0.0.1:8080/api/kb/rag/retrieve"


def post_json(url: str, payload: dict, timeout: int = 30) -> tuple[int, dict]:
    data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        method="POST",
        headers={"Content-Type": "application/json; charset=utf-8"},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read().decode("utf-8", errors="replace")
            return resp.status, json.loads(body)
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(body)
        except Exception:
            parsed = {"raw": body}
        return e.code, parsed


def short(text: str, width: int = 28) -> str:
    text = str(text or "").replace("\n", " ")
    return text if len(text) <= width else text[: width - 1] + "…"


def run_case(case: dict, url: str) -> dict:
    started = time.perf_counter()
    status, body = post_json(url, {"query": case["query"], "slugs": case["slugs"]})
    elapsed = round(time.perf_counter() - started, 3)
    failures: list[str] = []
    hits = body.get("hits") if isinstance(body, dict) else None
    count = body.get("count") if isinstance(body, dict) else None

    if status != 200:
        failures.append(f"HTTP {status}: {short(body, 120)}")
    if not isinstance(hits, list):
        failures.append("响应缺少 hits 数组")
        hits = []
    if not isinstance(count, int):
        failures.append("响应缺少 count 整数")
        count = len(hits)
    if count != len(hits):
        failures.append(f"count={count} 与 hits 长度={len(hits)} 不一致")

    top_k = int(case.get("top_k", 5))
    min_hits = int(case.get("min_hits", 1))
    max_hits = int(case.get("max_hits", 12))
    if count < min_hits:
        failures.append(f"召回不足：count={count} < min_hits={min_hits}")
    if count > max_hits:
        failures.append(f"召回过多：count={count} > max_hits={max_hits}")

    titles = [str(h.get("title", "")) for h in hits]
    workspaces = [str(h.get("workspace", "")) for h in hits]
    texts = "\n".join(str(h.get("text", "")) for h in hits)

    expected_titles = case.get("expected_title_any") or []
    if expected_titles:
        top_titles = titles[:top_k]
        if not any(any(term in title for term in expected_titles) for title in top_titles):
            failures.append(
                f"Top {top_k} 标题未命中期望关键词 {expected_titles}；实际：{[short(t) for t in top_titles]}"
            )

    allowed = case.get("allowed_workspaces") or []
    if allowed and any(ws not in allowed for ws in workspaces):
        bad = sorted({ws for ws in workspaces if ws not in allowed})
        failures.append(f"出现未允许的知识源：{bad}")

    required = case.get("require_workspaces") or []
    if required:
        missing = [ws for ws in required if ws not in workspaces]
        if missing:
            failures.append(f"缺少期望知识源：{missing}；实际：{sorted(set(workspaces))}")

    expected_text = case.get("expected_text_any") or []
    if expected_text and not any(term in texts for term in expected_text):
        failures.append(f"片段正文未命中期望词：{expected_text}")

    max_seconds = float(case.get("max_seconds", 12))
    if elapsed > max_seconds:
        failures.append(f"耗时 {elapsed}s 超过 {max_seconds}s")

    return {
        "id": case.get("id", case.get("name", "case")),
        "name": case.get("name", ""),
        "query": case["query"],
        "slugs": case["slugs"],
        "status": status,
        "count": count,
        "elapsed_seconds": elapsed,
        "top_titles": titles[:top_k],
        "workspaces": sorted(set(workspaces)),
        "failures": failures,
        "passed": not failures,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="青囊智答 RAG 检索回归测试")
    parser.add_argument("--url", default=None, help="检索接口地址")
    parser.add_argument("--cases", default=str(DEFAULT_CASES), help="测试用例 JSON 路径")
    parser.add_argument("--report", default=str(DEFAULT_REPORT), help="测试报告输出路径")
    parser.add_argument("--verbose", action="store_true", help="打印每个用例的 Top 标题")
    args = parser.parse_args()

    cases_path = Path(args.cases)
    if not cases_path.exists():
        print(f"[ERROR] cases file not found: {cases_path}")
        return 2
    try:
        spec = json.loads(cases_path.read_text(encoding="utf-8"))
        url = args.url or spec.get("endpoint") or DEFAULT_URL
        cases = spec["cases"]
    except Exception as e:
        print(f"[ERROR] invalid cases file: {e}")
        return 2

    print("=" * 72)
    print("青囊智答 · RAG 检索回归测试")
    print(f"endpoint: {url}")
    print(f"cases:    {len(cases)}")
    print("=" * 72)

    results = []
    for case in cases:
        result = run_case(case, url)
        results.append(result)
        mark = "PASS" if result["passed"] else "FAIL"
        print(f"[{mark}] {result['name']}  hits={result['count']}  {result['elapsed_seconds']}s")
        print(f"       Q: {result['query']}")
        if args.verbose or not result["passed"]:
            for title in result["top_titles"][:3]:
                print(f"       - {title}")
        for failure in result["failures"]:
            print(f"       ! {failure}")

    passed = sum(1 for r in results if r["passed"])
    failed = len(results) - passed
    report = {
        "generated_at": datetime.now().isoformat(timespec="seconds"),
        "endpoint": url,
        "total": len(results),
        "passed": passed,
        "failed": failed,
        "results": results,
    }
    report_path = Path(args.report)
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("-" * 72)
    print(f"SUMMARY: {passed} passed, {failed} failed, {len(results)} total")
    print(f"report:  {report_path}")
    print("=" * 72)
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
    raise SystemExit(main())
