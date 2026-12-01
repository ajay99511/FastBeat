#!/usr/bin/env python3
"""FastBeat feature map: one manifest, one generated graph, one drift check.

`docs/feature-map/features.toml` is the single source of truth: which product
features exist, how they depend on each other, and which files implement them.
This tool turns it into `docs/feature-map/README.md` (a Mermaid graph GitHub
renders natively, plus a per-feature index) and refuses to let it drift.

    python tools/feature_map.py check            # CI gate; exit 1 on any drift
    python tools/feature_map.py render           # regenerate README.md
    python tools/feature_map.py which PATH...    # which features own these files
    python tools/feature_map.py impact [BASE]    # features a change touches (default origin/master)

WHY A CHECK AND NOT JUST A DIAGRAM: a hand-drawn architecture map is correct on
the day it is drawn and wrong a month later, and nothing says so. Here every
path pattern must still match a file (a rename or move is caught), every Kotlin
file must belong to a feature (a new file is caught), and the generated README
must equal what the manifest produces (a stale diagram is caught). The map can
only be wrong for as long as it takes CI to run.

Stdlib only (tomllib needs Python 3.11+), like tools/verify_migration_sql.py,
so CI needs no install step. One directory walk per source root; runs in well
under a second on this repo.
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import tomllib
from dataclasses import dataclass, field
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
MAP_DIR = REPO / "docs" / "feature-map"
MANIFEST = MAP_DIR / "features.toml"
README = MAP_DIR / "README.md"

FEATURE_KEYS = {"name", "area", "summary", "entry", "status", "depends_on", "paths", "tests", "files", "docs", "tasks"}
LIST_KEYS = {"depends_on", "paths", "tests", "files", "docs", "tasks"}
AREA_KEYS = {"name", "summary"}
SOURCE_KEYS = {"package", "main", "tests", "ignore", "hub_threshold"}
STATUSES = ("shipped", "partial", "planned", "deprecated")
ID_RE = re.compile(r"^[a-z][a-z0-9]*(-[a-z0-9]+)*$")
SOURCE_SUFFIXES = (".kt", ".kts", ".java")


# --------------------------------------------------------------------------- model


@dataclass
class Feature:
    id: str
    name: str
    area: str
    summary: str
    entry: str = ""
    status: str = "shipped"
    depends_on: list[str] = field(default_factory=list)
    paths: list[str] = field(default_factory=list)  # relative to the package dir; apply to main AND test roots
    tests: list[str] = field(default_factory=list)  # extra tests, relative to the test package dir
    files: list[str] = field(default_factory=list)  # repo-relative non-source files (manifest, schemas, res)
    docs: list[str] = field(default_factory=list)  # repo-relative docs/plans
    tasks: list[str] = field(default_factory=list)  # tracker task IDs/prefixes, free text
    src: list[str] = field(default_factory=list)  # resolved: repo-relative source files
    test_files: list[str] = field(default_factory=list)  # resolved: repo-relative test files
    other: list[str] = field(default_factory=list)  # resolved: repo-relative extra files


@dataclass
class Area:
    id: str
    name: str
    summary: str = ""


@dataclass
class FeatureMap:
    package: str
    main_roots: list[str]
    test_roots: list[str]
    ignore: list[str]
    hub_threshold: int
    areas: dict[str, Area]
    features: dict[str, Feature]
    errors: list[str] = field(default_factory=list)


# --------------------------------------------------------------------------- globbing


_glob_cache: dict[str, re.Pattern[str]] = {}


def glob_re(pattern: str) -> re.Pattern[str]:
    """`**` crosses directories, `*` and `?` do not. A trailing `/` means the whole directory."""
    if pattern in _glob_cache:
        return _glob_cache[pattern]
    p = pattern + "**" if pattern.endswith("/") else pattern
    out, i = [], 0
    while i < len(p):
        if p.startswith("**/", i):
            out.append("(?:.*/)?")
            i += 3
        elif p.startswith("**", i):
            out.append(".*")
            i += 2
        elif p[i] == "*":
            out.append("[^/]*")
            i += 1
        elif p[i] == "?":
            out.append("[^/]")
            i += 1
        else:
            out.append(re.escape(p[i]))
            i += 1
    rx = re.compile("".join(out) + r"\Z")
    _glob_cache[pattern] = rx
    return rx


def matches(pattern: str, rel: str) -> bool:
    return glob_re(pattern).match(rel) is not None


def walk(root: Path, suffixes: tuple[str, ...] | None = None) -> list[str]:
    """Repo-relative posix paths of files under root, skipping build output."""
    if not root.exists():
        return []
    out = []
    for f in root.rglob("*"):
        if not f.is_file() or "build" in f.relative_to(REPO).parts[:3]:
            continue
        if suffixes is None or f.suffix in suffixes:
            out.append(f.relative_to(REPO).as_posix())
    return sorted(out)


def resolve_repo_glob(pattern: str) -> list[str]:
    """Repo-relative files matching a `files` pattern, walking only the subtree before its first wildcard."""
    if not re.search(r"[*?]", pattern) and not pattern.endswith("/"):
        target = REPO / pattern
        return [pattern] if target.is_file() else walk(target)
    head = re.split(r"[*?]", pattern, maxsplit=1)[0]
    base = head if head.endswith("/") else head.rsplit("/", 1)[0] if "/" in head else ""
    return [p for p in walk(REPO / base) if matches(pattern, p)]


# --------------------------------------------------------------------------- load + resolve


def load() -> FeatureMap:
    with MANIFEST.open("rb") as fh:
        raw = tomllib.load(fh)
    errors: list[str] = []

    src = raw.get("source", {})
    for k in set(src) - SOURCE_KEYS:
        errors.append(f"[source] unknown key '{k}'")
    for k in set(raw) - {"source", "area", "feature"}:
        errors.append(f"unknown top-level table '{k}'")

    areas = {}
    for aid, a in raw.get("area", {}).items():
        for k in set(a) - AREA_KEYS:
            errors.append(f"area '{aid}': unknown key '{k}'")
        if "name" not in a:
            errors.append(f"area '{aid}': missing 'name'")
        areas[aid] = Area(aid, a.get("name", aid), a.get("summary", ""))

    features = {}
    for fid, f in raw.get("feature", {}).items():
        if not ID_RE.match(fid):
            errors.append(f"feature '{fid}': id must be kebab-case")
        unknown = set(f) - FEATURE_KEYS
        for k in sorted(unknown):
            errors.append(f"feature '{fid}': unknown key '{k}' (allowed: {', '.join(sorted(FEATURE_KEYS))})")
        kwargs = {k: v for k, v in f.items() if k in FEATURE_KEYS}
        for k in ("name", "area", "summary"):
            if k not in f:
                errors.append(f"feature '{fid}': missing '{k}'")
                kwargs[k] = fid if k == "name" else ""
        for k in LIST_KEYS & set(kwargs):
            v = kwargs[k]
            if not isinstance(v, list) or not all(isinstance(x, str) for x in v):
                errors.append(f"feature '{fid}': '{k}' must be a list of strings, e.g. {k} = [\"...\"]")
                kwargs[k] = []
        for k in (FEATURE_KEYS - LIST_KEYS) & set(kwargs):
            if not isinstance(kwargs[k], str):
                errors.append(f"feature '{fid}': '{k}' must be a string")
                kwargs[k] = str(kwargs[k])
        features[fid] = Feature(id=fid, **kwargs)

    fm = FeatureMap(
        package=src.get("package", ""),
        main_roots=src.get("main", []),
        test_roots=src.get("tests", []),
        ignore=src.get("ignore", []),
        hub_threshold=int(src.get("hub_threshold", 3)),
        areas=areas,
        features=features,
        errors=errors,
    )
    validate_graph(fm)
    resolve(fm)
    return fm


def validate_graph(fm: FeatureMap) -> None:
    for f in fm.features.values():
        if f.area not in fm.areas:
            fm.errors.append(f"feature '{f.id}': area '{f.area}' is not declared under [area.*]")
        if f.status not in STATUSES:
            fm.errors.append(f"feature '{f.id}': status '{f.status}' not one of {', '.join(STATUSES)}")
        for d in f.depends_on:
            if d == f.id:
                fm.errors.append(f"feature '{f.id}': depends on itself")
            elif d not in fm.features:
                fm.errors.append(f"feature '{f.id}': depends_on '{d}' is not a feature")
        if f.status != "planned" and not f.paths and not f.files:
            fm.errors.append(f"feature '{f.id}': status '{f.status}' but no paths -- only 'planned' features may be empty")
        # Reported above; drop the bad references so render/impact can still run and show everything else.
        f.depends_on = [d for d in f.depends_on if d in fm.features and d != f.id]
        if f.area not in fm.areas:
            fm.areas[f.area] = Area(f.area, f"{f.area} (undeclared)")

    # Cycles make "what does this change affect" unanswerable; report the first one found.
    state: dict[str, int] = {}

    def visit(n: str, trail: list[str]) -> bool:
        state[n] = 1
        for d in fm.features[n].depends_on:
            if d not in fm.features:
                continue
            if state.get(d) == 1:
                cyc = trail[trail.index(d) :] + [d] if d in trail else [n, d]
                fm.errors.append("dependency cycle: " + " -> ".join(cyc))
                return True
            if state.get(d) is None and visit(d, trail + [d]):
                return True
        state[n] = 2
        return False

    for fid in fm.features:
        if state.get(fid) is None and visit(fid, [fid]):
            break


def rel_in(path: str, roots: list[str], package: str) -> str | None:
    """Path relative to `<root>/<package>/` if it lives under one of the roots."""
    for r in roots:
        base = f"{r}/{package}/"
        if path.startswith(base):
            return path[len(base) :]
    return None


def test_candidates(rel: str) -> list[str]:
    """A test matches a feature if its own path, or the path of the class it tests, matches."""
    stem, dot, ext = rel.rpartition(".")
    out = [rel]
    for suffix in ("Test", "Spec"):
        if stem.endswith(suffix):
            out.append(stem[: -len(suffix)] + dot + ext)
    return out


def resolve(fm: FeatureMap) -> None:
    main_files = [p for r in fm.main_roots for p in walk(REPO / r / fm.package, SOURCE_SUFFIXES)]
    test_files = [p for r in fm.test_roots for p in walk(REPO / r / fm.package, SOURCE_SUFFIXES)]
    main_rel = {p: rel_in(p, fm.main_roots, fm.package) for p in main_files}
    test_rel = {p: rel_in(p, fm.test_roots, fm.package) for p in test_files}

    owned: set[str] = set()
    for f in fm.features.values():
        for pat in f.paths:
            hit_main = [p for p, r in main_rel.items() if matches(pat, r)]
            hit_test = [p for p, r in test_rel.items() if any(matches(pat, c) for c in test_candidates(r))]
            if not hit_main and not hit_test:
                fm.errors.append(f"feature '{f.id}': path '{pat}' matches no file (renamed, moved or deleted?)")
            f.src += hit_main
            f.test_files += hit_test
        for pat in f.tests:
            hit = [p for p, r in test_rel.items() if matches(pat, r)]
            if not hit:
                fm.errors.append(f"feature '{f.id}': test '{pat}' matches no test file")
            f.test_files += hit
        for pat in f.files:
            hit = resolve_repo_glob(pat)
            if not hit:
                fm.errors.append(f"feature '{f.id}': file '{pat}' matches nothing in the repo")
            f.other += hit
        for d in f.docs:
            if not (REPO / d).exists():
                fm.errors.append(f"feature '{f.id}': doc '{d}' does not exist")
        f.src = sorted(set(f.src))
        f.test_files = sorted(set(f.test_files))
        f.other = sorted(set(f.other))
        owned.update(f.src, f.test_files)

    for p in main_files:
        if p not in owned and not ignored(fm, p):
            fm.errors.append(f"unmapped source file: {p} -- add it to a feature's 'paths' in features.toml")
    for p in test_files:
        if p not in owned and not ignored(fm, p):
            fm.errors.append(f"unmapped test file: {p} -- add it to a feature's 'tests' in features.toml")


def ignored(fm: FeatureMap, path: str) -> bool:
    return any(matches(pat, path) or matches(pat, path.rsplit("/", 1)[-1]) for pat in fm.ignore)


def owners(fm: FeatureMap, path: str) -> list[str]:
    """Features owning a repo-relative path, by pattern -- works for deleted files too."""
    out = []
    mrel = rel_in(path, fm.main_roots, fm.package)
    trel = rel_in(path, fm.test_roots, fm.package)
    for f in fm.features.values():
        hit = (
            (mrel is not None and any(matches(p, mrel) for p in f.paths))
            or (trel is not None and any(matches(p, c) for p in f.paths for c in test_candidates(trel)))
            or (trel is not None and any(matches(p, trel) for p in f.tests))
            or any(matches(p, path) for p in f.files)
        )
        if hit:
            out.append(f.id)
    return out


def dependents(fm: FeatureMap) -> dict[str, list[str]]:
    rev: dict[str, list[str]] = {fid: [] for fid in fm.features}
    for f in fm.features.values():
        for d in f.depends_on:
            if d in rev:
                rev[d].append(f.id)
    return {k: sorted(v) for k, v in rev.items()}


def hubs(fm: FeatureMap) -> list[tuple[str, list[str]]]:
    count: dict[str, list[str]] = {}
    for f in fm.features.values():
        for p in f.src:
            count.setdefault(p, []).append(f.id)
    return sorted(((p, fs) for p, fs in count.items() if len(fs) >= fm.hub_threshold), key=lambda t: (-len(t[1]), t[0]))


# --------------------------------------------------------------------------- render


def plural(n: int, word: str) -> str:
    return f"{n} {word}" if n == 1 else f"{n} {word}s"


def node_id(fid: str) -> str:
    return fid.replace("-", "_")


def short(fm: FeatureMap, path: str) -> str:
    return rel_in(path, fm.main_roots + fm.test_roots, fm.package) or path


def link(path: str) -> str:
    return "../../" + path


FOUNDATION = "foundation"
STYLE = [
    "  classDef planned stroke-dasharray: 5 5,opacity:0.7",
    "  classDef ext fill:none,stroke-dasharray: 2 2,opacity:0.8",
]


def label(f: Feature) -> str:
    counts = "planned" if f.status == "planned" else f"{plural(len(f.src), 'file')} · {plural(len(f.test_files), 'test')}"
    return f'"{f.name}<br/>{counts}"'


def overview_graph(fm: FeatureMap) -> list[str]:
    """One node per area; an edge per area pair, labelled with the number of feature dependencies it bundles.

    WHY NOT ONE GRAPH OF EVERY FEATURE: tried first. 26 nodes and ~40 cross-area edges laid out by
    Mermaid came out 3:1 wide with unreadable labels once scaled to the page. Overview + zoom-in
    is how maps stay readable as they grow.
    """
    out = ["```mermaid", "flowchart TB"]
    for a in fm.areas.values():
        members = [f for f in fm.features.values() if f.area == a.id]
        if not members or a.id == FOUNDATION:
            continue
        built = sum(1 for f in members if f.status != "planned")
        files = len({p for f in members for p in f.src})
        extra = f" + {len(members) - built} planned" if built != len(members) else ""
        out.append(f'  {node_id("area-" + a.id)}["{a.name}<br/>{plural(built, "feature")}{extra} · {plural(files, "file")}"]')
    edges: dict[tuple[str, str], int] = {}
    for f in fm.features.values():
        for d in f.depends_on:
            src, dst = f.area, fm.features[d].area
            if src != dst and FOUNDATION not in (src, dst):
                edges[(src, dst)] = edges.get((src, dst), 0) + 1
    for (src, dst), n in edges.items():
        out.append(f'  {node_id("area-" + src)} -->|{n}| {node_id("area-" + dst)}')
    out.append("```")
    return out


def area_graph(fm: FeatureMap, area: str, rev: dict[str, list[str]]) -> list[str]:
    """The area's features, plus one hop out: who depends on them (left) and what they depend on (right)."""
    members = [f for f in fm.features.values() if f.area == area]
    ids = {f.id for f in members}
    if area == FOUNDATION:
        return []
    out = ["```mermaid", "flowchart LR", f'  subgraph {node_id("area-" + area)}["{fm.areas[area].name}"]']
    out += [f"    {node_id(f.id)}[{label(f)}]" for f in members]
    out.append("  end")
    # Outside features are grouped into one node per area and side ("uses this" / "this uses"):
    # one node per outside feature stacked into an unreadable column on the busy areas.
    order = list(fm.features)
    groups: dict[str, list[str]] = {}  # group node id -> outside feature ids
    edges: list[str] = []

    def group(side: str, fid: str) -> str:
        gid = f"{side}_{node_id(fm.features[fid].area)}"
        if fid not in groups.setdefault(gid, []):
            groups[gid].append(fid)
        return gid

    for f in members:
        for d in f.depends_on:
            edge = f"  {node_id(f.id)} --> {group('out', d) if d not in ids else node_id(d)}"
            if edge not in edges:
                edges.append(edge)
        for u in rev[f.id]:
            if u not in ids:
                edge = f"  {group('in', u)} --> {node_id(f.id)}"
                if edge not in edges:
                    edges.append(edge)
    for gid, fids in groups.items():
        area_name = fm.areas[fm.features[fids[0]].area].name
        names = "<br/>".join(fm.features[x].name for x in sorted(fids, key=order.index))
        out.append(f'  {gid}["<b>{area_name}</b><br/>{names}"]')
    out += edges
    out += STYLE
    planned = [node_id(f.id) for f in members if f.status == "planned"]
    if planned:
        out.append(f"  class {','.join(planned)} planned")
    if groups:
        out.append(f"  class {','.join(groups)} ext")
    out.append("```")
    return out


