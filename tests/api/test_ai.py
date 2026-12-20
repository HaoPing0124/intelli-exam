"""R20/R11/R18/R10/R12 AI 模块本机集成回归测试（零外部密钥确定性运行）。"""
import io
import unittest
from docx import Document
from school import check_model_profile, fixture_admin, school, upload


def docx_bytes(paragraphs):
    doc = Document()
    for text in paragraphs:
        doc.add_paragraph(text)
    buf = io.BytesIO()
    doc.save(buf)
    return buf.getvalue()


class AiModuleTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        check_model_profile(fixture_admin())
        cls.admin, cls.teacher, cls.course, cls.bank, _, students = school("aimod")
        cls.student = students[0][1]

    def test_r20_admin_overview_and_calls_permissions(self):
        for client in (self.teacher, self.student):
            self.assertEqual("FORBIDDEN", client.get("/ai/admin/overview", expect=403)["code"])
            self.assertEqual("FORBIDDEN", client.get("/ai/admin/calls", expect=403)["code"])
        overview = self.admin.get("/ai/admin/overview?days=7")
        self.assertIn("configured", overview)
        self.assertIn("budgets", overview)
        self.assertIn("summary", overview)
        self.assertIn("todayQuotas", overview)
        week = overview["lastSevenDays"]
        self.assertEqual(7, len(week))
        self.assertEqual(sorted({day["usageDate"] for day in week}), [day["usageDate"] for day in week])
        for day in week:
            self.assertLessEqual(day["successCalls"] + day["failedCalls"], day["totalCalls"])
        pending = self.admin.get("/ai/admin/calls?days=7&pendingCostOnly=true")
        self.assertEqual(overview["summary"]["pendingCostCalls"], pending["total"])
        self.assertTrue(all(row["finishedAt"] and row["cost"] is None for row in pending["items"]))
        calls = self.admin.get("/ai/admin/calls?page=1&size=10")
        self.assertIn("items", calls)
        self.assertIn("total", calls)

    def test_r18_material_permissions_list_search_and_storage_guard(self):
        payload = docx_bytes([
            "第三章 动态规划基础与状态转移方程",
            "动态规划的核心性质包括最优子结构与重叠子问题，通过记忆化搜索或自底向上填表避免重复计算。",
        ])
        self.assertEqual(
            "FORBIDDEN",
            upload(self.student, f"/ai/materials?courseId={self.course}&title=未授权", "dp.docx", payload, expect=403)["code"],
        )
        self.assertEqual("FORBIDDEN", self.student.get(f"/ai/materials?courseId={self.course}", expect=403)["code"])
        self.assertEqual("FORBIDDEN", self.student.call("DELETE", "/ai/materials/999999", expect=403)["code"])

        # 教师查看课件列表与空库检索正常返回
        listed = self.teacher.get(f"/ai/materials?courseId={self.course}")
        self.assertIsInstance(listed, list)
        hits = self.teacher.post("/ai/materials/search", {
            "courseId": int(self.course),
            "query": "最优子结构 重叠子问题",
            "topK": 5,
        })
        self.assertIn("mode", hits)
        self.assertIsInstance(hits["chunks"], list)
        self.teacher.get("/ai/materials/chunks/999999", expect=404)

        # 未配置 S3 时上传课件应优雅返回 503 UNAVAILABLE，配置 S3 时则校验完整切片与撤回阻断链路
        try:
            created = upload(
                self.teacher,
                f"/ai/materials?courseId={self.course}&title=动态规划课件",
                "dp.docx",
                payload,
            )
            material_id = str(created["materialId"])
            self.assertEqual(1, created["versionNo"])
            self.assertGreaterEqual(created["chunkCount"], 1)
            hits2 = self.teacher.post("/ai/materials/search", {
                "courseId": int(self.course),
                "query": "最优子结构 重叠子问题",
                "topK": 5,
            })
            self.assertGreaterEqual(len(hits2["chunks"]), 1)
            chunk_id = str(hits2["chunks"][0]["chunkId"])
            chunk = self.teacher.get(f"/ai/materials/chunks/{chunk_id}")
            self.assertEqual(material_id, str(chunk["materialId"]))
            self.teacher.call("DELETE", f"/ai/materials/{material_id}")
            revoked = self.teacher.get(f"/ai/materials/chunks/{chunk_id}")
            self.assertFalse(revoked["accessible"])
        except AssertionError as err:
            # 确认未配置私有存储时的显式 503 降级
            self.assertEqual(503, err.args[0][2])
            self.assertEqual("UNAVAILABLE", err.args[0][4])

    def test_r11_r10_r12_status_permissions_and_disabled_degradation(self):
        # R11 状态与权限
        p_status = self.teacher.get("/ai/papers/status")
        self.assertIn("available", p_status)
        self.assertEqual(
            "FORBIDDEN",
            self.student.post("/ai/papers/blueprint", {
                "courseId": int(self.course),
                "description": "生成一张60分钟100分的动态规划试卷",
            }, expect=403)["code"],
        )
        if not p_status["available"]:
            err = self.teacher.post("/ai/papers/blueprint", {
                "courseId": int(self.course),
                "description": "生成一张60分钟100分的动态规划试卷",
            }, expect=503)
            self.assertIn(err["code"], ("AI_NOT_CONFIGURED", "AI_DISABLED", "AI_UNAVAILABLE", "UNAVAILABLE"))

        # R10 草稿列表、无课件证据拒绝（422）与无密钥降级（503）
        self.assertEqual(
            "FORBIDDEN",
            self.student.get(f"/ai/questions/drafts?courseId={self.course}", expect=403)["code"],
        )
        drafts = self.teacher.get(f"/ai/questions/drafts?courseId={self.course}")
        self.assertIsInstance(drafts, list)
        self.assertEqual(
            "FORBIDDEN",
            self.student.post("/ai/questions/generate", {
                "courseId": int(self.course),
                "bankId": int(self.bank),
                "topic": "动态规划",
                "kind": "SINGLE",
                "difficulty": "MEDIUM",
            }, expect=403)["code"],
        )
        ev_err = self.teacher.post("/ai/questions/generate", {
            "courseId": int(self.course),
            "bankId": int(self.bank),
            "topic": "动态规划",
            "kind": "SINGLE",
            "difficulty": "MEDIUM",
            "requireEvidence": True,
        }, expect=422)
        self.assertEqual("EVIDENCE_INSUFFICIENT", ev_err["code"])
        if not p_status["available"]:
            err = self.teacher.post("/ai/questions/generate", {
                "courseId": int(self.course),
                "bankId": int(self.bank),
                "topic": "动态规划",
                "kind": "SINGLE",
                "difficulty": "MEDIUM",
                "requireEvidence": False,
            }, expect=503)
            self.assertIn(err["code"], ("AI_NOT_CONFIGURED", "AI_DISABLED", "AI_UNAVAILABLE", "UNAVAILABLE"))

        # R12 状态与权限
        r_status = self.student.get("/ai/reports/status")
        self.assertIn("available", r_status)
        self.assertEqual(
            "FORBIDDEN",
            self.student.post("/ai/reports/teacher", {"examId": 1, "refresh": False}, expect=403)["code"],
        )
        if not r_status["available"]:
            err = self.student.post("/ai/reports/student", {
                "courseId": int(self.course),
                "refresh": False,
            }, expect=503)
            self.assertIn(err["code"], ("AI_NOT_CONFIGURED", "AI_DISABLED", "AI_UNAVAILABLE", "UNAVAILABLE"))


if __name__ == "__main__":
    unittest.main()
