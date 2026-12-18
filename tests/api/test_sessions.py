import os
import unittest
from concurrent.futures import ThreadPoolExecutor
from client import Client


class SessionTest(unittest.TestCase):
    def test_missing_and_malformed(self):
        Client().get("/auth/me", expect=401)
        Client("not-a-valid-token").get("/auth/me", expect=401)

    def test_wrong_password(self):
        result = Client().post("/auth/login", {"account": "admin", "password": "incorrect-credential"}, expect=401)
        self.assertEqual("LOGIN_FAILED", result["code"])

    def test_rotate_once_and_logout(self):
        ticket = Client().post("/auth/login", {"account": "admin", "password": os.environ["BOOTSTRAP_PASSWORD"]})
        def rotate(i):
            try:
                return Client().post("/auth/refresh", {"refreshToken": ticket["refreshToken"]})
            except AssertionError as exc:
                if exc.args[0][2] == 401:
                    return None
                raise
        with ThreadPoolExecutor(2) as pool:
            outcomes = list(pool.map(rotate, [0, 1]))
        self.assertEqual(sum(bool(x) for x in outcomes), 1)
        updated = next(x for x in outcomes if x)
        self.assertNotEqual(ticket["refreshToken"], updated["refreshToken"])
        admin = Client(updated["accessToken"])
        profile = admin.get("/auth/me")
        self.assertEqual("ADMIN", profile["role"])
        self.assertIsInstance(profile["id"], str)
        self.assertNotIn("passwordHash", profile)
        admin.post("/auth/logout")
        admin.get("/auth/me", expect=401)
        Client().post("/auth/refresh", {"refreshToken": updated["refreshToken"]}, expect=401)


if __name__ == "__main__":
    unittest.main()