def render(fm: FeatureMap) -> str:
    rev = dependents(fm)
    hub_list = hubs(fm)
    hub_set = {p: len(fs) for p, fs in hub_list}
    feats = list(fm.features.values())
    built = [f for f in feats if f.status != "planned"]
    n_src = len({p for f in feats for p in f.src})
    n_test = len({p for f in feats for p in f.test_files})

    L: list[str] = []
    w = L.append
    w("<!-- GENERATED by tools/feature_map.py from features.toml. Do not edit by hand:")
    w("     edit features.toml, then run `python tools/feature_map.py render`. CI fails if this file is stale. -->")
    w("")
    w("# FastBeat feature map")
    w("")
    w(
        f"**{len(built)} built features** and **{len(feats) - len(built)} planned** across {len(fm.areas)} areas, "
        f"covering **{n_src} source files** and **{n_test} test files**. Every Kotlin file in the app belongs to at least one feature; CI checks it."
    )
    w("")
    w("- **Find a feature's code:** pick it in the graph or the [index](#index), then open its section.")
    w("- **Find a file's feature:** `python tools/feature_map.py which <path>`")
    w("- **See what a branch touches:** `python tools/feature_map.py impact` (paste the output into the PR)")
    w("- **Change the map:** edit [`features.toml`](features.toml), run `python tools/feature_map.py render`, commit both.")
    w("")
    w("## Overview")
    w("")
    w("Areas of the product, and how many feature-level dependencies cross between them. An arrow means")
    w("*depends on*. Each area's section below zooms in to its features. Foundation is used by everything")
    w("and is left out of the arrows.")
    w("")
    L.extend(overview_graph(fm))
    w("")
    w("## Index")
    w("")
    w("| Feature | Area | Where in the app | Status | Files | Tests | Depends on | Used by |")
    w("|---|---|---|---|---:|---:|---|---|")
    for f in feats:
        deps = ", ".join(f"[{fm.features[d].name}](#{d})" for d in f.depends_on) or "—"
        used = ", ".join(f"[{fm.features[u].name}](#{u})" for u in rev[f.id]) or "—"
        w(
            f"| [{f.name}](#{f.id}) | {fm.areas[f.area].name} | {f.entry or '—'} | {f.status} "
            f"| {len(f.src)} | {len(f.test_files)} | {deps} | {used} |"
        )
    w("")
    for a in fm.areas.values():
        members = [f for f in feats if f.area == a.id]
        if not members:
            continue
        w(f"## {a.name}")
        w("")
        if a.summary:
            w(a.summary)
            w("")
        L.extend(area_graph(fm, a.id, rev))
        w("")
        for f in members:
            w(f'<a id="{f.id}"></a>')
            w("")
            w(f"### {f.name}")
            w("")
            meta = [f"`{f.id}`", f"**Status:** {f.status}"]
            if f.entry:
                meta.append(f"**Where:** {f.entry}")
            w(" · ".join(meta))
            w("")
            w(f.summary.strip())
            w("")
            if f.depends_on:
                w("**Depends on:** " + ", ".join(f"[{fm.features[d].name}](#{d})" for d in f.depends_on) + "  ")
            if rev[f.id]:
                w("**Used by:** " + ", ".join(f"[{fm.features[u].name}](#{u})" for u in rev[f.id]) + "  ")
            if f.tasks:
                w("**Tracker:** " + ", ".join(f"`{t}`" for t in f.tasks) + "  ")
            if f.docs:
                w("**Docs:** " + ", ".join(f"[{Path(d).name}]({link(d)})" for d in f.docs) + "  ")
            w("")
            for title, files in (("Source", f.src), ("Tests", f.test_files), ("Other files", f.other)):
                if not files:
                    continue
                w(f"<details><summary>{title} ({len(files)})</summary>")
                w("")
                for p in files:
                    mark = f" — shared by {hub_set[p]} features" if p in hub_set else ""
                    w(f"- [`{short(fm, p)}`]({link(p)}){mark}")
                w("")
                w("</details>")
                w("")
    w("## Hot spots")
    w("")
    if hub_list:
        w(
            f"Source files that {fm.hub_threshold} or more features depend on. A change here has the widest blast radius, "
            "so these files are the first candidates for splitting and the ones to review hardest."
        )
        w("")
        w("| File | Features |")
        w("|---|---|")
        for p, fs in hub_list:
            w(f"| [`{short(fm, p)}`]({link(p)}) | {len(fs)}: " + ", ".join(f"[{fm.features[x].name}](#{x})" for x in fs) + " |")
    else:
        w("None: no source file is shared by enough features to count as a hot spot.")
    w("")
    w("## Test gaps")
    w("")
    untested = [f for f in built if not f.test_files]
    if untested:
        w(
            "Built features with no unit or instrumented test attributed to them. CI runs no instrumented tests, "
            "so for these a green build proves only that the code compiles."
        )
        w("")
        for f in untested:
            w(f"- [{f.name}](#{f.id}): {plural(len(f.src), 'source file')}")
    else:
        w("None: every built feature has at least one test.")
    w("")
    return "\n".join(L)


