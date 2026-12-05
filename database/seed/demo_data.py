"""Fill a running DineDash backend with demo counters, menu items, today's pickup slots and staff accounts.

Dev/demo only. Needs the dev admin from dev_users.sql. Safe to re-run: existing items are skipped.

    python database/seed/demo_data.py --url http://localhost:8080

Demo logins (all with password 12345678):
    billing@dinedash.test        BILLING_STAFF
    southindian@dinedash.test    COUNTER_STAFF (South Indian)
    meals@dinedash.test          COUNTER_STAFF (Meals)
    snacks@dinedash.test         COUNTER_STAFF (Snacks & Juice)
    student@dinedash.test        STUDENT
"""
import argparse
import json
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone

PASSWORD = "12345678"
MENU = {
    "South Indian": [("Masala Dosa", 50), ("Idli Vada", 40), ("Pongal", 45)],
    "Meals": [("Veg Meals", 70), ("Chicken Biryani", 120), ("Curd Rice", 40)],
    "Snacks & Juice": [("Samosa", 15), ("Puff", 20), ("Fresh Lime", 25), ("Tea", 12)],
}
STAFF = [
    ("Billing Desk", "billing@dinedash.test", "BILLING_STAFF", None),
    ("South Indian Counter", "southindian@dinedash.test", "COUNTER_STAFF", "South Indian"),
    ("Meals Counter", "meals@dinedash.test", "COUNTER_STAFF", "Meals"),
    ("Snacks Counter", "snacks@dinedash.test", "COUNTER_STAFF", "Snacks & Juice"),
]


class Api:
    def __init__(self, base):
        self.base, self.token = base.rstrip("/"), None

    def __call__(self, method, path, body=None, ok_conflict=False):
        req = urllib.request.Request(self.base + "/api" + path, method=method,
                                     data=json.dumps(body).encode() if body is not None else None)
        req.add_header("Content-Type", "application/json")
        if self.token:
            req.add_header("Authorization", "Bearer " + self.token)
        try:
            with urllib.request.urlopen(req) as r:
                return json.loads(r.read() or "null")
        except urllib.error.HTTPError as e:
            if ok_conflict and e.code == 409:
                return None
            raise SystemExit(f"{method} {path} failed: {e.code} {e.read().decode()}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--url", default="http://localhost:8080")
    ap.add_argument("--admin", default="raphael")
    a = ap.parse_args()
    api = Api(a.url)
    api.token = api("POST", "/auth/login", {"email": a.admin, "password": PASSWORD})["accessToken"]

    counters = {c["name"]: c["id"] for c in api("GET", "/counters")}
    for name in MENU:
        if name not in counters:
            counters[name] = api("POST", "/admin/counters", {"name": name, "active": True})["id"]

    existing = {(m["counterId"], m["name"]) for m in api("GET", "/admin/menu-items")}
    for counter, items in MENU.items():
        for name, price in items:
            if (counters[counter], name) not in existing:
                api("POST", "/admin/menu-items", {"counterId": counters[counter], "name": name, "price": price, "available": True})

    users = {u["email"] for u in api("GET", "/admin/users")}
    for full, email, role, counter in STAFF:
        if email not in users:
            api("POST", "/admin/users", {"fullName": full, "email": email, "password": PASSWORD, "role": role,
                                         "counterId": counters[counter] if counter else None})
    if "student@dinedash.test" not in users:
        api("POST", "/auth/register", {"fullName": "Demo Student", "email": "student@dinedash.test", "password": PASSWORD})

    # 15-minute slots for the rest of today (or tomorrow if it's late), 08:00-18:00 local time.
    now = datetime.now().astimezone()
    day = now if now.hour < 17 else now + timedelta(days=1)
    start = max(day.replace(hour=8, minute=0, second=0, microsecond=0), now.replace(second=0, microsecond=0) + timedelta(minutes=15 - now.minute % 15))
    end = day.replace(hour=18, minute=0, second=0, microsecond=0)
    made = 0
    for cid in counters.values():
        if not any(s["startsAt"] for s in api("GET", f"/counters/{cid}/slots")):
            made += len(api("POST", f"/admin/counters/{cid}/slots", {
                "startsAt": start.astimezone(timezone.utc).isoformat(), "endsAt": end.astimezone(timezone.utc).isoformat(),
                "slotMinutes": 15, "capacity": 20}))
    print(f"{len(counters)} counters, {sum(map(len, MENU.values()))} menu items, {len(STAFF) + 1} demo users, {made} new slots")


if __name__ == "__main__":
    main()
