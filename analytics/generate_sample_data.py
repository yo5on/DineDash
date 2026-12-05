"""Generate realistic sample canteen data in the same shape as the DineDash database.

The real system has not run with students yet, so this lets the analysis be built and
tested now. The CSV columns match export_orders.sql, so real data can replace it later.

    python generate_sample_data.py --days 20 --seed 7
"""
import argparse
import csv
import random
import string
from datetime import datetime, timedelta
from pathlib import Path

COUNTERS = {1: "South Indian", 2: "Meals", 3: "Snacks & Juice"}
MENU = [  # id, counter, name, price, relative popularity
    (1, 1, "Masala Dosa", 50, 9), (2, 1, "Idli Vada", 40, 6), (3, 1, "Pongal", 45, 3),
    (4, 2, "Veg Meals", 70, 10), (5, 2, "Chicken Biryani", 120, 8), (6, 2, "Curd Rice", 40, 4),
    (7, 3, "Samosa", 15, 7), (8, 3, "Puff", 20, 5), (9, 3, "Fresh Lime", 25, 6), (10, 3, "Tea", 12, 8),
]
# Orders per 15-minute window across the day: a small breakfast bump, a sharp lunch peak, an evening snack bump.
WINDOWS = {8: 4, 9: 6, 10: 5, 11: 9, 12: 40, 13: 34, 14: 8, 15: 7, 16: 12, 17: 6}
PREP_MIN = {1: (4, 9), 2: (2, 6), 3: (1, 4)}  # minutes from QUEUED to READY per counter


def token(rng, used):
    while True:
        t = "".join(rng.choices(string.ascii_uppercase + string.digits, k=6))
        if t not in used:
            used.add(t)
            return t


def generate(days, seed, start):
    rng = random.Random(seed)
    orders, items, tickets, used = [], [], [], set()
    order_id = ticket_id = 0
    for d in range(days):
        day = start + timedelta(days=d)
        if day.weekday() == 6:  # canteen closed on Sundays
            continue
        busy = 0.6 if day.weekday() == 5 else 1.0
        for hour, per_window in WINDOWS.items():
            for quarter in range(4):
                for _ in range(max(0, round(rng.gauss(per_window * busy, per_window * 0.25)))):
                    order_id += 1
                    created = day.replace(hour=hour, minute=quarter * 15) + timedelta(seconds=rng.randint(0, 899))
                    channel = "ONLINE" if rng.random() < 0.45 else "WALK_IN"
                    lines = {}
                    for _ in range(rng.choice([1, 1, 2, 2, 3])):
                        m = rng.choices(MENU, weights=[x[4] for x in MENU])[0]
                        lines[m[0]] = lines.get(m[0], 0) + rng.choice([1, 1, 1, 2])
                    total = sum(MENU[i - 1][3] * q for i, q in lines.items())
                    cancelled = channel == "ONLINE" and rng.random() < 0.06
                    # Walk-ins pay at once; online orders are paid when the student reaches billing.
                    paid = None if cancelled else created + timedelta(minutes=rng.uniform(0.3, 1.5) if channel == "WALK_IN" else rng.uniform(2, 20))
                    done_times = []
                    for counter in sorted({MENU[i - 1][1] for i in lines}):
                        if not paid:
                            continue
                        ticket_id += 1
                        # Kitchens slow down in the lunch rush.
                        rush = 1.8 if hour in (12, 13) else 1.0
                        ready = paid + timedelta(minutes=rng.uniform(*PREP_MIN[counter]) * rush)
                        collected = ready + timedelta(minutes=rng.uniform(0.5, 6))
                        done_times.append(collected)
                        tickets.append(dict(ticket_id=ticket_id, order_id=order_id, counter_id=counter,
                                            counter_name=COUNTERS[counter], queued_at=paid.isoformat(timespec="seconds"),
                                            ready_at=ready.isoformat(timespec="seconds"), collected_at=collected.isoformat(timespec="seconds")))
                    orders.append(dict(order_id=order_id, channel=channel,
                                       status="CANCELLED" if cancelled else "COLLECTED",
                                       total_amount=total, token="" if cancelled else token(rng, used),
                                       created_at=created.isoformat(timespec="seconds"), paid_at=paid.isoformat(timespec="seconds") if paid else "",
                                       payment_method="" if cancelled else rng.choice(["UPI", "UPI", "CASH", "CARD"]),
                                       collected_at=max(done_times).isoformat(timespec="seconds") if done_times else ""))
                    for i, q in lines.items():
                        items.append(dict(order_id=order_id, menu_item_id=i, item_name=MENU[i - 1][2],
                                          counter_id=MENU[i - 1][1], counter_name=COUNTERS[MENU[i - 1][1]],
                                          quantity=q, unit_price=MENU[i - 1][3]))
    return orders, items, tickets


def write(path, rows):
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=rows[0].keys())
        w.writeheader()
        w.writerows(rows)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--days", type=int, default=20)
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--start", default="2026-11-02", help="first day, YYYY-MM-DD")
    ap.add_argument("--out", default=str(Path(__file__).parent / "data"))
    a = ap.parse_args()
    out = Path(a.out)
    out.mkdir(exist_ok=True)
    o, i, t = generate(a.days, a.seed, datetime.fromisoformat(a.start))
    write(out / "orders.csv", o)
    write(out / "order_items.csv", i)
    write(out / "tickets.csv", t)
    print(f"Wrote {len(o)} orders, {len(i)} order lines, {len(t)} tickets to {out}")