# --------------------------------------------------------------------------- commands


def normalized(text: str) -> str:
    return text.replace("\r\n", "\n")


def report_errors(fm: FeatureMap) -> None:
    for e in fm.errors:
        print(f"error: {e}", file=sys.stderr)


def cmd_check(fm: FeatureMap, _: argparse.Namespace) -> int:
    expected = render(fm)
    if not README.exists() or normalized(README.read_text(encoding="utf-8")) != expected:
        fm.errors.append(f"{README.relative_to(REPO).as_posix()} is stale -- run `python tools/feature_map.py render` and commit it")
    report_errors(fm)
    if fm.errors:
        print(f"feature map: {len(fm.errors)} problem(s)", file=sys.stderr)
        return 1
    print(f"feature map OK: {len(fm.features)} features, every source and test file mapped, README current")
    return 0


def cmd_render(fm: FeatureMap, _: argparse.Namespace) -> int:
    README.write_text(render(fm), encoding="utf-8", newline="\n")
    print(f"wrote {README.relative_to(REPO).as_posix()}")
    report_errors(fm)
    return 1 if fm.errors else 0


def to_repo_rel(arg: str) -> str:
    p = Path(arg)
    p = (Path.cwd() / p).resolve() if not p.is_absolute() else p.resolve()
    try:
        return p.relative_to(REPO).as_posix()
    except ValueError:
        return arg.replace("\\", "/")


