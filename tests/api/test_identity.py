import unittest
from client import Client, PREFIX, PASSWORD


class IdentityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin = Client.login()
        cls.uid, cls.student = cls.admin.create_user("STUDENT", "user")
        cls.tid, cls.teacher = cls.admin.create_user("TEACHER", "teacher")

    def test_administration_denied(self):
        for client in (self.student, self.teacher):
            for path in ("/users", "/roles", "/system/logs", "/system/settings", "/permissions"):
                self.assertEqual("FORBIDDEN", client.get(path, expect=403)["code"])

    def test_batch_rolls_back_on_duplicate(self):
        user = {"account": PREFIX+"first", "displayName": "批量甲", "role": "STUDENT", "password": PASSWORD}
        self.admin.post("/users/import", {"users": [user, {**user, "account": "admin"}]}, expect=409)
        self.assertEqual(0, self.admin.get("/users?q="+user["account"])["total"])
        self.assertEqual(2, len(self.admin.post("/users/import", {"users": [user, {**user, "account": PREFIX+"second"}]})))

    def test_custom_role_is_scoped(self):
        grants = self.admin.get("/permissions")
        def grant(code):
            return next(g["id"] for g in grants if g["code"] == code)
        role = {"code": PREFIX.upper()+"OPS", "name": "值班"+PREFIX, "kind": "ADMIN",
                "permissions": [grant("user.manage"), grant("log.read")]}
        self.admin.post("/roles", {**role, "permissions": [grant("exam.take")]}, expect=403)
        self.admin.post("/roles", role)
        _, ops = self.admin.create_user(role["code"], "operator")
        ops.get("/users")
        ops.get("/system/settings", expect=403)
        ops.post("/users", {"account": PREFIX+"root", "password": PASSWORD, "displayName": "越权", "role": "ADMIN"}, expect=403)
        self.admin.post("/roles", {**role, "version": 0, "permissions": [grant("log.read")]})
        ops.get("/users", expect=403)
        self.assertGreater(ops.get("/system/logs")["total"], 0)

    def test_settings_require_current_version(self):
        row = next(s for s in self.admin.get("/system/settings") if s["configKey"] == "timezone")
        path = "/system/settings/timezone"
        value = {"value": row["configValue"], "version": row["version"]}
        self.admin.put(path, {**value, "value": "invalid"}, expect=400)
        self.admin.put(path, value)
        self.admin.put(path, value, expect=409)

    def test_revocation_reset_and_disable(self):
        uid, user = self.admin.create_user("STUDENT", "revoke")
        path = "/users/"+uid
        self.admin.post(path+"/revoke")
        user.get("/auth/me", expect=401)
        user = Client.login(PREFIX+"revoke", PASSWORD)
        self.admin.post(path+"/reset-password", {"password": PASSWORD+"2"})
        user.get("/auth/me", expect=401)
        self.admin.post(path+"/revoke")
        user = Client.login(PREFIX+"revoke", PASSWORD+"2")
        edit = {"enabled": False, "displayName": "停用测试", "role": "STUDENT", "version": 1}
        self.admin.put(path, edit)
        user.get("/auth/me", expect=401)
        Client().post("/auth/login", {"account": PREFIX+"revoke", "password": PASSWORD+"2"}, expect=401)
        self.admin.put(path, edit, expect=409)

    def test_no_credentials_in_administration(self):
        for url in ["/users", "/system/logs?type=login", "/system/logs", "/system/overview"]:
            body = str(self.admin.get(url))
            for text in (PASSWORD, "passwordHash", "refreshHash", "accessToken"):
                self.assertNotIn(text, body)


if __name__ == "__main__":
    unittest.main()
