import base64
import os
import unittest
from school import school, add_question, question, upload


class QuestionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin, cls.t, cls.course, cls.bank, _, students = school("q")
        cls.student = students[0][1]
        _, cls.other = cls.admin.create_user("TEACHER", "otherq")

    def test_four_kinds_and_no_cross_course(self):
        for kind in ("SINGLE", "MULTIPLE", "TRUE_FALSE", "SHORT", "FILL"):
            data = question(self.bank, kind)
            row = add_question(self.t, data)
            path = "/questions/"+row["id"]
            self.assertEqual(self.t.get(path)["correct"], data["correct"])
            self.student.get(path, expect=403)
            self.admin.get(path, expect=403)
            self.other.get(path, expect=404)

    def test_history_and_sanitizing(self):
        data = question(self.bank,text="<p onmouseover='x'>第一版</p><script>evil()</script>")
        point = self.t.post("/knowledge-points", {"courseId": self.course, "name": "算法"})
        data["pointIds"] = [point["id"]]
        old = add_question(self.t, data)
        path = "/questions/"+old["id"]
        data.update(stem="第二版", expectedVersion=1)
        self.t.put(path, data)
        self.t.put(path, data, expect=409)
        self.assertEqual("<p>第一版</p>", self.t.get(path+"?version=1")["stem"])
        self.assertEqual("PENDING", self.t.get(path)["reviewStatus"])
        self.assertEqual(2, len(self.t.get(path+"/versions")))
        self.t.post(path+"/review", dict(versionId=old["versionId"],approve=True),expect=409)
        self.t.post(path+"/archive")
        self.assertEqual("算法", self.t.get(path+"?version=1")["tags"][0]["pointPath"])

    def test_bad_choices_rubric_and_file(self):
        for bad in [dict(correct=["Z"]),dict(options=[]),dict(difficulty=""),dict(points=0.001)]:
            self.t.post("/questions", {**question(self.bank), **bad}, expect=400)
        self.t.post("/questions", {**question(self.bank,"SHORT"),"rubric":[]},expect=400)
        upload(self.t,"/files/images?courseId="+self.course,"unsafe.png",b"abcd",400)

    @unittest.skipUnless(os.getenv("S3_ENDPOINT"),"未配置隔离的 S3")
    def test_private_storage(self):
        png = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
        fid = upload(self.t,"/files/images?courseId="+self.course,"sample.png",png)
        path = "/files/"+fid
        token = self.t.post(path+"/ticket")
        self.assertEqual(png,self.t.get(path,headers={"X-File-Ticket":token},raw=True))
        self.student.get(path,headers={"X-File-Ticket":token},expect=403)
        self.other.post(path+"/ticket",expect=404)
        self.student.post(path+"/ticket",expect=404)
        add_question(self.t,{**question(self.bank),"fileIds":[fid]})


if __name__ == "__main__":
    unittest.main()
