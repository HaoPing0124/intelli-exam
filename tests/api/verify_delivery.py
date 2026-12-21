"""仅在本机独立验收库重投本脚本生成的合成事件，禁止连接生产库。"""
import os
import subprocess
import time
from client import BASE
from exams import example, plan, publish, stamp, wait_until
from test_attempts import submit, change


def sql(query):
    if not BASE.startswith('http://127.0.0.1:18085/'):
        raise ValueError("只可用于项目本机隔离实例")
    args=['mysql','--defaults-file='+os.environ['IE_TEST_MYSQL_INI'],'-h127.0.0.1','-P13385','--protocol=TCP',
          '-BN','intelliexam','-e',query]
    return subprocess.check_output(args, text=True, timeout=8).strip()


def verify():
    admin,t,c,_,room,users,p=example("durable",1,("SINGLE","MULTIPLE","TRUE_FALSE"))
    s=users[0][1]
    data=plan(c,p,room,startsAt=stamp(1.2),endsAt=stamp(50))
    url="/exams/"+publish(t,data)["id"]+"/attempts"
    wait_until(data["startsAt"])
    aid=int(s.post(url)["id"])
    path="/attempts/"+str(aid)
    changes=[]
    for q in s.get(path)["items"]:
        expected=["甲","乙"] if q["kind"]=="MULTIPLE" else ["正确","甲"]
        changes.append(change(q,picks=[o["id"] for o in q["options"] if o["content"] in expected]))
    receipt=submit(s,path,changes)
    assert receipt["answeredCount"]==3
    assert receipt==submit(s,path)
    guard=f"aggregate_id={aid} and topic in ('attempt.submitted.v1','grade.completed.v1')"
    def settled(tries):
        for _ in range(80):
            done=sql(f"select count(*) from outbox_event where {guard} and status='SENT' and tries>={tries}")
            processed=sql(f"select count(*) from processed_event where aggregate_id={aid} and consumer in ('ie.grade','ie.stats')")
            if done=='2' and processed=='2':
                return
            time.sleep(.25)
        raise AssertionError((done,processed))
    settled(1)
    # 模拟已成功消费但投递方丢失发送确认。只触碰本次验收的两条事件。
    sql(f"update outbox_event set status='PENDING',next_at=utc_timestamp(3) where {guard} and status='SENT'")
    settled(2)
    time.sleep(.7)
    assert sql(f"select count(*) from exam_score_history where attempt_id={aid}")=="1"
    assert sql(f"select total from exam_score where attempt_id={aid}")=="6.00"
    assert sql(f"select count(*) from grading_record where attempt_id={aid}")=="3"
    assert sql(f"select count(*) from submission_receipt where attempt_id={aid}")=="1"
    s.get("/operations/events",expect=403)
    t.get("/operations/events",expect=403)
    summary=admin.get("/operations/events?status=SENT")
    assert summary["events"]["total"]>=2
    event=sql(f"select event_id from outbox_event where aggregate_id={aid} and topic='attempt.submitted.v1'")
    admin.post("/operations/events/"+event+"/replay",dict(reason="已消费不可重放"),expect=409)
    print("attempt", aid, "two topics delivered twice, 1 receipt, 3 item grades, 1 score = 6.00")


if __name__=="__main__":
    verify()
