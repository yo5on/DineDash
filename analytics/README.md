# DineDash Analytics

Analyses canteen order data to find peak hours, popular food, counter load, waiting times
and a simple demand forecast. Uses Python with matplotlib and numpy (no pandas needed).

## Run

```
pip install matplotlib numpy
python generate_sample_data.py      # sample data → data/ (until real data exists)
python analyze.py                   # charts + report.md → results/
```

To use real data instead, run the three queries in `export_orders.sql` against the
PostgreSQL database and save them as `data/orders.csv`, `data/order_items.csv` and
`data/tickets.csv`, then run `analyze.py`.

## Files

| File | What it does |
|------|--------------|
| `generate_sample_data.py` | Simulates 3 weeks of orders (lunch rush, slower kitchens at peak, online vs walk-in) in the database's shape |
| `export_orders.sql` | Exports real orders, order lines and counter tickets to the same CSV columns |
| `analyze.py` | Produces the charts and `results/report.md` |
| `results/` | Latest charts and report, run on the **sample** data |

## Analyses

1. **Peak hours** — average orders per 15-minute window; the top 20% windows are highlighted.
2. **Day of week** — average orders per weekday.
3. **Food popularity** — portions sold and revenue per item.
4. **Counter utilisation** — tickets per hour at each counter.
5. **Preparation time** — median queued → ready time per counter, lunch rush vs off-peak.
6. **Waiting time** — order placed → food collected, online vs walk-in.
7. **Demand forecast** — same-weekday average per 15-minute window, tested on the last held-out week
   (mean absolute error reported).

The results in `results/` come from simulated data, so they show what the analysis does,
not measured canteen behaviour.
