"""从两份去标识的 CSV 离线比较建议与独立盲评。无数据库权限，只输出分组汇总。"""
import argparse
import csv
import json
import re
from collections import defaultdict
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

PREDICTIONS = ('sample_id', 'kind', 'full_score', 'suggested_score', 'other_points', 'pass_score', 'signed_score')
LABELS = ('sample_id', 'gold_score', 'source', 'ai_visible')


def records(stream, fields):
    reader = csv.DictReader(stream, strict=True)
    if reader.fieldnames != list(fields):
        raise ValueError('表头必须依次为 ' + ','.join(fields))
    result = {}
    for line, row in enumerate(reader, 2):
        if None in row or None in row.values():
            raise ValueError(f'第 {line} 行列数不符')
        key = row['sample_id']
        if not re.fullmatch(r'[a-zA-Z0-9_-]{1,80}', key) or key in result:
            raise ValueError(f'第 {line} 行样本编号为空、不合法或重复')
        result[key] = row
    if not result:
        raise ValueError('无可比较样本')
    return result


def points(row, name, maximum=None):
    if not re.fullmatch(r'[0-9]{1,9}(?:\.[0-9]{1,2})?', row[name]):
        raise ValueError(f'{name} 应为非负分数，最多两位小数')
    value = Decimal(row[name])
    if maximum is not None and value > maximum:
        raise ValueError(f'{name} 超出满分')
    return value


def ratio(numerator, denominator):
    if not denominator:
        return None
    return float((Decimal(numerator) / denominator).quantize(Decimal('0.0001'), rounding=ROUND_HALF_UP))


def evaluate(predictions, labels):
    samples = records(predictions, PREDICTIONS)
    gold = records(labels, LABELS)
    if samples.keys() != gold.keys():
        raise ValueError('两份文件的样本必须一一匹配，不能静默丢弃样本')
    groups = defaultdict(list)
    for key, row in samples.items():
        independent = gold[key]
        if independent['source'] not in {'BLIND', 'ARBITRATED'} or independent['ai_visible'] != 'NO':
            raise ValueError('金标准必须来自未见 AI 建议的独立盲评或双评仲裁')
        kind = row['kind']
        full = points(row, 'full_score')
        if kind not in {'SHORT', 'FILL', 'SINGLE', 'MULTIPLE', 'TRUE_FALSE'} or full <= 0:
            raise ValueError('不支持的题型或满分')
        suggestion = points(row, 'suggested_score', full)
        actual = points(independent, 'gold_score', full)
        rest = points(row, 'other_points')
        passing = points(row, 'pass_score')
        signed = points(row, 'signed_score', full) if row['signed_score'] else None
        groups[kind, full].append((suggestion - actual, rest + suggestion >= passing, rest + actual >= passing,
                                   None if signed is None else signed != suggestion))
    report = []
    for (kind, full), rows in sorted(groups.items()):
        n = len(rows)
        modified = [changed for _, _, _, changed in rows if changed is not None]
        report.append(dict(kind=kind, full_score=float(full), samples=n,
                           mae=ratio(sum(abs(d) for d, *_ in rows), n), bias=ratio(sum(d for d, *_ in rows), n),
                           false_pass=sum(a and not b for _, a, b, _ in rows),
                           false_fail=sum(b and not a for _, a, b, _ in rows),
                           signed=len(modified), changed=sum(modified),
                           modification_rate=ratio(sum(modified), len(modified))))
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('predictions', type=Path, help=','.join(PREDICTIONS))
    parser.add_argument('labels', type=Path, help=','.join(LABELS))
    args = parser.parse_args()
    try:
        with args.predictions.open(encoding='utf-8-sig', newline='') as samples, \
                args.labels.open(encoding='utf-8-sig', newline='') as gold:
            print(json.dumps(evaluate(samples, gold), ensure_ascii=False, indent=2))
    except (OSError, ValueError, csv.Error) as e:
        parser.error(str(e))


if __name__ == '__main__':
    main()
