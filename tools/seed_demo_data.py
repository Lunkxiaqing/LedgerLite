#!/usr/bin/env python3
"""Seed a connected debug emulator with deterministic demo ledger data.

This is a TEST/SCREENSHOT helper, not part of the Android app. It pulls the
already-created debug database (so Room's schema/identity hash stay intact),
replaces only ledger rows, and pushes the SQLite copy back. The app itself never
writes through adb and never ships this script.

Usage:
    python tools/seed_demo_data.py
    ADB=/path/to/adb LEDGER_PACKAGE=com.ledgerlite.app python tools/seed_demo_data.py
"""

from __future__ import annotations

import json
import os
import pathlib
import sqlite3
import subprocess
import sys
import tempfile
from collections import defaultdict
from datetime import datetime
from zoneinfo import ZoneInfo

ADB = os.environ.get("ADB", "adb")
PACKAGE = os.environ.get("LEDGER_PACKAGE", "com.ledgerlite.app")
TZ = ZoneInfo(os.environ.get("LEDGER_TZ", "Asia/Shanghai"))


def adb(*args: str, check: bool = True) -> subprocess.CompletedProcess[bytes]:
    process = subprocess.run([ADB, *args], capture_output=True)
    if check and process.returncode != 0:
        raise RuntimeError(
            f"adb {' '.join(args)} failed: {process.stderr.decode('utf-8', 'ignore')}"
        )
    return process


def day_ms(year: int, month: int, day: int, hour: int, minute: int) -> int:
    return int(datetime(year, month, day, hour, minute, tzinfo=TZ).timestamp() * 1000)


CATEGORY_SPECS = [
    ("饮食", False, ["早饭", "午饭", "晚饭", "外卖", "零食", "其他"]),
    ("生活", False, ["日用品", "交通", "房租", "其他"]),
    ("娱乐", False, ["电影", "游戏", "其他"]),
    ("数码", False, ["耳机", "数据线", "其他"]),
    ("学习", True, ["书籍", "课程", "其他"]),
]

# (month, day, hour, minute, category, item, amount cents, note)
TRANSACTIONS = [
    (12, 1, 12, 10, "饮食", "午饭", 3200, "公司楼下快餐"),
    (12, 2, 19, 35, "饮食", "外卖", 4850, "加班晚餐"),
    (12, 3, 8, 20, "生活", "交通", 600, "地铁"),
    (12, 4, 20, 15, "娱乐", "电影", 6800, "周末场"),
    (12, 5, 8, 5, "饮食", "早饭", 1200, "豆浆油条"),
    (12, 6, 16, 42, "生活", "日用品", 5690, "抽纸和洗衣液"),
    (12, 6, 21, 0, "学习", "课程", 9900, "在线课程"),
    (12, 7, 15, 10, "饮食", "零食", 2450, "水果"),
    (12, 8, 21, 0, "数码", "数据线", 3900, "数据线"),
    (12, 9, 18, 30, "饮食", "晚饭", 3600, "面馆"),
    (12, 10, 20, 30, "数码", "耳机", 12900, "降噪耳机"),
    (12, 11, 12, 25, "饮食", "外卖", 3800, "午饭外卖"),
    (12, 12, 9, 5, "生活", "交通", 600, "公交"),
    (12, 12, 14, 10, "饮食", "外卖", -1500, "外卖退款"),
    (12, 13, 22, 10, "娱乐", "游戏", 3000, "月卡"),
    (12, 14, 7, 50, "饮食", "早饭", 1500, "早餐"),
    (12, 15, 17, 20, "生活", "日用品", 8800, "清洁用品"),
    (12, 16, 12, 5, "饮食", "午饭", 2850, "食堂"),
    (12, 17, 19, 30, "娱乐", "电影", 4500, "电影票"),
    (12, 18, 13, 15, "数码", "其他", 2900, "充电头"),
    (12, 19, 19, 10, "饮食", "晚饭", 5200, "朋友聚餐"),
    (12, 20, 8, 0, "饮食", "早饭", 1350, "早餐"),
    (12, 20, 9, 20, "生活", "交通", 1800, "打车"),
    # Previous month for “上期对比” and “上月”.
    (11, 1, 12, 0, "饮食", "午饭", 4000, ""),
    (11, 2, 19, 0, "饮食", "外卖", 5200, ""),
    (11, 4, 8, 10, "生活", "交通", 600, ""),
    (11, 5, 20, 0, "娱乐", "电影", 4500, ""),
    (11, 7, 9, 0, "饮食", "早饭", 1200, ""),
    (11, 8, 18, 40, "饮食", "晚饭", 3800, ""),
    (11, 10, 20, 30, "数码", "耳机", 12900, ""),
    (11, 12, 12, 20, "饮食", "午饭", 2800, ""),
    (11, 14, 16, 50, "生活", "日用品", 6300, ""),
    (11, 15, 21, 0, "学习", "书籍", 5500, "考试用书"),
    (11, 17, 19, 10, "娱乐", "游戏", 3000, ""),
    (11, 19, 8, 0, "饮食", "早饭", 1200, ""),
    (11, 20, 20, 0, "生活", "房租", 180000, "十一月房租"),
    (11, 22, 12, 0, "饮食", "午饭", 3200, ""),
    (11, 24, 18, 30, "饮食", "晚饭", 4800, ""),
    (11, 26, 9, 30, "生活", "交通", 600, ""),
    (11, 28, 20, 0, "娱乐", "电影", 4500, ""),
    (11, 29, 12, 0, "饮食", "外卖", 3500, ""),
    (11, 30, 15, 0, "数码", "数据线", 3900, ""),
]


