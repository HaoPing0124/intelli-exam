"""只读检查本地 Compose 合成考试。输出聚合计数，禁止回显卷面或个人答案。"""
import argparse
import json
from pathlib import Path
import subprocess

SQL = """
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;
SELECT version,success FROM flyway_schema_history ORDER BY installed_rank;
SELECT 'receipts',COUNT(*) FROM submission_receipt;
SELECT 'scores',COUNT(*) FROM exam_score;
SELECT 'manual',COUNT(*) FROM exam_attempt WHERE status='MANUAL';
SELECT 'ungraded',COUNT(*) FROM exam_attempt WHERE status='SUBMITTED';
SELECT 'dead',COUNT(*) FROM outbox_event WHERE status='DEAD';
SELECT 'receiptMismatch',COUNT(*) FROM exam_attempt a LEFT JOIN submission_receipt r ON a.id=r.attempt_id
 WHERE (a.status<>'IN_PROGRESS')<>(r.attempt_id IS NOT NULL) OR r.answered_count<>a.answered_count
 OR r.reason<>a.reason OR r.submitted_at<>a.submitted_at;
SELECT 'missingSubmissionEvent',COUNT(*) FROM submission_receipt r LEFT JOIN outbox_event o
 ON o.aggregate_id=r.attempt_id AND o.topic='attempt.submitted.v1' WHERE o.event_id IS NULL;
SELECT 'scoreMismatch',COUNT(*) FROM exam_attempt a LEFT JOIN exam_score s ON a.id=s.attempt_id
 LEFT JOIN (SELECT attempt_id,SUM(score) total,COUNT(*)-COUNT(score) pending FROM grading_record GROUP BY attempt_id) g
 ON g.attempt_id=a.id WHERE (a.status='GRADED')<>(s.attempt_id IS NOT NULL)
 OR (s.attempt_id IS NOT NULL AND (g.total IS NULL OR g.pending<>0 OR s.total<>g.total));
COMMIT;
"""


def run(service, *args):
    return subprocess.check_output(['docker', 'compose', '--env-file', '.env.dev', '-f', 'deploy/infra.yaml',
                                    '-f', 'deploy/local.yaml', 'exec', '-T', service, *args], text=True)


def check_cache():
    keys = set(run('redis', 'redis-cli', '--raw', '--scan', '--pattern', 'ie:v2:paper:*:student:*').splitlines())
    if not keys:
        raise SystemExit('没有学生卷缓存，请先打开两级缓存并执行入场测试')
    checked = 0
    for key in keys:
        raw = run('redis', 'redis-cli', '--raw', 'GET', key)
        if not raw.strip():
            continue
        sheet = json.loads(raw)
        if (set(sheet) != {'versionId', 'items'} or not sheet['items']
                or str(sheet['versionId']) != key.split(':')[3]):
            raise SystemExit('卷面元数据不符合白名单')
        for item in sheet['items']:
            if set(item) != {'id', 'sectionId', 'sectionTitle', 'kind', 'stem', 'points', 'options', 'fileIds'}:
                raise SystemExit('卷题不符合字段白名单')
            if not all(isinstance(choice, str) for choice in item['options']):
                raise SystemExit('选项不应携带原始 ID 或其他标记')
        if int(run('redis', 'redis-cli', '--raw', 'TTL', key)) == -1:
            raise SystemExit('发现无过期时间的卷面缓存')
        checked += 1
    if not checked:
        raise SystemExit('检查期间卷面全部过期，请重新入场')
    print('通过白名单检查的卷面数', checked)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--cache', action='store_true')
    args = parser.parse_args()
    if 'IE_ISOLATED_TEST=true' not in Path('.env.dev').read_text().splitlines():
        raise SystemExit('只允许在本地隔离的开发环境运行')
    result = run('db', 'sh', '-ec', 'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql -N -B -u "$MYSQL_USER" "$MYSQL_DATABASE" -e "$1"', 'sh', SQL)
    rows = dict(line.split('\t') for line in result.splitlines())
    print(json.dumps(rows, ensure_ascii=False))
    if any(rows[key] != '0' for key in ['ungraded', 'dead', 'receiptMismatch', 'missingSubmissionEvent', 'scoreMismatch']):
        raise SystemExit('发现待核对记录，请检查未完成的消息或评分')
    if any(rows[k] != '1' for k in rows if k.isnumeric()):
        raise SystemExit('迁移状态异常')
    if not int(rows['receipts']) or not int(rows['scores']):
        raise SystemExit('尚无可核对的回执或成绩')
    if args.cache:
        check_cache()
