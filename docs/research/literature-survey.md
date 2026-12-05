# Literature Survey — Member 2 draft

**DineDash: Demand-Aware Canteen Ordering and Real-Time Token Dispatch System**
Draft by Raphael Roger A (Member 2) for the shared literature survey.

> **Before submitting:** every source below was found online, but full author lists, page numbers and some venues still need checking at the publisher's page. Items marked **[verify]** have a detail not yet confirmed. Cite in the format your department requires (IEEE style is common).

---

## 1. Scope

The survey covers four areas the project depends on:

1. Digital ordering systems for college canteens
2. Pre-ordering, pickup slots and queue reduction
3. Real-time order status and notification
4. Demand analysis and forecasting for food service

---

## 2. Digital ordering systems for college canteens

Several projects digitise campus canteen ordering, almost all aiming to shorten queues.

- **Bari et al., 2025 (SciTePress)** describe an "intelligent" online food ordering system for a college canteen built on the MERN stack (MongoDB, Express, React, Node), with simple machine learning, and position it as a blueprint for colleges. Its flowchart shows a token that tracks the student's queue position. [1] **[verify]** the evaluation results and full author list.
- **"An approach to Cashless Canteen Mobility Solution" (IEEE Xplore)** presents a mobile ordering platform whose abstract reports reduced queue time, less staff burden and better process efficiency. [2] **[verify]** authors and conference.
- **IRJET canteen papers** (2019–2024) describe similar systems: orders sent to the kitchen before the student arrives, prepaid wallets to speed up payment [3], a virtual queue with crowd estimation and demand prediction [4], and ordering from anywhere on campus with a notification when food is ready, motivated by canteens with only two counters [5]. These are student-journal papers and their claims are rarely measured.

**Gap DineDash addresses.** These systems mostly treat the canteen as a single counter. DineDash models several food counters: one paid order is split into per-counter tickets, each counter works through its own queue, and the student collects from each counter with one token. Most also take payment in the app; DineDash keeps the existing billing counter (cash, UPI, card) and adds walk-in billing, so it fits how the canteen already works.

---

## 3. Pre-ordering, pickup slots and queue reduction

- A three-year study of **946 students at a university canteen** found that pre-ordering was adopted most by graduate female students, and that pre-ordering may **increase uncollected orders**, a source of food waste the authors had not seen reported before. [6] **[verify]** the PubMed record (PMID 33741449), title and journal.
- A **simulation case study of campus dining** (ASEE) found the pickup counter was the bottleneck and that changing the process, without extra staff or capacity, substantially reduced waiting time and queue length. [7]
- **Boston College** trialled pre-orders up to six days ahead, with pickup from 30 minutes after ordering at a separate window that avoids the order queue (trade press, single venue, not a measured study). [8]
- **Little's law** (L = λW) links the average number of people in a queue (L), the arrival rate (λ) and the average time each spends waiting (W). [9] At a fixed arrival rate, cutting the time each student waits shortens the queue in proportion. This is the basic argument for moving ordering and payment out of the physical line.

**How DineDash uses this.**
- **Bounded pickup slots.** Each counter has slots with a fixed capacity. An order reserves a place at every counter it uses, all or nothing, so no counter is promised more orders than it can prepare in a slot.
- **Uncollected orders.** Slots tie each order to a pickup time. The admin's order history shows orders that were paid but never collected, so this waste [6] can be measured.
- **Pickup instead of billing.** Collection happens at the food counter by token, not at billing. This removes the second queue described in the project's problem statement, as in [7] and [8].

---

## 4. Real-time order status and notification

The canteen papers above notify students when food is ready [5], and a study cited in [10] reports that real-time status updates reduce waiting and raise satisfaction. **[verify]** the original study cited there.

**How DineDash uses this.**
- **Per-counter progress.** The student sees each counter's progress (Queued → Preparing → Ready → Collected) by counter name.
- **Ready alert.** The student gets a sound and a browser notification when the order is ready.
- **New-ticket alert.** Counter staff hear a tone when a new ticket arrives.

Updates currently arrive by refreshing every 4–10 seconds; pushing them over WebSockets is planned.

**QR codes** (ISO/IEC 18004) [11] let the counter confirm a pickup by scanning instead of reading out a printed bill, which the problem statement identifies as a source of delay.

---

## 5. Demand analysis and forecasting

- **Lasek, Cercone and Saunders (2016)** survey restaurant sales and demand forecasting and group the methods into statistical time-series models, regression and machine learning. [12] **[verify]** the venue.
- **Applied Computing and Informatics (2025)** compares models for daily restaurant customer counts. XGBoost gave the lowest error, and the most useful inputs were the previous day's count, exponential-smoothing outputs and holidays. [13]
- A **Bayesian / generalised additive model** study forecasts sales at a casual restaurant and at a large **staff canteen** over 20 months. [14] It is a preprint, so its peer-review status is unconfirmed.
- **Hybrid ARIMA/SARIMA with LSTM** models have been proposed to capture both linear and non-linear patterns in restaurant order history. [15]
- Comparative studies note that **exponential smoothing** is among the most common methods for short-term restaurant forecasting. [16]

