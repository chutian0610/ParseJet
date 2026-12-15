#!/usr/bin/env python3

from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / "docs" / "benchmarks" / "corpus" / "select-v1"
ITEMS = 10_000


def long_list_sql() -> str:
    return "SELECT " + ", ".join(f"column_{index}" for index in range(1, ITEMS + 1)) + " FROM wide_table"


def main() -> None:
    TARGET.mkdir(parents=True, exist_ok=True)
    (TARGET / "11-long-list-select.sql").write_text(long_list_sql() + "\n", encoding="utf-8")
    (TARGET / "12-long-list-select.sql").write_text(long_list_sql() + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
