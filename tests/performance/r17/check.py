"""用 Python 标准库独立复核 ComparisonTest 的固定实验，参数为 CSV 目录。"""
import csv
import statistics
import sys
from collections import Counter
from pathlib import Path


def check_paper(row, percentile):
    ids = [int(value) - 1000 for value in row["version_ids"].split()]
    assert len(ids) == len(set(ids)) == 42 and 1 in ids and 2 not in ids
    assert Counter((i - 1) // 66 for i in ids) == {0: 20, 1: 10, 2: 10, 3: 2}
    levels = [sum((i - 1) % 66 // 22 == level for i in ids) for level in range(3)]
    hard = row["scenario"] == "hard"
    if hard:
        assert levels == [13, 21, 8]
    scores = [0.0] * 4
    quota = 0
    for i in ids:
        score = [2, 3, 1, 10][(i - 1) // 66]
        tags = [[0, 1], [0], [1], [1], [2], [3]][i % 6]
        if 0 in tags:
            quota += score
        for tag in tags:
            scores[tag] += score / len(tags)
    assert quota >= 20
    losses = {
        "difficulty": 0 if hard else sum(abs(n/42 - p) for n, p in zip(levels, [.3, .5, .2]))/2,
        "coverage": scores[:3].count(0)/3,
        "distribution": sum(abs(s/100 - p) for s, p in zip(scores, [.5, .3, .2, 0]))/2,
        "exposure": statistics.mean(percentile[i % 9] for i in ids),
        "overlap": len(set(ids) & set(range(5, 211, 5)))/42,
    }
    weights = [0 if hard else 45, 25, 15, 10, 5]
    losses["loss"] = sum(w*x for w, x in zip(weights, losses.values())) / sum(weights)
    for key, expected in losses.items():
        assert abs(float(row[key]) - expected) < 1e-10, (key, expected, row)


def main(directory):
    exposures = [i % 9 for i in range(1, 265) if i != 2]
    percentile = {
        value: (sum(y < value for y in exposures) + (exposures.count(value) - 1)/2) / 262
        for value in range(9)
    }
    with (directory / "r17-trials.csv").open(encoding="utf-8", newline="") as source:
        rows = list(csv.DictReader(source))
    assert len(rows) == len({(r["scenario"], r["seed"], r["algorithm"]) for r in rows}) == 300
    valid = 0
    for row in rows:
        if row["valid"] == "false":
            assert not row["version_ids"] and not row["loss"]
            continue
        assert row["valid"] == "true" and row["scenario"] in {"soft", "hard", "limited"}
        check_paper(row, percentile)
        valid += 1
    print(f"已复核 {len(rows)} 条明细，其中合法卷 {valid} 份。")


if __name__ == "__main__":
    if not __debug__:
        raise RuntimeError("复核时请启用 Python 断言")
    main(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).parent)
