# DineDash — Order Analytics

Data: `data` · 8,843 orders over 18 trading days.

> If this was run on generate_sample_data.py output, the numbers are simulated, not measured in the canteen.

## Key findings

- **Peak window:** 12:30, averaging 38 orders per 15 minutes. 56% of all orders arrive between 12:00 and 14:00.
- **Busiest counter:** Snacks & Juice.
- **Top items:** Veg Meals (2,915), Masala Dosa (2,654), Chicken Biryani (2,319). Highest revenue: Chicken Biryani (₹278,280).
- **Preparation time (median, off-peak → lunch rush):** Meals 4.1 → 7.2 min; Snacks & Juice 2.6 → 4.6 min; South Indian 6.6 → 11.6 min.
- **Order to collection (mean / 90th percentile):** Online 21.2 / 29.5 min; Walk-In 11.1 / 16.6 min.
- **Channel mix:** 45% online, 55% walk-in. Cancellation rate 2.5%.
- **Revenue:** ₹907,236 from 8,622 paid orders.
- **Forecast:** a same-weekday average per 15-minute window predicts the held-out last week with a mean absolute error of 3.1 orders per window.

## What this means for the canteen

- Staff the busiest counter and billing more heavily from 12:00 to 14:00; the rest of the day needs far less.
- Preparation slows sharply in the rush, so pickup-slot capacity should be lower for 12:00–14:00 slots.
- The forecast is good enough to plan how much of the top items to prepare before lunch.

## Charts

![peak_hours.png](peak_hours.png)
![day_of_week.png](day_of_week.png)
![food_popularity.png](food_popularity.png)
![counter_utilisation.png](counter_utilisation.png)
![prep_time.png](prep_time.png)
![waiting_time.png](waiting_time.png)
![forecast.png](forecast.png)
