import unittest
from school import school, question, add_question
from test_papers import publish_paper


class QualityTest(unittest.TestCase):
    def test_quality_snapshot_and_permissions(self):
        admin, teacher, course, bank, _, students = school("r17")
        point = teacher.post("/knowledge-points", dict(courseId=course, name="数组"))["id"]
        questions = []
        for index in range(9):
            data = question(bank, text=f"数组 {index}", level=("HARD", "MEDIUM", "EASY")[index % 3])
            data["pointIds"] = [point] if index % 2 == 0 else []
            questions.append(add_question(teacher, data, approve=index != 8))
        publish_paper(teacher, course, (questions[0], 2), (questions[1], 2))
        rule = dict(total=8, bands=[dict(kind="SINGLE", count=4, points=2)], basis="SCORE",
                    quotas=[dict(pointId=point, basis="COUNT", minimum=1)], include=[questions[0]["id"]])
        options = dict(algorithm="GENETIC", avoidLast=True, difficulty=[25, 50, 25],
                       targets=[dict(pointId=point, share=1)], population=8, generations=5)
        body = dict(courseId=course, title="质量优化", minutes=10, rule=rule, seed="9876543210123456",
                    optimization=options)
        path = "/papers/generate"
        students[0][1].post(path, body, expect=403)
        _, other = admin.create_user("TEACHER", "r17o")
        other.post(path, body, expect=404)
        foreign = other.post("/courses", dict(name="其他课程"))["id"]
        foreign_point = other.post("/knowledge-points", dict(courseId=foreign, name="指针"))["id"]
        invalid = {**options, "targets": [dict(pointId=foreign_point, share=1)]}
        teacher.post(path, {**body, "optimization": invalid}, expect=404)
        teacher.post(path, {**body, "optimization": {**options, "weights": [0] * 5}}, expect=400)
        generated = teacher.post(path, body)
        ref = teacher.get("/papers/" + generated["id"])
        record = ref["generation"]
        report = record["report"]
        self.assertEqual("genetic-1", record["algorithm"])
        self.assertEqual(body["seed"], record["seed"])
        self.assertEqual(8, record["candidates"])
        self.assertTrue(report["verification"]["valid"])
        self.assertEqual({q["id"] for q in questions[:2]}, set(report["reference"]))
        self.assertEqual(5, len(report["quality"]["metrics"]))
        self.assertAlmostEqual(1, sum(m["weight"] for m in report["quality"]["metrics"]))
        items = ref["sections"][0]["items"]
        ids = {q["questionId"] for q in items}
        self.assertIn(questions[0]["id"], ids)
        self.assertNotIn(questions[-1]["id"], ids)
        self.assertAlmostEqual(len(ids.intersection(report["reference"])) / 2,
                               report["quality"]["metrics"][4]["loss"])
        replay = teacher.post(path, body)
        self.assertEqual(generated["report"]["quality"], replay["report"]["quality"])
        second = teacher.get("/papers/" + replay["id"])
        self.assertEqual([q["versionId"] for q in items],
                         [q["versionId"] for q in second["sections"][0]["items"]])
        students[0][1].get("/papers/" + generated["id"], expect=403)
