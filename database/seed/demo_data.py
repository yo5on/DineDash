"""Fill a running DineDash backend with photographed menu items, counters, today's pickup slots and staff accounts.

Dev/demo only. Needs the dev admin from dev_users.sql. Safe to re-run: items are added or updated by counter and name.

Hosted database (menu only, no demo users or slots; prompts for the admin password):

    python database/seed/demo_data.py --url https://dinedash-api-m64y.onrender.com --admin <admin email> --menu-only

Local backend (full demo: users and slots too):

    python database/seed/demo_data.py --url http://localhost:8080

Menu entries were transcribed from the canteen menu photos in the project chat.
Items whose prices or names were not legible are omitted; variable-price variants
are represented as separate items only where the board gives a clear price.

Demo logins (all with password 12345678):
    billing@dinedash.test        BILLING_STAFF
    southindian@dinedash.test    COUNTER_STAFF (South Indian)
    meals@dinedash.test          COUNTER_STAFF (Meals)
    snacks@dinedash.test         COUNTER_STAFF (Snacks & Juice)
    cafe@dinedash.test           COUNTER_STAFF (Cafe & Beverages)
    quickbites@dinedash.test     COUNTER_STAFF (Cafe Quick Bites)
    student@dinedash.test        STUDENT
"""
import argparse
import getpass
import json
import os
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone

PASSWORD = "12345678"
MENU = {
    "South Indian": [
        ("Plain Dosa", 50), ("Podi Dosa", 60), ("Ghee Dosa", 60),
        ("Egg Dosa", 70), ("Butter Dosa", 70), ("Cheese Dosa", 70),
        ("Malabar Paratha", 15), ("Chapathi", 15),
    ],
    "Meals": [
        ("Tandoori Chicken with 2 Parathas", 140),
        ("Biryani Rice with Pepper Chicken Roast", 130),
        ("Biryani Rice with Chicken Masala", 110),
        ("Biryani Rice with Kadai Paneer", 110),
        ("Biryani Rice with Veg Curry", 100),
        ("Pulav with Chicken Masala", 110),
        ("Pulav with Kadai Paneer", 110),
        ("Pulav with Veg Curry", 100),
        ("Ghee Rice with Chicken Masala", 110),
        ("Ghee Rice with Kadai Paneer", 110),
        ("Ghee Rice with Veg Curry", 100),
        ("Appam with Chicken Curry", 100), ("Appam with Veg Curry", 80),
        ("Chicken Meals", 90), ("Veg Meals", 70),
        ("Pepper Chicken Roast", 90), ("Chicken Masala", 70),
        ("Kadai Paneer", 70), ("Veg Curry", 50),
        ("Chicken Dum Biryani", 110), ("Kappa Biryani", 100),
        ("Kushka with Chicken Kondattam", 110),
        ("Kushka with Chicken Curry", 100), ("Kushka with Kadai Paneer", 90),
        ("Kushka with Veg Curry", 80),
        ("Fish Curry Meals (Dinner Menu)", 80),
        ("Chicken Meals (Dinner Menu)", 80), ("Veg Meals (Dinner Menu)", 60),
        ("Chicken Curry (Dinner Menu)", 60),
        ("Kadai Paneer (Dinner Menu)", 50), ("Veg Curry (Dinner Menu)", 40),
        ("2 Parathas with Tandoori Chicken", 130),
        ("2 Parathas with Chilly Chicken", 90),
        ("3 Chapathis with Chilly Chicken", 90),
        ("2 Parathas with Egg Curry", 70),
        ("3 Chapathis with Egg Curry", 70),
        ("Kallappam with Chicken Curry", 90),
        ("Kallappam with Egg Curry", 70), ("Kallappam with Veg Curry", 70),
        ("Battura with Chicken Curry", 100), ("Battura with Veg Curry", 80),
        ("Chole Bhature", 80),
    ],
    "Snacks & Juice": [
        ("Chicken Pasta", 90), ("Chicken Curry Dosa", 90),
        ("Chicken Stuffed Dosa", 90), ("Mushroom Stuffed Dosa", 90),
        ("Onion Stuffed Dosa", 60),
        ("French Fries", 90), ("Peri Peri French Fries", 100),
        ("Honey Chilli Potato", 110), ("Chicken Manchurian", 90),
        ("Paneer Manchurian", 90), ("Gobi Manchurian", 80),
        ("Smoked Chicken", 90), ("Chicken Lollipop", 100),
        ("Chicken Shawarma Roll", 90), ("Chicken Shawarma Plate", 120),
        ("Chilly Chicken Rice Bowl", 120), ("Chilly Veg Rice Bowl", 100),
        ("Fried Rice (Veg)", 90), ("Fried Rice (Egg)", 100),
        ("Fried Rice (Chicken)", 110), ("Noodles (Veg)", 90),
        ("Noodles (Egg)", 100), ("Noodles (Chicken)", 110),
        ("BBQ Chicken Pizza (Dinner Menu)", 100),
        ("BBQ Chicken Burger (Dinner Menu)", 80),
        ("BBQ Chicken Roll (Dinner Menu)", 70),
        ("Peri Peri Chicken Sub", 70), ("Peri Peri Paneer Sub", 60),
        ("Egg Roll (Dinner Menu)", 50),
        ("Fried Rice (Veg, Dinner Menu)", 80),
        ("Fried Rice (Egg, Dinner Menu)", 90),
        ("Fried Rice (Chicken, Dinner Menu)", 100),
        ("Noodles (Veg, Dinner Menu)", 80),
        ("Noodles (Egg, Dinner Menu)", 90),
        ("Noodles (Chicken, Dinner Menu)", 100),
    ],
    "Cafe & Beverages": [
        ("Ultra Lime", 25), ("Fresh Lime", 30), ("Mint Lime", 35),
        ("Ginger Lime", 45), ("Grape Lime", 45), ("Pineapple Lime", 55),
        ("Musambi Juice", 55), ("Musk Melon Juice", 55),
        ("Papaya Juice", 55), ("Watermelon Juice", 55),
        ("Pineapple Juice", 65), ("Pulp Grape Juice", 65),
        ("Sweet Lassi", 55), ("Mango Lassi", 75), ("Strawberry Lassi", 75),
        ("Banana Lassi", 75), ("Dry Fruit Lassi", 95),
        ("Falooda", 185), ("Wave Royal Falooda", 195),
        ("Mint Cucumber Cooler", 55), ("Detox Fruit Drink", 75),
        ("ABC Healthy Drink", 95), ("Chocolate Oat Meal", 105),
        ("Strawberry Cheese Oatmeal", 105), ("Banana Split Oatmeal", 105),
        ("Apple Cinnamon Oatmeal", 105),
        ("Black Tea", 12), ("Black Coffee", 12), ("Lemon Tea", 15),
        ("Green Tea", 20), ("Milk", 20), ("Tea", 15), ("Coffee", 20),
        ("Snacks", 15), ("Boost", 25), ("Horlicks", 25),
        ("Filter Coffee", 25), ("Ginger Tea - Milk", 25),
        ("Ginger Black Tea", 20), ("Podi Chaya", 20),
        ("Fruit Salad with Ice Cream", 135), ("Water Bottle 500 ml", 10),
        ("Water Bottle 1 L", 20), ("Buttermilk (Sambaram)", 45),
        ("Lemon Ice Tea", 75), ("Peach Ice Tea", 75),
        ("Russian Salad", 115), ("Paneer High Protein Salad", 125),
        ("Chicken Caesar High Protein Salad", 135),
    ],
    "Cafe Quick Bites": [
        ("Veggie Roll", 85), ("Paneer Roll", 95), ("Egg Roll", 85),
        ("Chicken Tikka Roll", 115), ("BBQ Chicken Roll", 105),
        ("Crispy Chicken Roll", 115), ("Egg Chicken Roll", 125),
        ("Boiled Egg Mayo Sandwich", 75),
        ("Grilled Peanut Banana Sandwich", 85),
        ("Classic Veg Sandwich", 85), ("Cheese Veg Sandwich", 95),
        ("Magic Paneer Sandwich", 95), ("Cheese Corn Delight Sandwich", 95),
        ("Classic Chicken Sandwich", 105), ("Cheese Chicken Sandwich", 115),
        ("Classic Maggi", 55), ("Veggie Maggi", 65), ("Cheese Maggi", 85),
        ("Egg Buster Maggi", 85), ("Cheese Veggie Maggi", 95),
        ("Corn Cheese Maggi", 95), ("Chicken Maggi", 105),
        ("Cheese Chicken Maggi", 115), ("BBQ Chicken Maggi", 115),
        ("Penne Red Sauce Pasta (Veg)", 105),
        ("Penne Red Sauce Pasta (Chicken)", 125),
        ("Penne White Sauce Pasta (Veg)", 115),
        ("Penne White Sauce Pasta (Chicken)", 135),
        ("Veg Steam Momo", 95), ("Veg Fried Momo", 105),
        ("Veg Fried Dragon Momo", 135), ("Paneer Tikka Momo", 125),
        ("Corn & Cheese Momo", 125), ("Chicken Steam Momo", 105),
        ("Chicken Fried Momo", 115), ("Chicken Fried Dragon Momo", 145),
        ("Chicken Cheese Momo", 125),
        ("Aloo Tikki Burger", 95), ("Chunky Paneer Burger", 115),
        ("Classic Chicken Burger", 125), ("Cheese Chicken Burger", 145),
        ("Corn Cheese Triangles", 95), ("Peri Peri Fries", 125),
        ("Mad Over Fries", 135), ("Honey Chilli Fries", 155),
        ("Chicken Cheese Pocket", 125), ("Garlic Chicken Fingers", 125),
        ("BBQ Chicken Fries", 155), ("Chicken Loaded Fries", 145),
    ],
}
STAFF = [
    ("Billing Desk", "billing@dinedash.test", "BILLING_STAFF", None),
    ("South Indian Counter", "southindian@dinedash.test", "COUNTER_STAFF", "South Indian"),
    ("Meals Counter", "meals@dinedash.test", "COUNTER_STAFF", "Meals"),
    ("Snacks Counter", "snacks@dinedash.test", "COUNTER_STAFF", "Snacks & Juice"),
    ("Cafe and Beverages Counter", "cafe@dinedash.test", "COUNTER_STAFF", "Cafe & Beverages"),
    ("Cafe Quick Bites Counter", "quickbites@dinedash.test", "COUNTER_STAFF", "Cafe Quick Bites"),
]
RETIRED_DEMO_ITEMS = {
    "South Indian": {"Masala Dosa", "Idli Vada", "Pongal"},
    "Meals": {"Chicken Biryani", "Curd Rice"},
    "Snacks & Juice": {"Samosa", "Puff", "Fresh Lime", "Tea"},
}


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
    ap.add_argument("--menu-only", action="store_true", help="sync counters and menu items without demo users or pickup slots")
    a = ap.parse_args()
    api = Api(a.url)
    admin_password = os.environ.get("DINEDASH_ADMIN_PASSWORD")
    if admin_password is None:
        admin_password = getpass.getpass("Admin password: ") if a.url.startswith("https://") else PASSWORD
    api.token = api("POST", "/auth/login", {"email": a.admin, "password": admin_password})["accessToken"]

    counters = {c["name"]: c["id"] for c in api("GET", "/counters")}
    for name in MENU:
        if name not in counters:
            counters[name] = api("POST", "/admin/counters", {"name": name, "active": True})["id"]

    existing = {(m["counterId"], m["name"]): m for m in api("GET", "/admin/menu-items")}
    for counter, items in MENU.items():
        for name, price in items:
            item = existing.get((counters[counter], name))
            if item is None:
                api("POST", "/admin/menu-items", {"counterId": counters[counter], "name": name, "price": price, "available": True})
            elif item["price"] != price or not item["available"]:
                api("PUT", f"/admin/menu-items/{item['id']}", {"counterId": counters[counter], "name": name, "price": price, "available": True})

    # Remove only the old sample placeholders from earlier versions of this demo seed.
    for counter, names in RETIRED_DEMO_ITEMS.items():
        for name in names:
            item = existing.get((counters[counter], name))
            if item and item["available"]:
                api("PUT", f"/admin/menu-items/{item['id']}", {"counterId": counters[counter], "name": name, "price": item["price"], "available": False})

    if a.menu_only:
        print(f"Menu synced: {len(counters)} counters, {sum(map(len, MENU.values()))} menu items")
        return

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
