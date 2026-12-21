#!/usr/bin/env python3

import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MARKDOWN_LINK = re.compile(r"\[[^\]]*\]\(\s*<?([^)<>\s]+)(?:\s+\"[^\"]*\")?>?\s*\)")
DOCUMENT_PATH = re.compile(r"(?<![/\w])docs/[A-Za-z0-9_./-]+")
DOCUMENT_EXTENSIONS = {".java", ".md", ".py", ".sh", ".yml", ".yaml"}
HISTORICAL_RUN_PREFIX = ROOT / "docs" / "benchmarks" / "runs"


def is_url_or_fragment(target: str) -> bool:
    lower_target = target.lower()
    return (
        lower_target.startswith(("http://", "https://", "mailto:", "tel:"))
        or target.startswith("#")
    )


def normalize_target(target: str) -> str:
    target = target.strip().strip("<>").strip()
    target = target.split("#", 1)[0].split("?", 1)[0]
    while target and target[-1] in ".,;:!)]":
        target = target[:-1]
    return target


def check_markdown_links() -> list[str]:
    errors = []
    for path in sorted(ROOT.rglob("*.md")):
        if ".git" in path.parts or path.parts[0] == "target":
            continue
        for match in MARKDOWN_LINK.finditer(path.read_text(encoding="utf-8")):
            target = normalize_target(match.group(1))
            if not target or is_url_or_fragment(target):
                continue
            if target.startswith("docs/"):
                resolved = (ROOT / target).resolve()
            else:
                resolved = (path.parent / target).resolve()
            try:
                resolved.relative_to(ROOT)
            except ValueError:
                continue
            if not resolved.exists():
                errors.append(f"{path.relative_to(ROOT)}: broken markdown link {target}")
    return errors


def is_current_source(path: Path) -> bool:
    if path.suffix not in DOCUMENT_EXTENSIONS:
        return False
    if path.is_relative_to(HISTORICAL_RUN_PREFIX):
        return False
    try:
        path.relative_to(ROOT)
    except ValueError:
        return False
    return ".git" not in path.parts and "target" not in path.parts


def check_document_paths() -> list[str]:
    errors = []
    for path in sorted(path for path in ROOT.rglob("*") if path.is_file()):
        if not is_current_source(path):
            continue
        for line_number, line in enumerate(
            path.read_text(encoding="utf-8").splitlines(), start=1
        ):
            for match in DOCUMENT_PATH.finditer(line):
                target = normalize_target(match.group(0))
                if not target:
                    continue
                resolved = (ROOT / target).resolve()
                if not resolved.exists():
                    errors.append(
                        f"{path.relative_to(ROOT)}:{line_number}: missing path {target}"
                    )
    return errors


def main() -> None:
    errors = check_markdown_links() + check_document_paths()
    if errors:
        for error in errors:
            print(error)
        raise SystemExit(1)


if __name__ == "__main__":
    main()