**How DineDash uses this.**
- **The baseline.** DineDash's forecast is a same-weekday average per 15-minute window, essentially the simple statistical baseline these studies compare against. On simulated data it predicts a held-out week with a mean absolute error of 3.1 orders per window.
- **The next step.** With real orders, compare it against exponential smoothing and a gradient-boosted model such as XGBoost [13], adding the previous day's count and holidays as inputs. Few of these studies forecast in 15-minute windows, which is what pickup-slot capacity planning needs.

---

## 6. Summary

| Area | Common in prior work | DineDash's contribution |
|---|---|---|
| Ordering | In-app ordering and payment, single counter | Multi-counter splitting of one order into per-counter tickets, one token |
| Payment | Payment inside the app | Keeps the billing counter (cash/UPI/card) and adds walk-in billing |
| Queues | Order ahead to skip a line | Capacity-limited pickup slots reserved at every counter, all or nothing |
| Status | "Food ready" notification | Per-counter progress, ready alerts, QR hand-over |
| Analytics | Sales or customer-count forecasting, usually daily | 15-minute peak analysis, per-counter preparation and wait times, slot-level forecast |

---

## References

[1] A. Bari et al., "Deploying an Intelligent Online Food Ordering System to Optimize College Canteen Operations," SciTePress, 2025. https://www.scitepress.org/PublishedPapers/2025/136137 **[verify authors]**

[2] "An approach to Cashless Canteen Mobility Solution," IEEE Xplore, document 10692492. https://ieeexplore.ieee.org/document/10692492 **[verify authors, conference, year]**

[3] "Canteen Food Ordering System and Management," *International Research Journal of Engineering and Technology (IRJET)*, vol. 6. https://issuu.com/irjet/docs/irjet-v6i3703 **[verify authors]**

[4] Krishnan et al., "Smart Canteen," *IRJET*, 2021. https://issuu.com/irjet/docs/irjet-v8i3331 **[verify title and authors]**

[5] "Online Food Ordering System for College Canteen," *IRJET*, vol. 7, 2020. https://issuu.com/irjet/docs/irjet-v7i299 **[verify title and authors]**

[6] Study of pre-ordering at a university canteen (946 students, three years), PubMed PMID 33741449. https://www.pubmed.gov/33741449/ ; summary: https://peeref.com/works/22327771 **[verify title, authors, journal]**

[7] "Enhancing Student Learning through Simulation-Based Analysis of Campus Dining Operations: A Case Study," ASEE. https://peer.asee.org/enhancing-student-learning-through-simulation-based-analysis-of-campus-dining-operations-a-case-study.pdf **[verify authors, year]**

[8] "Boston College experiments with preorders at retail venue," *FoodService Director*. https://foodservicedirector.com/colleges-universities/boston-college-experiments-with-preorders-at-retail-venue

[9] J. D. C. Little, "A Proof for the Queuing Formula: L = λW," *Operations Research*, vol. 9, no. 3, pp. 383–387, 1961.

[10] Paper citing studies on pre-ordering and real-time status updates, EUDL, 2025. https://eudl.eu/pdf/10.4108/eai.28-4-2025.2358056 **[verify title, authors, and the original studies it cites]**

[11] ISO/IEC 18004:2015, *Information technology — Automatic identification and data capture techniques — QR Code bar code symbology specification*.

[12] A. Lasek, N. Cercone and J. Saunders, "Restaurant Sales and Customer Demand Forecasting: Literature Survey and Categorization of Methods," 2016. **[verify venue and pages]**

[13] Restaurant customer-count forecasting with XGBoost, *Applied Computing and Informatics*, 2025, doi:10.3934/aci.2025011. https://www.aimspress.com/aimspress-data/aci/2025/2/PDF/aci-05-02-011.pdf **[verify title and authors]**

[14] Restaurant and staff-canteen sales forecasting with Bayesian models, arXiv:2005.12647. https://arxiv.org/abs/2005.12647 **[verify title and authors]**

[15] Hybrid ARIMA/SARIMA and LSTM demand forecasting, AICS 2024, CEUR-WS vol. 3910. https://ceur-ws.org/Vol-3910/aics2024_p71.pdf **[verify title and authors]**

[16] Time-series sales forecasting for a casual dining restaurant in Jeddah, IEOM Saudi Arabia 2025. https://ieomsociety.org/proceedings/saudiarabia2025/446.pdf **[verify title and authors]**
