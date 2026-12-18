import unittest
from concurrent.futures import ThreadPoolExecutor
import secrets
from client import Client,PREFIX,PASSWORD
from exams import example,plan,publish,stamp,wait_until


def change(item, rev=0, picks=None, text="", marked=False):
    return dict(itemId=item["id"], expectedVersion=rev, selectedOptionIds=picks or [], freeText=text,
                marked=marked, requestId=secrets.token_hex(16))


def submit(student, url, changes=None, generation=1, expect=200):
    return student.post(url+"/submit",dict(generation=generation,changes=changes or []),
                        headers={"Idempotency-Key":secrets.token_hex(16)},expect=expect)


class AttemptsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin,cls.teacher,cls.course,_,cls.room,cls.users,cls.paper=example("attempts",3)
        cls.first=cls.users[0][1]
        cls.second=cls.users[1][1]

    def active(self, seconds=240, **overrides):
        data=plan(self.course,self.paper,self.room,startsAt=stamp(1.2),endsAt=stamp(seconds),**overrides)
        eid=publish(self.teacher,data)["id"]
        url="/exams/"+eid+"/attempts"
        self.first.post(url,expect=409)
        wait_until(data["startsAt"])
        return url,data

    def test_enter_race_version_conflict_and_submit(self):
        path,_=self.active()
        s=self.first
        with ThreadPoolExecutor(6) as pool:
            ids=list(pool.map(lambda _:s.post(path)["id"],range(6)))
        self.assertEqual(1,len(set(ids)))
        url="/attempts/"+ids[0]
        self.second.get(url,expect=404)
        self.teacher.get(url,expect=403)
        items=s.get(url)["items"]
        self.assertEqual(4,len(items))
        self.assertEqual(items,s.get(url)["items"])
        for i in items:
            self.assertFalse(set(i)&{"correct","explanation","rubric","correctJson","referenceText","questionVersionId"})
            self.assertTrue(all(set(x)=={"id","content"} and x["id"].startswith("opt_") for x in i["options"]))
        single=next(i for i in items if i["kind"]=="SINGLE")
        short=next(i for i in items if i["kind"]=="SHORT")
        answer=url+"/answers/"+single["id"]
        saved=change(single,picks=["opt_1"],marked=True)
        self.assertEqual(1,s.put(answer,saved)["version"])
        self.assertEqual(1,s.put(answer,saved)["version"])
        s.put(answer,{**saved,"marked":False},expect=409)
        conflict=s.put(answer,change(single),expect=409)
        self.assertEqual("ANSWER_VERSION_CONFLICT",conflict["code"])
        self.assertEqual(["opt_1"],conflict["data"]["conflicts"][0]["selectedOptionIds"])
        s.put(answer,change(single,1,["not-present"]),expect=400)
        self.second.put(answer,saved,expect=404)
        final=change(short,text="临界区有互斥要求")
        submit(s,url,[final,change(single)],expect=409)
        restored={i["id"]:i for i in s.get(url)["items"]}
        self.assertEqual(0,restored[short["id"]]["version"])
        self.assertTrue(restored[single["id"]]["marked"])
        with ThreadPoolExecutor(8) as pool:
            receipts=list(pool.map(lambda _:submit(s,url,[final]),range(8)))
        self.assertEqual(1,len({r["receiptNo"] for r in receipts}))
        self.assertEqual(2,receipts[0]["answeredCount"])
        self.assertEqual(receipts[0],s.get(url)["receipt"])
        self.assertEqual(receipts[0],s.post(path)["receipt"])
        self.assertNotIn("items",s.get(url))
        s.put(answer,change(single,1),expect=409)

    def test_expiry_and_absence(self):
        path,data=self.active(4)
        s=self.first
        url="/attempts/"+s.post(path)["id"]
        url2="/attempts/"+self.second.post(path)["id"]
        q=next(i for i in s.get(url)["items"] if i["kind"]=="SHORT")
        wait_until(data["endsAt"])
        r=submit(s,url,[change(q,text="截止后")])
        self.assertEqual("TIMEOUT",r["reason"])
        self.assertEqual(0,r["answeredCount"])
        wait_until(data["endsAt"],2.5)
        self.assertEqual("TIMEOUT",self.second.get(url2)["receipt"]["reason"])
        roster=self.teacher.get(path.replace("attempts","candidates"))
        self.assertEqual(1,sum(r["status"]=="ABSENT" for r in roster["items"]))

    def test_takeover_and_switches(self):
        path,_=self.active(switchPolicy="FORCE",switchLimit=2)
        s=self.first
        url="/attempts/"+s.post(path,{"deviceId":"original-device"})["id"]
        another=Client.login(PREFIX+"attempts0",PASSWORD)
        self.assertFalse(another.post(path,{"deviceId":"other-device"})["writable"])
        takeover=dict(deviceId="other-device",expectedGeneration=1,password=PASSWORD)
        another.post(url+"/takeover",{**takeover,"password":"invalid"},expect=403)
        self.assertEqual(2,another.post(url+"/takeover",takeover)["generation"])
        another.post(url+"/takeover",takeover,expect=409)
        submit(s,url,expect=409)
        self.assertFalse(s.get(url)["writable"])
        for k in ["HIDDEN","BLUR"]:
            self.assertEqual(1,another.post(url+"/activity",dict(kind=k,generation=2))["switchCount"])
        q=next(i for i in another.get(url)["items"] if i["kind"]=="SHORT")
        target=url+"/answers/"+q["id"]
        another.put(target,change(q,text="错代次"),expect=409)
        another.put(target,change(q,text="正确代次"),headers={"X-Attempt-Generation":"2"})
        self.assertEqual(1,submit(another,url,generation=2)["answeredCount"])

    def test_explicit_retake_and_early_submission(self):
        path,_=self.active(maxAttempts=2,selection="HIGHEST",minSubmitMinutes=1)
        submit(self.first,"/attempts/"+self.first.post(path)["id"],expect=409)
        path,_=self.active(maxAttempts=2,selection="LAST")
        url="/attempts/"+self.first.post(path)["id"]
        submit(self.first,url)
        self.assertIn("receipt",self.first.post(path))
        second=self.first.post(path,dict(next=True,expectedCount=1))
        self.assertEqual(2,second["attemptNo"])
        submit(self.first,"/attempts/"+second["id"])
        self.first.post(path,dict(next=True,expectedCount=2),expect=409)


if __name__=="__main__":
    unittest.main()
