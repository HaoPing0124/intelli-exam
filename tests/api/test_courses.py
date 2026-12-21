import unittest
from concurrent.futures import ThreadPoolExecutor
from client import Client, PREFIX


class CourseTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin = Client.login()
        cls.tid, cls.t = cls.admin.create_user("TEACHER", "t1")
        cls.oid, cls.other = cls.admin.create_user("TEACHER", "t2")
        cls.sid, cls.student = cls.admin.create_user("STUDENT", "s1")
        cls.id = cls.t.post("/courses", {"name": "程序设计", "term": "秋季"})["id"]
        cls.path = "/courses/"+cls.id

    def test_teacher_and_class_scope(self):
        self.other.get(self.path, expect=404)
        self.other.post("/classes", {"name": "越权", "courseId": self.id}, expect=404)
        self.student.post("/courses", {"name": "越权"}, expect=403)
        self.t.post(self.path+"/teachers", {"account": PREFIX+"t2"})
        self.assertEqual("SHARED", self.other.get(self.path)["visibility"])
        self.other.post(self.path+"/teachers", {"account": PREFIX+"t2", "remove": True}, expect=403)
        self.t.post(self.path+"/teachers", {"account": PREFIX+"t2", "remove": True})
        self.other.get(self.path, expect=404)

    def test_class_join_and_roster(self):
        course = self.t.post("/courses", {"name": "Java 分班"})
        cid = course["id"]
        rooms = [self.t.post("/classes", {"courseId": cid, "name": name}) for name in ("一班", "二班")]
        self.assertEqual(2, len(self.t.get("/classes?courseId="+cid)))
        body = {"code": rooms[0]["inviteCode"]}
        self.student.post("/classes/join", body, expect=404)
        self.t.post("/courses/"+cid+"/publish", {"classIds": [x["id"] for x in rooms], "version": 2})
        for _ in range(2):
            self.student.post("/classes/join", body)
        path = "/classes/"+rooms[0]["id"]+"/members"
        self.assertEqual(1, self.t.get(path)["total"])
        self.other.get(path, expect=404)
        self.student.get(path, expect=403)
        self.assertNotIn("inviteCode", self.student.get("/courses/"+cid))
        self.t.post("/classes/"+rooms[1]["id"]+"/members", {"accounts": [PREFIX+"s1"]})
        self.assertEqual(1, self.student.get("/courses")["total"])
        self.assertEqual(1, next(x["studentCount"] for x in self.t.get("/courses")["items"] if x["id"] == cid))
        self.assertTrue(all(x["inviteCode"] is None for x in self.admin.get("/classes?courseId="+cid)))

    def test_tree_cycles_and_versions(self):
        parent = self.t.post("/knowledge-points", {"courseId": self.id, "name": "流程"})
        child = self.t.post("/knowledge-points", {"courseId": self.id, "name": "循环", "parentId": parent["id"]})
        path = "/knowledge-points/"+parent["id"]
        info = {"name": "控制流", "courseId": self.id, "version": 0}
        self.t.put(path, {**info, "parentId": child["id"]}, expect=400)
        self.t.put(path, info)
        self.t.put(path, info, expect=409)
        self.other.get("/knowledge-points?courseId="+self.id, expect=404)

    def test_conflicting_create(self):
        def create(i):
            try:
                self.t.post("/courses", {"name": ("C 语言", "c语言")[i]})
                return 200
            except AssertionError as ex:
                return ex.args[0][2]
        with ThreadPoolExecutor(2) as pool:
            self.assertEqual([200, 409], sorted(pool.map(create, range(2))))

    def test_invite_rotation_and_atomic_roster(self):
        room = self.t.post("/classes", {"name": "轮换班", "courseId": self.id})
        path = "/classes/"+room["id"]
        updated = self.t.put(path, {"name": "轮换一班", "rotate": True, "version": 0, "inviteEnabled": True})
        self.assertNotEqual(room["inviteCode"], updated["inviteCode"])
        self.student.post("/classes/join", {"code": room["inviteCode"]}, expect=400)
        self.t.post(path+"/members", {"accounts": [PREFIX+"s1", "nobody-"+PREFIX]}, expect=400)
        self.assertEqual(0, self.t.get(path+"/members")["total"])


if __name__ == "__main__":
    unittest.main()
