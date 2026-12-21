import unittest
from concurrent.futures import ThreadPoolExecutor
from exams import example,stamp,plan,publish
from client import PREFIX


class ExamTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin,cls.t,cls.course,cls.bank,cls.room,cls.students,cls.p = example("exam",2)
        cls.other = cls.admin.create_user("TEACHER","examOther")[1]
        cls.body = plan(cls.course,cls.p,cls.room)

    def test_constraints(self):
        for patch in [dict(maxAttempts=2),dict(maxAttempts=0),dict(minutes=0),dict(passScore=9),
                      dict(answersAt=stamp(1)),dict(scoresAt=stamp(12000),answersAt=stamp(7000)),
                      dict(lateMinutes=-1),dict(minSubmitMinutes=90),dict(switchPolicy="FORCE"),
                      dict(classIds=[]),dict(classIds=[self.room,self.room]),dict(endsAt=stamp(1))]:
            with self.subTest(patch=patch):
                self.t.post("/exams",{**self.body,**patch},expect=400)
        self.other.post("/exams",self.body,expect=404)
        self.students[0][1].post("/exams",self.body,expect=403)
        row=self.t.post("/exams",{**self.body,"startsAt":stamp(-100)})
        self.t.post("/exams/"+row["id"]+"/publish",{"policyVersion":1},expect=409)

    def test_draft_edit_and_publish_race(self):
        row=self.t.post("/exams",self.body)
        url="/exams/"+row["id"]
        self.students[0][1].get(url,expect=404)
        self.other.get(url,expect=404)
        self.t.put(url,{**self.body,"policyVersion":1,"maxAttempts":2,"selection":"LAST"})
        self.t.put(url,{**self.body,"policyVersion":1},expect=409)
        def publish_once(i):
            try:
                self.t.post(url+"/publish",{"policyVersion":2})
                return True
            except AssertionError as e:
                self.assertEqual(409,e.args[0][2])
                return False
        with ThreadPoolExecutor(2) as pool:
            self.assertEqual(1,sum(pool.map(publish_once,range(2))))
        self.t.put(url,{**self.body,"policyVersion":3},expect=409)
        s=self.students[0][1]
        result=s.get(url)
        self.assertEqual("SCHEDULED",result["status"])
        self.assertEqual("LAST",result["selection"])
        self.assertNotIn("paperVersionId",result)
        self.assertTrue(any(item["id"]==row["id"] for item in s.get("/exams")["items"]))
        s.get(url+"/candidates",expect=403)

    def test_snapshot_and_cancellation(self):
        other=self.t.post("/classes",{"name":"二班","courseId":self.course})["id"]
        self.t.post("/classes/"+other+"/members",{"accounts":[PREFIX+"exam0"]})
        self.t.post("/courses/"+self.course+"/publish",{"classIds":[other],"version":self.t.get("/courses/"+self.course)["version"]})
        row=publish(self.t,{**self.body,"classIds":[self.room,other]})
        url="/exams/"+row["id"]
        self.assertEqual(2,row["candidateCount"])
        self.t.post("/classes/"+other+"/members",{"accounts":[PREFIX+"exam0"],"remove":True})
        later=self.admin.create_user("STUDENT","later")[1]
        self.t.post("/classes/"+other+"/members",{"accounts":[PREFIX+"later"]})
        later.get(url,expect=404)
        frozen=self.t.get(url+"/candidates?q="+PREFIX+"exam0")["items"][0]
        self.assertIn("二班",frozen["classes"])
        self.assertIn("一班",frozen["classes"])
        c=url+"/candidates/"+frozen["id"]
        s=self.students[0][1]
        self.t.put(c,dict(version=1,enabled=False,reason="核对名单"))
        s.get(url,expect=404)
        self.t.put(c,dict(version=1,enabled=True,reason="恢复"),expect=409)
        self.t.put(c,dict(version=2,enabled=True,reason="恢复"))
        self.assertEqual("SCHEDULED",s.get(url)["status"])
        self.t.post(url+"/cancel",dict(policyVersion=2,reason="过期操作"),expect=409)
        self.t.post(url+"/cancel",dict(policyVersion=4,reason="场次调整"))
        self.assertEqual("CANCELLED",s.get(url)["status"])
        self.assertTrue(any("场次调整" in r["content"] for r in s.get("/notifications")["items"]))


if __name__ == "__main__":
    unittest.main()
