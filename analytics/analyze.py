"""Analyse DineDash order data and save charts plus a short report.

Reads orders.csv, order_items.csv and tickets.csv (from generate_sample_data.py or
export_orders.sql) and writes PNG charts and report.md to the output folder.

    python analyze.py --data data --out results
"""
import argparse
import csv
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path
from statistics import mean, median

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402

BRAND = "#f2541b"
GREY = "#9ca3af"
DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]


def read(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f))


def ts(s):
    return datetime.fromisoformat(s) if s else None


def minutes(a, b):
    return (b - a).total_seconds() / 60


def style(ax, title, xlabel="", ylabel=""):
    ax.set_title(title, loc="left", fontsize=13, fontweight="bold")
    ax.set_xlabel(xlabel)
    ax.set_ylabel(ylabel)
    ax.spines[["top", "right"]].set_visible(False)
    ax.grid(axis="y", alpha=0.3)


def save(fig, out, name):
    fig.tight_layout()
    fig.savefig(out / name, dpi=150)
    plt.close(fig)
    return name


def analyse(data, out):
    orders = read(data / "orders.csv")
    items = read(data / "order_items.csv")
    tickets = read(data / "tickets.csv")
    for o in orders:
        o["created"], o["paid"], o["collected"] = ts(o["created_at"]), ts(o["paid_at"]), ts(o["collected_at"])
    for t in tickets:
        t["queued"], t["ready"], t["done"] = ts(t["queued_at"]), ts(t["ready_at"]), ts(t["collected_at"])
    paid = [o for o in orders if o["paid"]]
    paid_ids = {o["order_id"] for o in paid}
    open_days = len({o["created"].date() for o in orders})
    charts, facts = [], {}

    # 1. Peak hours: average orders per 15-minute window.
    windows = Counter(o["created"].hour * 4 + o["created"].minute // 15 for o in orders)
    x = np.arange(min(windows), max(windows) + 1)
    y = np.array([windows.get(i, 0) / open_days for i in x])
    fig, ax = plt.subplots(figsize=(10, 4))
    ax.bar(x, y, color=[BRAND if v >= np.percentile(y, 80) else GREY for v in y], width=0.85)
    ax.set_xticks(x[::4], [f"{i // 4:02d}:00" for i in x[::4]])
    style(ax, "Peak hours — average orders per 15 minutes", "Time of day", "Orders")
    charts.append(save(fig, out, "peak_hours.png"))
    peak = int(x[y.argmax()])
    facts["peak"] = f"{peak // 4:02d}:{peak % 4 * 15:02d}"
    facts["peak_orders"] = y.max()
    lunch = sum(1 for o in orders if o["created"].hour in (12, 13))
    facts["lunch_share"] = lunch / len(orders)

    # 2. Day-of-week demand.
    by_day = Counter(o["created"].weekday() for o in orders)
    day_count = Counter(d.weekday() for d in {o["created"].date() for o in orders})
    days = sorted(by_day)
    fig, ax = plt.subplots(figsize=(7, 4))
    ax.bar([DAYS[d] for d in days], [by_day[d] / day_count[d] for d in days], color=BRAND)
    style(ax, "Average orders per day of week", "", "Orders")
    charts.append(save(fig, out, "day_of_week.png"))

    # 3. Food popularity (paid orders only).
    pop = Counter()
    revenue = Counter()
    for i in items:
        if i["order_id"] in paid_ids:
            pop[i["item_name"]] += int(i["quantity"])
            revenue[i["item_name"]] += int(i["quantity"]) * float(i["unit_price"])
    names = [n for n, _ in pop.most_common()][::-1]
    fig, ax = plt.subplots(figsize=(8, 5))
    ax.barh(names, [pop[n] for n in names], color=BRAND)
    style(ax, "Food popularity — portions sold", "Portions")
    ax.grid(axis="x", alpha=0.3)
    ax.grid(axis="y", visible=False)
    charts.append(save(fig, out, "food_popularity.png"))
    facts["top_items"] = pop.most_common(3)
    facts["top_revenue"] = revenue.most_common(1)[0]

    # 4. Counter utilisation: tickets per hour per counter.
    counters = sorted({t["counter_name"] for t in tickets})
    hours = list(range(min(t["queued"].hour for t in tickets), max(t["queued"].hour for t in tickets) + 1))
    load = defaultdict(Counter)
    for t in tickets:
        load[t["counter_name"]][t["queued"].hour] += 1
    fig, ax = plt.subplots(figsize=(10, 4))
    w = 0.8 / len(counters)
    for k, c in enumerate(counters):
        ax.bar(np.array(hours) + k * w - 0.4 + w / 2, [load[c][h] / open_days for h in hours], w, label=c,
               color=[BRAND, "#374151", GREY, "#fbbf24"][k % 4])
    ax.set_xticks(hours, [f"{h:02d}:00" for h in hours])
    ax.legend(frameon=False)
    style(ax, "Counter utilisation — tickets per hour", "Hour", "Tickets per day")
    charts.append(save(fig, out, "counter_utilisation.png"))
    facts["busiest_counter"] = max(counters, key=lambda c: sum(load[c].values()))

    # 5. Preparation time per counter, rush vs off-peak.
    prep = {c: {"rush": [], "off": []} for c in counters}
    for t in tickets:
        if t["ready"]:
            prep[t["counter_name"]]["rush" if t["queued"].hour in (12, 13) else "off"].append(minutes(t["queued"], t["ready"]))
    fig, ax = plt.subplots(figsize=(8, 4))
    xi = np.arange(len(counters))
    ax.bar(xi - 0.2, [median(prep[c]["off"]) for c in counters], 0.4, label="Off-peak", color=GREY)
    ax.bar(xi + 0.2, [median(prep[c]["rush"]) for c in counters], 0.4, label="Lunch rush (12–2)", color=BRAND)
    ax.set_xticks(xi, counters)
    ax.legend(frameon=False)
    style(ax, "Median preparation time per counter", "", "Minutes")
    charts.append(save(fig, out, "prep_time.png"))
    facts["prep"] = {c: (median(prep[c]["off"]), median(prep[c]["rush"])) for c in counters}

    # 6. Waiting time: order placed → food collected, by channel.
    wait = defaultdict(list)
    for o in paid:
        if o["collected"]:
            wait[o["channel"]].append(minutes(o["created"], o["collected"]))
    fig, ax = plt.subplots(figsize=(8, 4))
    bins = np.linspace(0, np.percentile([v for vs in wait.values() for v in vs], 98), 30)
    for ch, colour in (("WALK_IN", GREY), ("ONLINE", BRAND)):
        ax.hist(wait[ch], bins=bins, alpha=0.7, label=ch.replace("_", "-").title(), color=colour)
    ax.legend(frameon=False)
    style(ax, "Total time from order to collection", "Minutes", "Orders")
    charts.append(save(fig, out, "waiting_time.png"))
    facts["wait"] = {ch: (mean(v), np.percentile(v, 90)) for ch, v in wait.items()}

    # 7. Simple demand forecast: same-weekday average per 15-minute window, checked on the last week.
    dates = sorted({o["created"].date() for o in orders})
    test_dates = dates[-6:]
    train = [o for o in orders if o["created"].date() not in test_dates]
    profile = defaultdict(list)
    per_day = defaultdict(Counter)
    for o in orders:
        per_day[o["created"].date()][o["created"].hour * 4 + o["created"].minute // 15] += 1
    for d in {o["created"].date() for o in train}:
        for wnd in x:
            profile[(d.weekday(), wnd)].append(per_day[d][wnd])
    errors, actual_last, pred_last = [], None, None
    for d in test_dates:
        actual = np.array([per_day[d][wnd] for wnd in x])
        pred = np.array([mean(profile[(d.weekday(), wnd)]) if profile[(d.weekday(), wnd)] else 0 for wnd in x])
        errors.extend(np.abs(actual - pred))
        actual_last, pred_last, last_day = actual, pred, d
    fig, ax = plt.subplots(figsize=(10, 4))
    ax.plot(x, actual_last, color=GREY, label="Actual", marker="o", ms=3)
    ax.plot(x, pred_last, color=BRAND, label="Forecast", lw=2)
    ax.set_xticks(x[::4], [f"{i // 4:02d}:00" for i in x[::4]])
    ax.legend(frameon=False)
    style(ax, f"Demand forecast vs actual — {last_day:%a %d %b}", "Time of day", "Orders per 15 min")
    charts.append(save(fig, out, "forecast.png"))
    facts["mae"] = float(np.mean(errors))

    facts.update(orders=len(orders), paid=len(paid), days=open_days,
                 cancel_rate=1 - len(paid) / len(orders),
                 online_share=sum(o["channel"] == "ONLINE" for o in orders) / len(orders),
                 revenue=sum(float(o["total_amount"]) for o in paid))
    return charts, facts


def report(charts, facts, out, source):
    lines = [
        "# DineDash — Order Analytics",
        "",
        f"Data: `{source}` · {facts['orders']:,} orders over {facts['days']} trading days.",
        "",
        "> If this was run on generate_sample_data.py output, the numbers are simulated, not measured in the canteen.",
        "",
        "## Key findings",
        "",
        f"- **Peak window:** {facts['peak']}, averaging {facts['peak_orders']:.0f} orders per 15 minutes. "
        f"{facts['lunch_share']:.0%} of all orders arrive between 12:00 and 14:00.",
        f"- **Busiest counter:** {facts['busiest_counter']}.",
        "- **Top items:** " + ", ".join(f"{n} ({q:,})" for n, q in facts["top_items"])
        + f". Highest revenue: {facts['top_revenue'][0]} (₹{facts['top_revenue'][1]:,.0f}).",
        "- **Preparation time (median, off-peak → lunch rush):** "
        + "; ".join(f"{c} {a:.1f} → {b:.1f} min" for c, (a, b) in facts["prep"].items()) + ".",
        "- **Order to collection (mean / 90th percentile):** "
        + "; ".join(f"{ch.replace('_', '-').title()} {m:.1f} / {p:.1f} min" for ch, (m, p) in facts["wait"].items()) + ".",
        f"- **Channel mix:** {facts['online_share']:.0%} online, {1 - facts['online_share']:.0%} walk-in. "
        f"Cancellation rate {facts['cancel_rate']:.1%}.",
        f"- **Revenue:** ₹{facts['revenue']:,.0f} from {facts['paid']:,} paid orders.",
        f"- **Forecast:** a same-weekday average per 15-minute window predicts the held-out last week "
        f"with a mean absolute error of {facts['mae']:.1f} orders per window.",
        "",
        "## What this means for the canteen",
        "",
        "- Staff the busiest counter and billing more heavily from 12:00 to 14:00; the rest of the day needs far less.",
        "- Preparation slows sharply in the rush, so pickup-slot capacity should be lower for 12:00–14:00 slots.",
        "- The forecast is good enough to plan how much of the top items to prepare before lunch.",
        "",
        "## Charts",
        "",
    ]
    lines += [f"![{c}]({c})" for c in charts]
    (out / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    here = Path(__file__).parent
    ap.add_argument("--data", default=str(here / "data"))
    ap.add_argument("--out", default=str(here / "results"))
    a = ap.parse_args()
    out = Path(a.out)
    out.mkdir(exist_ok=True)
    charts, facts = analyse(Path(a.data), out)
    report(charts, facts, out, Path(a.data).name)
    print(f"Wrote {len(charts)} charts and report.md to {out}")