def main() -> int:
    year = int(os.environ.get("LEDGER_SEED_YEAR", "2026"))
    work = pathlib.Path(tempfile.mkdtemp(prefix="ledgerlite-seed-"))
    print(json.dumps({"workdir": str(work), "adb": ADB, "package": PACKAGE}))

    adb("shell", "am", "force-stop", PACKAGE)
    for suffix in ("", "-wal", "-shm"):
        pulled = adb(
            "exec-out", "run-as", PACKAGE, "cat", "databases/ledgerlite.db" + suffix,
            check=False,
        )
        (work / ("ledgerlite.db" + suffix)).write_bytes(pulled.stdout)

    db_path = work / "ledgerlite.db"
    if not db_path.exists() or db_path.stat().st_size == 0:
        raise RuntimeError("Could not pull databases/ledgerlite.db. Open LedgerLite once first.")

    conn = sqlite3.connect(str(db_path))
    conn.execute("PRAGMA foreign_keys=OFF")
    for table in ("transactions", "pending_entries", "items", "categories"):
        conn.execute(f"DELETE FROM {table}")
    conn.execute(
        "DELETE FROM sqlite_sequence WHERE name IN ('transactions','pending_entries','items','categories')"
    )

    category_ids: dict[str, int] = {}
    item_ids: dict[tuple[str, str], int] = {}
    now = day_ms(year, 12, 1, 0, 0)
    for order, (name, archived, item_names) in enumerate(CATEGORY_SPECS):
        category_ids[name] = conn.execute(
            "INSERT INTO categories(name, sortOrder, isArchived, createdAt) VALUES (?, ?, ?, ?)",
            (name, order, 1 if archived else 0, now),
        ).lastrowid
        for item_order, item_name in enumerate(item_names):
            fallback = item_name == "其他"
            item_ids[(name, item_name)] = conn.execute(
                """
                INSERT INTO items(categoryId, name, sortOrder, isArchived, isFallback, createdAt)
                VALUES (?, ?, ?, 0, ?, ?)
                """,
                (
                    category_ids[name],
                    item_name,
                    1000 if fallback else item_order,
                    1 if fallback else 0,
                    now,
                ),
            ).lastrowid

    for month, day, hour, minute, category, item, cents, note in TRANSACTIONS:
        occurred = day_ms(year, month, day, hour, minute)
        conn.execute(
            """
            INSERT INTO transactions(amountCents, categoryId, itemId, note, occurredAt, createdAt, pendingEntryId, isArchived)
            VALUES (?, ?, ?, ?, ?, ?, NULL, 0)
            """,
            (cents, category_ids[category], item_ids[(category, item)], note, occurred, occurred),
        )
    conn.commit()
    conn.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    conn.execute("PRAGMA journal_mode=DELETE")

    totals: dict[str, dict[str, int]] = defaultdict(lambda: {"count": 0, "totalCents": 0})
    # Classify by the seeded dates, not by the device's timezone, in this summary only.
    for month, day, *_rest, cents, _note in TRANSACTIONS:
        bucket = totals[f"{year:04d}-{month:02d}"]
        bucket["count"] += 1
        bucket["totalCents"] += cents
    summary = {
        "year": year,
        "categories": [
            {"name": name, "archived": archived, "items": item_names}
            for name, archived, item_names in CATEGORY_SPECS
        ],
        "transactionCount": len(TRANSACTIONS),
        "monthly": dict(totals),
        "positiveDecemberCents": sum(
            cents for month, _d, _h, _m, _c, _i, cents, _n in TRANSACTIONS
            if month == 12 and cents > 0
        ),
    }
    conn.close()
    (pathlib.Path(__file__).resolve().parent.parent / "docs").mkdir(exist_ok=True)
    (pathlib.Path(__file__).resolve().parent.parent / "docs" / "seed_summary.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    adb("push", str(db_path), "/data/local/tmp/ledgerlite_seed.db")
    adb(
        "shell", "run-as", PACKAGE, "cp",
        "/data/local/tmp/ledgerlite_seed.db", "databases/ledgerlite.db",
    )
    adb(
        "shell", "run-as", PACKAGE, "rm", "-f",
        "databases/ledgerlite.db-wal", "databases/ledgerlite.db-shm",
    )
    adb("shell", "rm", "-f", "/data/local/tmp/ledgerlite_seed.db")
    adb("shell", "am", "start", "-n", f"{PACKAGE}/.MainActivity")
    print(json.dumps({"seeded": len(TRANSACTIONS), "summary": summary}, ensure_ascii=True))
    return 0


if __name__ == "__main__":
    sys.exit(main())
