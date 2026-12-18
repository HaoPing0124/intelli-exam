import unittest
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from school import school, question, add_question


def manual(course, *pairs):
    items = [{"versionId": item["versionId"], "points": score} for item, score in pairs]
    return dict(title="测验", courseId=course, minutes=15, total=sum(i["points"] for i in items),
                sections=[dict(title="第一部分", items=items)])


def publish_paper(t, course, *pairs):
    paper = t.post("/papers", manual(course, *pairs))
    t.post("/papers/"+paper["id"]+"/publish", {"versionId":paper["versionId"]})
    return paper


class PaperTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin, cls.t, cls.course, cls.bank, _, students = school("paper")
        cls.student = students[0][1]
        _, cls.other = cls.admin.create_user("TEACHER", "otherp")

    def test_freeze_revision_and_race(self):
        q = add_question(self.t, question(self.bank, text="原题"))
        body = manual(self.course, (q, 5))
        paper = self.t.post("/papers", body)
        url = "/papers/"+paper["id"]
        self.other.get(url, expect=404)
        self.student.get(url, expect=403)
        self.admin.get(url, expect=403)
        def publish(i):
            try:
                self.t.post(url+"/publish", {"versionId":paper["versionId"]})
                return True
            except AssertionError as e:
                self.assertEqual(409, e.args[0][2])
                return False
        with ThreadPoolExecutor(2) as pool:
            self.assertEqual(1, sum(pool.map(publish,range(2))))
        row = next(x for x in self.t.get("/questions?bankId="+self.bank)["items"] if x["id"]==q["id"])
        self.assertEqual(1,row["exposure"])
        body.update(expectedVersion=1,title="修订")
        self.t.put(url,body)
        self.t.put(url,body,expect=409)
        self.t.put("/questions/"+q["id"],{**question(self.bank,text="修订题"),"expectedVersion":1})
        self.t.post("/questions/"+q["id"]+"/archive")
        old = self.t.get(url+"?version=1")
        self.assertEqual("PUBLISHED",old["state"])
        self.assertEqual("原题",old["sections"][0]["items"][0]["stem"])
        self.assertEqual(5,old["sections"][0]["items"][0]["points"])
        self.assertEqual(2,len(old["history"]))
        self.assertEqual(1,self.t.get("/papers?courseId="+self.course+"&published=true&q=测验")["total"])
        self.t.post(url+"/publish",dict(versionId=self.t.get(url)["versionId"]),expect=409)

    def test_illegal_and_duplicate(self):
        q = add_question(self.t,question(self.bank),False)
        body=manual(self.course,(q,2))
        self.t.post("/papers",body,expect=409)
        self.t.post("/papers",manual(self.course,(q,2),(q,3)),expect=400)
        self.other.post("/papers",body,expect=404)
        self.student.post("/papers",body,expect=403)
        self.t.post("/papers",{**body,"total":3},expect=400)
        self.t.post("/papers",{**body,"sections":[]},expect=400)

    def test_sample_and_pair(self):
        tag = self.t.post("/knowledge-points",dict(courseId=self.course,name="多线程"))["id"]
        bands, first = [], None
        for kind, nums, score in [("SINGLE",[6,10,4],2),("MULTIPLE",[3,5,2],3),
                                  ("TRUE_FALSE",[3,5,2],1),("SHORT",[1,1,0],10)]:
            bands.append(dict(kind=kind,count=sum(nums),points=score))
            for level,n in zip(["EASY","MEDIUM","HARD"], nums):
                for i in range(2*n):
                    data = question(self.bank,kind,score,f"{kind} {level} {i}",level)
                    q = add_question(self.t,{**data,"pointIds":[tag]})
                    first = first or q["id"]
        rule = dict(total=100, bands=bands, basis="COUNT", ratios=[30,50,20], bankIds=[self.bank],
                    quotas=[dict(pointId=tag,basis="SCORE",minimum=20)])
        body = dict(courseId=self.course,title="Java 期末",minutes=90,rule=rule,seed=42,pair=True)
        inventory = self.t.get("/papers/inventory?courseId="+self.course)
        self.assertEqual(84,inventory["count"])
        gen = self.t.post("/papers/generate",body)
        def check(paper):
            view = self.t.get("/papers/"+paper["id"])
            self.assertEqual("strata-choco-1",view["generation"]["algorithm"])
            self.assertEqual(84,view["generation"]["candidates"])
            items = [q for s in view["sections"] for q in s["items"]]
            self.assertEqual(100,sum(q["points"] for q in items))
            self.assertEqual({"SINGLE":20,"MULTIPLE":10,"TRUE_FALSE":10,"SHORT":2},Counter(q["kind"] for q in items))
            self.assertEqual({"EASY":13,"MEDIUM":21,"HARD":8},Counter(q["difficulty"] for q in items))
            self.assertGreaterEqual(sum(q["points"] for q in items if q.get("creditPointId")==tag),20)
            self.assertEqual(42,len(set(q["questionId"] for q in items)))
            return [q["questionId"] for q in items]
        a,b = check(gen),check(gen["alternate"])
        self.assertAlmostEqual(len(set(a)&set(b))/42,gen["comparison"]["overlap"])
        again = self.t.post("/papers/generate",{**body,"pair":False})
        self.assertEqual(a,check(again))
        rule.update(include=[first],exclude=[first])
        self.assertEqual("PAPER_RULE_UNSATISFIED",self.t.post("/papers/generate",body,expect=422)["code"])
        rule.update(include=[],exclude=[])
        bands[0]["minimum"]=[0,0,10]
        self.assertIn("缺 2 道",self.t.post("/papers/generate",body,expect=422)["message"])


if __name__ == "__main__":
    unittest.main()
