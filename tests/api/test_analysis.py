"""R08/R09 联调。真实判分、成绩发布、Excel 回读、错题隔离与重练对账。"""
import io
import secrets
import unittest
from concurrent.futures import ThreadPoolExecutor
from openpyxl import load_workbook
from exams import stamp, wait_until, plan, publish
from school import school, question, add_question
from test_papers import publish_paper
from test_attempts import change, submit
from test_grading import status


def respond(student, exam_id, correct):
    attempt = student.post("/exams/"+exam_id+"/attempts")
    url = "/attempts/"+attempt["id"]
    edits = []
    for item in student.get(url)["items"]:
        if item["points"] in correct:
            token = next(o["id"] for o in item["options"] if o["content"] == "甲")
            edits.append(change(item, picks=[token]))
    submit(student, url, edits)
    return attempt["id"]


class AnalysisTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        admin, t, course, bank, room, students = school("analysis", 3)
        cls.admin, cls.t, cls.course = admin, t, course
        cls.one, cls.two, cls.absent = [s for _, s in students]
        cls.other = admin.create_user("TEACHER", "statsOther")[1]
        pts = [t.post("/knowledge-points", dict(courseId=course, name=label))["id"] for label in ("线程", "调度")]
        cls.pts = pts
        def paper(lines):
            return publish_paper(t, course, *[(add_question(t, {**question(bank, "SINGLE", n, f"合成测验 {n}"),
                                                                  "pointIds": tags}), n) for n,tags in lines])
        scored = paper([(50,pts),(30,pts),(20,pts[1:])])
        protected = paper([(10,pts)])
        empty = paper([(5,pts)])
        start, end = stamp(3), stamp(11)
        def exam(p, **kw):
            return publish(t,plan(course,p,room,startsAt=start,endsAt=end,**kw))["id"]
        cls.main = exam(scored,answersAt=end,passScore=60,title="分布核对")
        cls.hidden = exam(protected,title="暂不公开答案")
        cls.empty = exam(empty,title="全员缺考")
        wait_until(start)
        cls.attempt = respond(cls.one,cls.main,[50,30])
        cls.attempt2 = respond(cls.two,cls.main,[50])
        respond(cls.one,cls.hidden,[])
        wait_until(end)
        for eid in [cls.main,cls.hidden,cls.empty]:
            status(t,course,eid,{"READY"})
        cls.before_publish = cls.one.get("/statistics/mine")
        for eid in [cls.main,cls.hidden,cls.empty]:
            t.post("/exams/"+eid+"/publish-scores")

    def test_statistics(self):
        url = "/statistics?examId="+self.main
        data = self.t.get(url)
        s = data["summary"]
        self.assertEqual((3,2,1,0),tuple(s[k] for k in ["eligible","participants","absent","pending"]))
        self.assertEqual((80,50,65,65,15,50),tuple(s[k] for k in ["maximum","minimum","mean","median","standardDeviation","passRate"]))
        self.assertEqual([1,0,0,1,0],s["distribution"])
        self.assertEqual(1,data["groupSize"])
        self.assertEqual(65,data["kinds"][0]["rate"])
        self.assertEqual({"线程":81.25,"调度":65},{q["label"]:q["rate"] for q in data["knowledge"]})
        self.assertEqual([100,50,0],[q["fullRate"] for q in data["items"]])
        self.assertEqual([0,1,0],[q["discrimination"] for q in data["items"]])
        self.assertEqual(65,data["classrooms"][0]["summary"]["mean"])
        self.assertEqual(data,self.t.get(url))
        for path in [url,"/statistics/roster?examId="+self.main,"/scores/export?examId="+self.main]:
            self.other.get(path,expect=404)
            self.admin.get(path,expect=403)
            self.one.get(path,expect=403)
        roster = self.t.get("/statistics/roster?examId="+self.main)
        self.assertEqual(3,roster["total"])

    def test_empty_export_and_trends(self):
        empty = self.t.get("/statistics?examId="+self.empty)["summary"]
        self.assertEqual(3,empty["absent"])
        self.assertIsNone(empty["mean"])
        self.assertIsNone(empty["passRate"])
        xlsx = self.t.get("/scores/export?examId="+self.main,raw=True)
        rows = list(load_workbook(io.BytesIO(xlsx)).active.values)
        self.assertEqual(4,len(rows))
        self.assertEqual({"及格","未及格","缺考"},{r[9] for r in rows[1:]})
        self.assertEqual(0,self.before_publish["total"])
        self.assertEqual(0,self.absent.get("/statistics/mine")["total"])
        trends = self.one.get("/statistics/mine?courseId="+self.course)["items"]
        self.assertEqual({self.main:80,self.hidden:0},{r["id"]:r["total"] for r in trends})
        self.assertTrue(all("correct" not in r for r in trends))

    def test_wrong_filters_and_release(self):
        filters = self.one.get("/wrong-questions/filters")
        self.assertEqual(1,filters["total"])
        self.assertEqual(2,self.two.get("/wrong-questions")["total"])
        self.assertEqual(0,self.absent.get("/wrong-questions")["total"])
        self.assertEqual(0,self.one.get("/wrong-questions?pointId="+self.pts[0])["total"])
        url = f"/wrong-questions?courseId={self.course}&pointId={self.pts[1]}"
        found = self.one.get(url)["items"]
        self.assertEqual([self.main],[x["examId"] for x in found])
        self.assertNotIn("correct",found[0])
        self.assertNotEqual(self.hidden,found[0]["examId"])
        self.t.get("/wrong-questions",expect=403)
        self.two.get("/wrong-questions/"+found[0]["id"],expect=404)
        self.absent.get("/wrong-questions/"+found[0]["id"]+"/explanation",expect=404)

    def test_practice_isolated_and_idempotent(self):
        q = self.two.get("/wrong-questions")["items"][0]
        path = "/wrong-questions/"+q["id"]
        detail = self.two.get(path)
        self.assertEqual(4,len(detail["options"]))
        self.assertNotEqual(q["id"],self.two.get(path+"/variant")["id"])
        self.assertEqual(["A"],self.two.get(path+"/explanation")["correct"])
        revision = dict(version=q["version"],mastered=False,note="注意线程调度")
        self.two.put(path,revision)
        self.two.put(path,revision,expect=409)
        self.one.put(path,revision,expect=404)
        base = dict(itemId=q["itemId"],resultsVersion=q["resultsVersion"],requestKey=secrets.token_hex(16))
        saved = {**base,"selectedOptionIds":["A"]}
        self.absent.post(path+"/practice",saved,expect=404)
        self.two.post(path+"/practice",{**base,"selectedOptionIds":["Z"]},expect=400)
        with ThreadPoolExecutor(2) as pool:
            responses = list(pool.map(lambda _:self.two.post(path+"/practice",saved),range(2)))
        self.assertEqual(responses[0]["id"],responses[1]["id"])
        self.assertEqual(q["points"],responses[0]["score"])
        self.two.post(path+"/practice",{**base,"selectedOptionIds":["C"]},expect=409)
        latest = self.two.get(path)
        self.assertEqual(1,len(latest["history"]))
        self.assertEqual("注意线程调度",latest["note"])
        self.assertEqual(1,latest["reviewStage"])
        self.two.put(path,dict(version=latest["version"],mastered=True,note=latest["note"]))
        self.assertEqual(1,self.two.get("/wrong-questions?state=MASTERED")["total"])
        self.assertEqual(50,self.two.get("/statistics/mine")["items"][0]["total"])
        self.assertEqual(65,self.t.get("/statistics?examId="+self.main)["summary"]["mean"])


if __name__ == "__main__":
    unittest.main()
