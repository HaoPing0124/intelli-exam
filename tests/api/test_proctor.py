"""R16/R21 真实接口与 WebSocket 回归，需 websockets==16.0。"""
import json
import unittest
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta
from threading import Barrier

from websockets.exceptions import ConnectionClosedError, InvalidStatus
from websockets.sync.client import connect

from client import BASE, Client
from exams import example, plan, publish, stamp, wait_until
from test_attempts import submit


def live(ticket):
    return connect(BASE.replace("http", "ws", 1) + "/live?ticket=" + ticket,
                   proxy=None, open_timeout=5, close_timeout=3)


class ProctorTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        admin, cls.teacher, cls.course, _, cls.room, users, cls.paper = example("proctor", 3)
        cls.first, cls.second, cls.third = [user for _, user in users]
        _, cls.other = admin.create_user("TEACHER", "unrelated")
        _, cls.outside = admin.create_user("STUDENT", "outside")

    def active(self, seconds=300, **changes):
        data = plan(self.course, self.paper, self.room, startsAt=stamp(1), endsAt=stamp(seconds), **changes)
        if "switchPolicy" not in changes:
            del data["switchPolicy"]
        exam = publish(self.teacher, data)
        self.eid = exam["id"]
        self.path = "/exams/" + self.eid
        self.version = exam["policyVersion"]
        wait_until(data["startsAt"])

    def enter(self, user):
        return user.post(self.path + "/attempts")

    def test_scope_and_switch_policy(self):
        self.active()
        a = self.enter(self.first)
        url = "/attempts/" + a["id"]
        self.assertEqual("WARN", a["switchPolicy"])
        activity = dict(kind="HIDDEN", generation=1)
        self.assertTrue(self.first.post(url + "/activity", activity)["writable"])
        monitor = self.path + "/monitor"
        history = monitor + "/" + a["id"] + "/events"
        force = dict(attemptId=a["id"], policyVersion=self.version, confirmed=True, reason="测试")
        for user, status in [(self.first, 403), (self.other, 404)]:
            user.get(monitor, expect=status)
            user.get(history, expect=status)
            user.post(self.path + "/force", force, expect=status)
            user.post(self.path + "/extension-preview", {}, expect=status)
            user.post(self.path + "/notices", {}, expect=status)
        for user in [self.outside, self.other]:
            user.post(self.path + "/live/ticket", expect=404)
            user.get(self.path + "/notices", expect=404)
        self.teacher.post(self.path + "/force", force, expect=403)
        stats = self.teacher.get(monitor)["stats"]
        self.assertEqual([3, 1, 1, 1, 1], [stats[k] for k in ("expected", "entered", "working", "online", "flagged")])
        self.assertIn("HIDDEN", [e["kind"] for e in self.teacher.get(history)["items"]])
        self.active(switchPolicy="FORCE", switchLimit=1)
        url = "/attempts/" + self.enter(self.first)["id"]
        result = self.first.post(url + "/activity", activity)
        self.assertEqual("FORCED", result["receipt"]["reason"])
        self.assertEqual(result["receipt"], submit(self.first, url))

    def test_live_and_reconnect(self):
        self.active()
        ticket = self.path + "/live/ticket"
        notices = self.path + "/notices"
        Client().post(ticket, expect=401)
        token = self.first.post(ticket)
        with live(token) as ws:
            ws.send(json.dumps(dict(examId=str(int(self.eid) + 1))))
            with self.assertRaises(ConnectionClosedError) as closed:
                ws.recv(timeout=5)
            self.assertEqual(1008, closed.exception.rcvd.code)
        for invalid in ("invalid", token):
            with self.assertRaises(InvalidStatus) as refused:
                with live(invalid):
                    self.fail("无效票据握手成功")
            self.assertEqual(403, refused.exception.response.status_code)

        def check(ws, event, seq):
            msg = json.loads(ws.recv(timeout=6))
            self.assertTrue(msg.pop("serverTime"))
            self.assertEqual(dict(examId=self.eid, sequence=seq, eventType=event,
                                  policyVersion=self.version), msg)

        subscription = json.dumps(dict(examId=self.eid))
        with live(self.first.post(ticket)) as ws:
            ws.send(subscription)
            check(ws, "SUBSCRIBED", 0)
            ws.send("ping")
            check(ws, "PONG", 0)
            self.teacher.post(notices, dict(content="请核对题号", policyVersion=self.version))
            check(ws, "UPDATED", 1)
            self.assertEqual("请核对题号", self.first.get(notices)["items"][0]["content"])
        qid = self.teacher.get(self.path + "/monitor")["questions"][0]["id"]
        self.teacher.post(notices, dict(content="单位为米", paperQuestionId=qid, policyVersion=self.version))
        with live(self.first.post(ticket)) as ws:
            ws.send(subscription)
            check(ws, "SUBSCRIBED", 2)
            rows = self.first.get(notices)["items"]
            self.assertEqual([(2, "CORRECTION"), (1, "NOTICE")],
                             [(r["sequenceNo"], r["eventType"]) for r in rows])
            self.assertEqual(qid, rows[0]["paperQuestionId"])

    def test_extension_confirmation_and_old_deadline(self):
        self.active(seconds=6, minutes=1)
        a = self.enter(self.first)
        b = self.enter(self.second)
        url = self.path + "/extension"
        params = dict(policyVersion=self.version, minutes=1, attemptIds=[a["id"]], reason="断线补时")
        preview = self.teacher.post(url + "-preview", params)
        self.assertEqual(1, preview["limited"])
        params["confirmation"] = preview["confirmation"]
        self.teacher.post(url, params, expect=400)
        params.update(newEnd=stamp(100), acceptLimited=True)
        self.teacher.post(url, params, expect=409)
        preview = self.teacher.post(url + "-preview", params)
        self.assertEqual((2, 1), (preview["affected"], preview["limited"]))
        params["confirmation"] = preview["confirmation"]
        self.enter(self.third)
        self.teacher.post(url, params, expect=409)
        params["confirmation"] = self.teacher.post(url + "-preview", params)["confirmation"]
        applied = self.teacher.post(url, params)
        self.assertEqual(3, applied["affected"])
        self.assertEqual(self.version + 1, applied["policyVersion"])
        self.teacher.post(url, params, expect=409)
        wait_until(a["deadlineAt"], margin=1.5)
        for user, row, deadline in [
            (self.first, a, datetime.fromisoformat(params["newEnd"])),
            (self.second, b, datetime.fromisoformat(b["startedAt"]) + timedelta(minutes=1)),
        ]:
            current = user.get("/attempts/" + row["id"])
            self.assertEqual(deadline, datetime.fromisoformat(current["deadlineAt"]))
            self.assertEqual(row["deadlineVersion"] + 1, current["deadlineVersion"])
            self.assertTrue(current["writable"])
        self.assertEqual("EXTENSION", self.first.get(self.path + "/notices")["items"][0]["eventType"])

    def race_submit(self, path, params, student, url):
        gate = Barrier(2, timeout=5)

        def teacher_action():
            gate.wait()
            try:
                return self.teacher.post(path, params)
            except AssertionError as exc:
                if exc.args and isinstance(exc.args[0], tuple) and exc.args[0][2] == 409:
                    return None
                raise

        with ThreadPoolExecutor(2) as pool:
            future = pool.submit(teacher_action)
            gate.wait()
            final = submit(student, url)
            outcome = future.result()
        self.assertEqual(final, student.get(url)["receipt"])
        return final, outcome

    def test_extension_and_submit_race(self):
        self.active(minutes=1)
        a = self.enter(self.first)
        url = "/attempts/" + a["id"]
        extension = self.path + "/extension"
        params = dict(policyVersion=self.version, minutes=1, attemptIds=[a["id"]], reason="临时加时")
        params["confirmation"] = self.teacher.post(extension + "-preview", params)["confirmation"]
        receipt, outcome = self.race_submit(extension, params, self.first, url)
        self.assertEqual("ACTIVE", receipt["reason"])
        current = self.first.get(url)
        self.assertFalse(current["writable"])
        self.assertEqual(a["deadlineVersion"] + int(outcome is not None), current["deadlineVersion"])
        self.teacher.post(extension + "-preview", {**params, "policyVersion": current["policyVersion"]}, expect=409)

    def test_force_and_submit_race(self):
        self.active(allowForce=True)
        a = self.enter(self.first)
        b = self.enter(self.second)
        force = self.path + "/force"
        params = dict(attemptId=a["id"], policyVersion=self.version, reason="违规确认")
        self.teacher.post(force, params, expect=400)
        params["confirmed"] = True
        self.teacher.post(force, {**params, "reason": " "}, expect=400)
        receipt = self.teacher.post(force, params)
        self.assertEqual("FORCED", receipt["reason"])
        self.teacher.post(force, params, expect=409)
        self.assertEqual(receipt, submit(self.first, "/attempts/" + a["id"]))
        notices = self.path + "/notices"
        self.assertEqual(params["reason"], self.first.get(notices)["items"][0]["content"])
        self.assertEqual([], self.second.get(notices)["items"])

        url = "/attempts/" + b["id"]
        final, forced = self.race_submit(force, {**params, "attemptId": b["id"]}, self.second, url)
        self.assertEqual("FORCED" if forced else "ACTIVE", final["reason"])
        if forced:
            self.assertEqual(final, forced)
        monitor = self.path + "/monitor"
        events = self.teacher.get(monitor + "/" + b["id"] + "/events")["items"]
        self.assertEqual(1, sum(e["kind"] == "SUBMITTED" for e in events))
        self.assertEqual(2, self.teacher.get(monitor)["stats"]["submitted"])


if __name__ == "__main__":
    unittest.main()
