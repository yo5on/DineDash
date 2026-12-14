<div align="center">
<samp><b>DINEDASH</b></samp>

<samp>college canteen · order ahead · skip the queue</samp>
</div>

---

<div align="center"><samp>A web app that cuts college canteen queues: students order and pick a pickup time online, pay once at billing, and collect with a token.</samp>

<div align="center"><samp><a href="https://yo5on.github.io/DineDash/">Live site</a></samp></div></div>

---

<div align="center"><samp><b>Project Overview</b></samp></div>

<samp>Traditional canteen ordering often requires students to queue for billing and then queue again at a food counter. DineDash replaces this with one payment step and a pickup token. Each role gets its own screen: students order and track their food, billing staff take payment, counter staff work a ticket board and hand over food by token or QR code, and admins manage the menu, pickup slots and staff and see live analytics.</samp>

---

<div align="center"><samp><b>Repository</b></samp></div>

- <samp>[frontend](frontend/README.md): React 19 + Vite app, deployed to GitHub Pages.</samp>
- <samp>[backend](backend/README.md): Spring Boot 4 API on Java 21, deployed to Render.</samp>
- <samp>[database](database): PostgreSQL migrations (Flyway) and demo seed data.</samp>
- <samp>[analytics](analytics/README.md): Python analysis of order data: peak hours, popular food, counter load, waiting times.</samp>
- <samp>[docs](docs): architecture, diagrams, report, research and screenshots.</samp>

---

<div align="center"><samp><b>Remaining work</b></samp></div>

- <samp>Load the canteen menu into the hosted database (until then the live student page shows "0 dishes"): `python database/seed/demo_data.py --url https://dinedash-api-m64y.onrender.com --admin <admin email> --menu-only`.</samp>
- <samp>Review the menu items whose photo text or prices were unclear; they are left out of the seed.</samp>
- <samp>Free-tier cold starts (up to about a minute after idle) still happen because GitHub throttles the scheduled keep-awake runs; use an external uptime pinger on `/actuator/health` for a reliable fix.</samp>
- <samp>Final report, poster and presentation material in `docs/`.</samp>

---

<div align="center"><samp><b>Documentation</b></samp></div>

- <samp>[Problem Statement](Problem-Statement.md): current ordering and collection challenges.</samp>
- <samp>[Proposed Solution](Proposed-Solution.md): proposed approach.</samp>
- <samp>[Work Plan](Work-Plan.md): project activities and planning.</samp>

---

<div align="center"><samp><b>Authors</b></samp></div>

<div align="center">

<samp><a href="https://github.com/yo5on">Yoson</a> · <a href="https://github.com/RaphaelRoger">Raphael Roger</a></samp>

</div>