def cmd_which(fm: FeatureMap, ns: argparse.Namespace) -> int:
    status = 0
    for arg in ns.paths:
        path = to_repo_rel(arg)
        found = owners(fm, path)
        if found:
            print(f"{path}: " + ", ".join(f"{fid} ({fm.features[fid].name})" for fid in found))
        else:
            print(f"{path}: not mapped")
            status = 1
    return status


def git(*args: str) -> list[str]:
    out = subprocess.run(["git", *args], cwd=REPO, capture_output=True, text=True, check=True).stdout
    return [line for line in out.splitlines() if line]


def cmd_impact(fm: FeatureMap, ns: argparse.Namespace) -> int:
    try:
        changed = set(git("diff", "--name-only", f"{ns.base}...HEAD"))
        changed |= set(git("diff", "--name-only", "HEAD"))
        changed |= set(git("ls-files", "--others", "--exclude-standard"))
    except subprocess.CalledProcessError as e:
        print(f"git failed: {e.stderr.strip()}", file=sys.stderr)
        return 2

    touched: dict[str, list[str]] = {}
    unmapped = []
    for p in sorted(changed):
        fs = owners(fm, p)
        for fid in fs:
            touched.setdefault(fid, []).append(p)
        if not fs and p.endswith(SOURCE_SUFFIXES) and (rel_in(p, fm.main_roots + fm.test_roots, fm.package) is not None):
            unmapped.append(p)

    rev = dependents(fm)
    downstream: set[str] = set()
    stack = list(touched)
    while stack:
        for u in rev.get(stack.pop(), []):
            if u not in touched and u not in downstream:
                downstream.add(u)
                stack.append(u)

    hub_set = {p: fs for p, fs in hubs(fm)}
    print(f"### Features touched (vs `{ns.base}`)\n")
    if not touched:
        print("None: no changed file belongs to a feature.\n")
    order = list(fm.features)
    for fid in sorted(touched, key=order.index):
        f = fm.features[fid]
        files = touched[fid]
        # A feature reached only through a hot spot may not have changed at all; say so rather than cry wolf.
        via = ", only via a hot spot" if all(p in hub_set for p in files) else ""
        print(f"- **{f.name}** (`{fid}`): {plural(len(files), 'file')}{via}")
        if ns.files:
            for p in files:
                print(f"  - `{p}`")
    if downstream:
        print("\n### Also worth a look (they depend on a touched feature)\n")
        for fid in sorted(downstream, key=order.index):
            tag = " (planned)" if fm.features[fid].status == "planned" else ""
            print(f"- {fm.features[fid].name} (`{fid}`){tag}")
    hot = sorted({p for ps in touched.values() for p in ps if p in hub_set})
    if hot:
        print("\n### Hot spots changed\n")
        for p in hot:
            print(f"- `{short(fm, p)}` is shared by {len(hub_set[p])} features")
    if unmapped:
        print("\n### Not in the map yet\n")
        for p in unmapped:
            print(f"- `{p}`: add it to features.toml, or `check` will fail")
    return 0


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    sub = ap.add_subparsers(dest="cmd")
    sub.add_parser("check", help="validate the map against the code (default)")
    sub.add_parser("render", help="regenerate docs/feature-map/README.md")
    w = sub.add_parser("which", help="which features own these files")
    w.add_argument("paths", nargs="+")
    i = sub.add_parser("impact", help="features touched by the current branch and working tree")
    i.add_argument("base", nargs="?", default="origin/master")
    i.add_argument("--files", action="store_true", help="list the changed files under each feature")
    ns = ap.parse_args(argv)
    fm = load()
    return {"check": cmd_check, "render": cmd_render, "which": cmd_which, "impact": cmd_impact, None: cmd_check}[ns.cmd](fm, ns)


if __name__ == "__main__":
    sys.exit(main())
