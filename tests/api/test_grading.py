"""R07、R08 真实接口。需要部署 MySQL、Redis 和 RabbitMQ 并启动判分消费者。"""
import time
import unittest
from concurrent.futures import ThreadPoolExecutor
from exams import stamp, wait_until, plan, publish
from school import school, question, add_question
from test_papers import publish_paper
from test_attempts import change, submit


def status(t, course, exam_id, expected, timeout=45):
    until = time.monotonic()+timeout
    row = None
    while time.monotonic() < until:
        exams = t.get("/grading?courseId="+course)["items"]
        row = next(r for r in exams if r["id"] == exam_id)
        if row["status"] in expected and row["manual"]+row["graded"] == row["attempts"]:
            return row
        time.sleep(.5)
    raise AssertionError(("等待收卷或判分超时", expected, row))


def answer_exam(s, eid, replies, next_attempt=False):
    data = dict(next=True, expectedCount=1) if next_attempt else {}
    attempt = s.post("/exams/"+eid+"/attempts", data)
    url = "/attempts/"+attempt["id"]
    changes = []
    for item in s.get(url)["items"]:
        answer = replies.get(item["kind"])
        if answer is None:
            continue
        if item["options"]:
            picks = [o["id"] for o in item["options"] if o["content"] in answer]
            changes.append(change(item, picks=picks))
        else:
            changes.append(change(item, text=answer))
    submit(s, url, changes)
    return attempt["id"]


class GradingTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin, cls.t, cls.course, cls.bank, cls.room, students = school("grading", 3)
        cls.one, cls.two, cls.absent = [s for _, s in students]
        cls.other = cls.admin.create_user("TEACHER", "gradeOther")[1]
        cls.single = add_question(cls.t, question(cls.bank, "SINGLE", 20))
        multi = add_question(cls.t, {**question(cls.bank, "MULTIPLE", 40), "partialCredit": True})
        short = add_question(cls.t, question(cls.bank, "SHORT", 10))
        cls.mixed = publish_paper(cls.t, cls.course, (cls.single,20), (multi,40), (short,40))
        cls.auto = publish_paper(cls.t, cls.course, (cls.single,20))

    def start(self, paper, **options):
        data = plan(self.course, paper, self.room, startsAt=stamp(1.5), endsAt=stamp(7), **options)
        eid = publish(self.t, data)["id"]
        wait_until(data["startsAt"])
        return eid, data

    def test_manual_and_score_disclosure(self):
        eid, data = self.start(self.mixed,passScore=60)
        path = "/grading/exams/"+eid
        release = "/exams/"+eid+"/publish-scores"
        first = answer_exam(self.one,eid,{"SINGLE":["甲"],"MULTIPLE":["甲"],"SHORT":"学生原文"})
        second = answer_exam(self.two,eid,{"MULTIPLE":["甲","乙"]})
        self.t.post(release,expect=409)
        self.one.get("/scores/"+first,expect=404)
        self.one.get(path+"/questions",expect=403)
        self.other.get(path+"/questions",expect=404)
        wait_until(data["endsAt"])
        overview = status(self.t,self.course,eid,{"GRADING"})
        self.assertEqual((2,1),(overview["manual"],overview["absent"]))
        self.assertEqual("GRADING_INCOMPLETE",self.t.post(release,expect=409)["code"])
        people = self.t.get(path+"/attempts?onlyPending=true")
        self.assertEqual(2,people["total"])
        qs = self.t.get(path+"/questions")
        short = next(q for q in qs if q["kind"] == "SHORT")
        by_question = self.t.get(path+"/items?paperQuestionId="+short["id"])["items"]
        self.assertEqual(2,len(by_question))
        for attempt, points in [(first,40),(second,10)]:
            by_person = self.t.get(path+"/items?attemptId="+attempt)["items"]
            self.assertEqual(3,len(by_person))
            row = next(r for r in by_question if r["attemptId"] == attempt)
            self.assertEqual(40,row["points"])
            self.assertEqual(10,row["originalPoints"])
            self.assertEqual("学生原文" if attempt == first else "",row["freeText"])
            self.assertTrue(row["rubric"])
            post = "/grading/"+row["itemId"]
            body = dict(score=points,version=row["version"],commentText="已核对")
            self.one.post(post,body,expect=403)
            self.other.post(post,body,expect=404)
            for bad in [-1,40.01,1.235]:
                self.t.post(post,{**body,"score":bad},expect=400)
            self.t.post(post,body)
            self.t.post(post,body,expect=409)
        status(self.t,self.course,eid,{"READY"})
        self.t.post(release)
        self.t.post(release,expect=409)
        for person, attempt, total in [(self.one,first,80),(self.two,second,50)]:
            scores = person.get("/scores?examId="+eid+"&courseId="+self.course)
            self.assertEqual([attempt], [r["id"] for r in scores["items"]])
            self.assertEqual(0, person.get("/scores?examId="+eid+"&courseId=0")["total"])
            current = person.get("/scores/"+attempt)
            self.assertEqual(total,current["total"])
            self.assertFalse(current["answersVisible"])
            self.assertNotIn("items",current)
        self.one.get("/scores/"+second,expect=404)
        self.absent.get("/scores/"+first,expect=404)
        self.admin.get("/scores/"+first,expect=403)
        item = next(r for r in by_question if r["attemptId"] == second)["itemId"]
        post = "/grading/"+item
        body = dict(score=20, version=2, reason="复核关键步骤")
        self.t.post(post,body,expect=409)
        impact = self.t.post(post+"/preview",body)
        self.assertEqual((50,60,True),(impact["before"],impact["after"],impact["passChanged"]))
        self.t.post(post,{**body,"score":15,"previewHash":impact["previewHash"]},expect=409)
        self.t.post(post,{**body,"previewHash":impact["previewHash"]})
        self.assertEqual(60,self.two.get("/scores/"+second)["total"])
        hist = self.t.get(path+"/history/"+item)
        self.assertEqual((2,10,20),(len(hist),hist[0]["oldScore"],hist[0]["newScore"]))

    def test_correct_key_and_regrade(self):
        eid, data = self.start(self.auto,passScore=10,answersAt=stamp(8),maxAttempts=2,selection="HIGHEST")
        first = answer_exam(self.one,eid,{"SINGLE":["甲"]})
        second = answer_exam(self.one,eid,{"SINGLE":["乙"]},True)
        wait_until(data["endsAt"])
        status(self.t,self.course,eid,{"READY"})
        release = "/exams/"+eid+"/publish-scores"
        self.t.post(release)
        wait_until(data["answersAt"])
        before = self.one.get("/scores/"+first)
        self.assertTrue(before["finalResult"])
        self.assertEqual(["A"],before["items"][0]["correct"])
        item = before["items"][0]
        endpoint = "/grading/exams/"+eid+"/corrections/"+item["paperQuestionId"]
        body = dict(correct=["B"],partialCredit=False,reason="标准答案复核")
        self.t.post(endpoint+"/preview",{**body,"correct":["Z"]},expect=400)
        self.t.post(endpoint,body,expect=409)
        preview = self.t.post(endpoint+"/preview",body)
        self.assertEqual((1,1,2),(preview["raised"],preview["lowered"],preview["passChanged"]))
        self.other.post(endpoint,body,expect=404)
        self.one.post(endpoint,body,expect=403)
        def confirm(_):
            try:
                self.t.post(endpoint,{**body,"previewHash":preview["previewHash"]})
                return True
            except AssertionError as err:
                self.assertIn(err.args[0][2],(400,409))
                return False
        with ThreadPoolExecutor(2) as pool:
            self.assertEqual(1,sum(pool.map(confirm,range(2))))
        self.assertEqual(0,self.one.get("/scores/"+first)["total"])
        after = self.one.get("/scores/"+second)
        self.assertEqual(20,after["total"])
        self.assertTrue(after["finalResult"])
        self.assertEqual(["B"],after["items"][0]["correct"])
        self.assertEqual(["A"],self.t.get("/questions/"+self.single["id"])["correct"])
        self.t.post("/exams/"+eid+"/archive",dict(resultsVersion=after["resultsVersion"]))
        self.t.post(endpoint+"/preview",{**body,"correct":["A"]},expect=409)
        self.assertEqual(after["total"],self.one.get("/scores/"+second)["total"])
        # 相同题版用于另一场未开放考试时，不从旧成绩绕过保密规则。
        other_exam = publish(self.t, plan(self.course,self.auto,self.room))
        restricted = self.one.get("/scores/"+second)
        self.assertTrue(restricted["restricted"])
        self.assertNotIn("items",restricted)
        self.t.post("/exams/"+other_exam["id"]+"/cancel",dict(policyVersion=2,reason="跨场保密回归"))
        self.assertIn("items",self.one.get("/scores/"+second))

    def test_last_and_delay(self):
        eid,data = self.start(self.auto,passScore=10,scoresAt=stamp(86400),maxAttempts=2,selection="LAST")
        first = answer_exam(self.one,eid,{"SINGLE":["甲"]})
        answer_exam(self.one,eid,{},True)
        wait_until(data["endsAt"])
        status(self.t,self.course,eid,{"READY"})
        self.t.post("/exams/"+eid+"/publish-scores")
        self.one.get("/scores/"+first,expect=404)
        self.assertFalse(any(row["examId"] == eid for row in self.one.get("/scores")["items"]))


if __name__ == "__main__":
    unittest.main()
