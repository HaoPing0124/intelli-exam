import os
import secrets
from functools import lru_cache
from client import Client, PREFIX


def question(bank, kind="SINGLE", points=2, text="单选题", level="EASY"):
    right = ["T"] if kind == "TRUE_FALSE" else ["A", "B"] if kind == "MULTIPLE" else ["A"]
    choices = [("T", "正确"), ("F", "错误")] if kind == "TRUE_FALSE" else [("A","甲"),("B","乙"),("C","丙"),("D","丁")]
    data = dict(bankId=bank, kind=kind, points=points, stem=text, difficulty=level, source="隔离验收",
                explanation="解析", pointIds=[], fileIds=[], partialCredit=False, rubric=[],
                options=[dict(id=k, content=v) for k, v in choices], correct=right)
    if kind == "SHORT":
        data.update(referenceText="参考原文", options=[], correct=[],
                    rubric=[dict(id="k1", label="准确", points=points, equivalents="", deduction="", maxDeduction=0)])
    if kind == "FILL":
        data.update(referenceText="参考", options=[], correct=["参考"])
    return data


def add_question(teacher, data, approve=True):
    row = teacher.post("/questions", data)
    if approve:
        teacher.post(f"/questions/{row['id']}/review", dict(versionId=row["versionId"], approve=True))
    return row


def upload(client, path, name, data, expect=200):
    boundary = secrets.token_hex(12)
    headers = {"Content-Type": "multipart/form-data; boundary="+boundary}
    part = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
            'Content-Type: application/octet-stream\r\n\r\n').encode()
    return client.post(path, part+data+f'\r\n--{boundary}--\r\n'.encode(), expect=expect, headers=headers)


@lru_cache(maxsize=1)
def fixture_admin():
    return Client.login()


def check_model_profile(admin):
    providers = admin.get("/ai/admin/overview")["providers"]
    profile = [(p["id"], p["model"], p["policy"]) for p in providers]
    expected = [("local-fixture", "exam-fixture-v1", "isolated-regression")] \
        if os.getenv("IE_TEST_MODEL") == "fixture" else []
    if profile != expected:
        raise RuntimeError("普通回归只允许无模型或专用本机夹具，真实联调请单独使用 deepseek-smoke")


def school(tag, count=1):
    admin = fixture_admin()
    _, teacher = admin.create_user("TEACHER", tag+"t")
    course = teacher.post("/courses", {"name": "Java "+tag})["id"]
    bank = teacher.post("/question-banks", {"name": "基础", "courseId": course})["id"]
    room = teacher.post("/classes", {"courseId": course, "name": "一班"})["id"]
    students = [admin.create_user("STUDENT", tag+str(i)) for i in range(count)]
    if students:
        teacher.post("/classes/"+room+"/members", {"accounts": [PREFIX+tag+str(i) for i in range(count)]})
    teacher.post("/courses/"+course+"/publish", {"classIds": [room], "version": teacher.get("/courses/"+course)["version"]})
    return admin, teacher, course, bank, room, students
