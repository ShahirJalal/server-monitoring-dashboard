# Server Monitoring Dashboard

A full-stack CRUD dashboard for tracking the status of applications/services deployed on a server, built with Angular, Spring Boot, and PostgreSQL, containerized with Docker, and deployed via a Jenkins pipeline.

**Live:** [dashboard.shahirjalal.com](https://dashboard.shahirjalal.com)

## Features

- Sidebar layout with Overview, Websites, Containers, Security checks, Events and
  Notifications pages, light and dark themes, and a phone-sized layout
- **Public / private apps**: visitors who aren't logged in only see apps marked
  Public (and only their events, uptime and response times); logging in shows all
- Add, edit, and delete an application (requires login), each with an optional
  public URL shown in the list
- Automated health checks every 30s, per app either a **TCP** port check or an
  **HTTP** check (`GET :port/healthPath`). HTTP checks can tell a broken app apart
  from a stopped one: an error response or a reply slower than 2s is `DEGRADED`
- "Check now" button to re-run an app's check immediately
- Overview: an incident banner, stat cards with 24h trend lines (sites up, 7-day
  uptime, average response, incidents), and a p50/p95 response-time chart over
  1h / 24h / 7d (one sample per app per minute, kept for 7 days)
- "Check all now" button
- Each site's favicon next to its name, fetched and cached (24h) by the backend so the
  page's CSP stays `img-src 'self'`; sites without one (or still on Angular's stock
  icon) get a coloured initial
- Per-app 24h status strip (48 half-hour blocks), 7-day uptime %, and last response time
- Status history per application and a "Recent events" feed across all apps, each
  event recording what the check saw (e.g. `HTTP 503 in 2410ms`)
- Push notifications (via ntfy.sh) when a tracked app's status changes
- Host metrics: CPU / memory / disk / uptime for the server this is deployed on,
  with a warning banner when disk usage gets high
- Docker containers grouped by Compose project, filterable to untracked or
  missing-healthcheck projects, with a **Track** button that pre-fills the Add form
- Server health checks: database ports exposed on all interfaces, containers
  without (or failing) healthchecks, pending Ubuntu updates, reclaimable Docker
  build cache, disk usage
- Notification status: a banner when ntfy alerts are off, and a test-alert button
  when they're on
- Search (press `/`) and filter the website list by status and domain
- Session-based login for a single admin account, backing all writes
- REST API with full CRUD, validated request bodies, and JSON error responses
- Status badges (`RUNNING` / `DEGRADED` / `STOPPED` / `UNKNOWN`)
- Toast notifications for add/edit/delete/login feedback
- Dockerized frontend (Nginx) and backend (Spring Boot)
- Docker Compose orchestration with PostgreSQL
- Nginx reverse proxy for `/api`
- Jenkins CI/CD pipeline for build, test, and deploy

---

## Tech Stack

### Frontend
- Angular 18 (standalone components)
- Hand-written CSS design system (`src/styles.css`), no UI framework
- TypeScript

### Backend
- Java 17
- Spring Boot 3.5 (Web, Data JPA, Validation, Security, Actuator)
- Lombok

### Database
- PostgreSQL 16

### DevOps
- Docker / Docker Compose
- Nginx
- Jenkins
- Cloudflare Tunnel (public ingress, no port forwarding)
- Self-hosted on an Ubuntu home server

---

## Architecture

```
                   Internet
                      │
                      ▼
               Cloudflare Tunnel
          ┌───────────┴─────────────┐
dashboard.shahirjalal.com    dashboard.shahirjalal.dev
     (public, anyone)        (admin, behind Cloudflare Access)
          │                         │
          ▼                         ▼
 frontend-public :4210         frontend :4200
 (Nginx, GET only)             (Nginx)
          │ /api                    │ /api
          ▼                         ▼
 backend-public                backend :8081
 (profile "public",            (admin login, health checks,
  read-only)                    Docker socket, host metrics)
          │                         │
          ▼                         ▼
     role dashboard_public    role monitoring
     (SELECT, row-level             │
      security)                     │
          └──────────┬──────────────┘
                     ▼
            PostgreSQL :5433
```

See [Public status page](#public-status-page) for how the two halves are kept apart.

---

## Project Structure

```
server-monitoring-dashboard
│
├── backend/            Spring Boot REST API
├── frontend/           Angular app
├── docker-compose.yml  Local/prod orchestration (postgres + backend + frontend)
└── Jenkinsfile         CI/CD pipeline (build jars, build frontend, redeploy via compose)
```

---

## API Reference

Base path: `/api/applications`. `GET` is public but only returns apps marked
`publicVisible` to visitors (a private app answers `404`); `POST`/`PUT`/`DELETE`
require login (see [Authentication](#authentication)).

| Method | Path                    | Description                              |
|--------|--------------------------|-------------------------------------------|
| GET    | `/api/applications`      | List all applications                     |
| POST   | `/api/applications`      | Create an application                     |
| GET    | `/api/applications/{id}` | Get an application by ID                  |
| PUT    | `/api/applications/{id}` | Update an application                     |
| DELETE | `/api/applications/{id}` | Delete an application                     |

Application payload:

```json
{
  "name": "string (required)",
  "description": "string",
  "url": "string (optional, http:// or https://)",
  "publicVisible": "boolean (optional, default false)",
  "port": "number (required, 1-65535)",
  "checkType": "TCP | HTTP (optional, default TCP)",
  "healthPath": "string (HTTP only, e.g. /api/health)",
  "healthyStatusCodes": "string (HTTP only, e.g. 401,403; blank = any 2xx/3xx)",
  "status": "RUNNING | STOPPED | UNKNOWN (optional -- the health check owns this after creation)"
}
```

Errors are returned as JSON (`{ "status", "error", "message", "fieldErrors" }`) with
the matching HTTP status: `400` for validation failures, `401`/`403` for auth, `404`
for a missing application.

Auth endpoints, base path `/api/auth`:

| Method | Path            | Description                          |
|--------|------------------|---------------------------------------|
| POST   | `/api/auth/login`  | Log in, starts a session               |
| POST   | `/api/auth/logout` | Log out, ends the session              |
| GET    | `/api/auth/me`      | Current logged-in user, or 401         |

History and system endpoints (all require login except history, which follows the
same public-read rule as the rest of `/api/applications`):

| Method | Path                              | Description                          |
|--------|------------------------------------|---------------------------------------|
| GET    | `/api/applications/{id}/history`   | Last 20 status changes for an app     |
| GET    | `/api/applications/{id}/favicon`   | The site's favicon, or 404 if it has none |
| GET    | `/api/applications/uptime`         | 7-day uptime + 24h strip per app      |
| GET    | `/api/applications/events?hours=&limit=` | Status changes, newest first (max 168h / 500) |
| GET    | `/api/applications/response-times?range=1h\|24h\|7d` | p50/p95 buckets + slowest apps |
| POST   | `/api/applications/check-all`      | Run every check now (login)           |
| POST   | `/api/applications/{id}/check`     | Run one app's check now (login)       |
| GET    | `/api/system/metrics`              | Host CPU / memory / disk / uptime     |
| GET    | `/api/system/containers`           | Every Docker container on the host    |

---

## Authentication

A single admin account guards create/update/delete; the list itself stays public
so the dashboard can be shared as a read-only status page.

- Configured via `ADMIN_USERNAME` / `ADMIN_PASSWORD` env vars. Docker Compose
  has no default password and refuses to start without one (see
  [.env.example](.env.example)). In production they live in
  `~/server-monitoring-dashboard.env` on the server, outside the Jenkins
  workspace, and the Jenkinsfile loads that file before deploying.
- `CORS_ALLOWED_ORIGINS` must include the public domain: the browser's `Origin`
  is checked even through the Nginx proxy, and a missing entry makes every login
  fail with `403 Invalid CORS request`. The compose default includes it.
- Session-cookie based (not JWT): `/api/auth/login` starts a server session,
  `/api/auth/logout` ends it.
- CSRF protection via Spring Security's cookie pattern (`XSRF-TOKEN` cookie +
  `X-XSRF-TOKEN` header), which Angular's `HttpClient` handles automatically.
- Works without CORS complexity because both dev (`ng serve`'s proxy) and prod
  (Nginx) put the frontend and `/api` on the same origin -- see
  [DEPLOYMENT.md](DEPLOYMENT.md) section 7.

---

## Public status page

The portfolio link (`dashboard.shahirjalal.com`) serves a separate, read-only
copy of the dashboard, so visitors see real data without being anywhere near
the admin side:

- **Its own containers.** `backend-public` runs the same jar with the `public`
  Spring profile: only `GET /api/applications/**` and `/actuator/health` exist,
  everything else is a `404`. No login, no scheduled jobs, no host mounts or
  Docker socket. `frontend-public` is the same Angular build with a
  `config.json` that turns on public mode (no login button or admin pages), and
  its Nginx refuses anything but `GET` on `/api`.
- **A read-only database role.** On startup the admin backend creates
  `dashboard_public` (password from `PUBLIC_DB_PASSWORD`). It can only `SELECT`,
  and Postgres row-level security limits it to apps marked `publicVisible` and
  their history, so even a bug in the public backend can't read private apps or
  write anything.
- **Locked-down containers.** Read-only filesystems, all Linux capabilities
  dropped except what Nginx needs to start, memory limits, and internal Docker
  networks with no route to the internet. Port `4210` is bound to `127.0.0.1`
  for the Cloudflare Tunnel only.
- Visitors also never get ports, check paths or other check settings: the API
  returns a trimmed view of each app to anyone who isn't logged in.

The admin dashboard (`dashboard.shahirjalal.dev`, port `4200`) sits behind
Cloudflare Access.

---

## System Monitoring & Alerting

Beyond tracking individual applications, the dashboard can see the host it's
deployed on:

- **Host metrics** (`/api/system/metrics`) are read straight from a bind-mounted
  host `/proc` (CPU, memory, uptime) and host `/` (disk usage) -- no metrics
  agent/library, just parsing the same files `top`/`df` read. If those mounts
  aren't present (e.g. local dev), every field just comes back `null` instead of
  erroring.
- **Docker containers** (`/api/system/containers`) come from a hand-rolled client
  that talks to `/var/run/docker.sock` directly over a Unix domain socket (no
  Docker SDK dependency) -- lists every container on the host, not just this
  app's own three.
- **Alerts**: on every status change (except the very first check on a new app),
  the backend pushes a notification to an [ntfy.sh](https://ntfy.sh) topic if
  `NTFY_TOPIC` is set. Free, no signup -- pick a private topic name, subscribe to
  it in the ntfy app, done.

**These three all require real host access**, configured in `docker-compose.yml`:

```yaml
volumes:
  - /proc:/host/proc:ro
  - /var/lib/update-notifier:/host/update-notifier:ro
  - /var/run/docker.sock:/var/run/docker.sock:ro
```

The update-notifier directory provides the pending-updates count, and since it
lives on `/` it also gives disk usage, so the backend no longer needs the whole
host filesystem mounted. The Docker socket is still a real trust boundary, not a
minor config detail: even mounted read-only, it lets a compromised backend
container inspect any container on the box via the Docker API. If you'd rather not grant
that, comment out those three lines and the corresponding environment variables
-- host metrics and the container list just come back empty, everything else
(application tracking, health checks, auth) works exactly the same.

---

## Run locally with Docker

The backend image copies a **pre-built jar** rather than building it inside the container, so the jar must exist before running Compose.

```bash
# 1. Build the backend jar
cd backend
./mvnw clean package -DskipTests
cd ..

# 2. Copy .env.example to .env and set ADMIN_PASSWORD and PUBLIC_DB_PASSWORD
#    (both required -- compose won't start without them)
cp .env.example .env

# 3. Build and start everything
docker compose up --build
```

| Service  | URL                          |
|----------|-------------------------------|
| Frontend | http://localhost:4200         |
| Public status page | http://localhost:4210 |
| Backend  | http://localhost:8081/api     |
| Postgres | localhost:5433 (db `monitoring`) |

Log in at `http://localhost:4200/login` with the admin credentials above to add,
edit, or delete applications.

---

## Run locally without Docker (development)

**Postgres** — run it however you like, just make sure it's reachable at the URL below (or override via env vars).

**Backend**

```bash
cd backend
./mvnw spring-boot:run
```

Runs on `http://localhost:8081`. Defaults (overridable via env vars) come from [application.properties](backend/src/main/resources/application.properties):

| Variable                      | Default                                         |
|--------------------------------|--------------------------------------------------|
| `SPRING_DATASOURCE_URL`        | `jdbc:postgresql://localhost:5433/monitoring`     |
| `SPRING_DATASOURCE_USERNAME`   | `monitoring`                                     |
| `SPRING_DATASOURCE_PASSWORD`   | `monitoring123`                                  |
| `ADMIN_USERNAME`               | `admin`                                          |
| `ADMIN_PASSWORD`               | `admin123`                                       |
| `CORS_ALLOWED_ORIGINS`         | `http://localhost:4200`                          |
| `HEALTH_CHECK_INTERVAL_MS`     | `30000`                                          |
| `HEALTH_CHECK_HOST`            | `localhost` (compose: `host.docker.internal`)    |
| `HEALTH_CHECK_TIMEOUT_MS`      | `2000` (connect timeout; none = `STOPPED`)       |
| `HEALTH_CHECK_HTTP_TIMEOUT_MS` | `5000` (no HTTP reply in time = `DEGRADED`)      |
| `HEALTH_CHECK_SLOW_MS`         | `2000` (slower HTTP reply = `DEGRADED`)          |
| `NTFY_TOPIC`                   | *(blank -- alerting disabled)*                   |
| `HOST_PROC_PATH`               | `/host/proc`                                     |
| `HOST_ROOT_PATH`               | `/host/root` (any dir on the host's `/`, for disk usage) |
| `UPDATES_FILE`                 | `/host/update-notifier/updates-available`        |
| `DOCKER_SOCKET_PATH`           | `/var/run/docker.sock`                           |

**Frontend**

```bash
cd frontend
npm install
npm start
```

Runs on `http://localhost:4200` and proxies `/api` to `http://localhost:8081` via [proxy.conf.json](frontend/proxy.conf.json).

---

## CI/CD

The [Jenkinsfile](Jenkinsfile) runs on a `home-server` agent and, on each build:

1. Checks out the repo
2. Builds the backend jar (`mvnw clean package -DskipTests`)
3. Runs backend tests (`mvnw test`)
4. Installs and builds the frontend (`npm install && npm run build`)
5. Runs frontend tests (`ng test --no-watch --browsers=ChromeHeadless` -- needs
   Chrome/Chromium on the agent)
6. Redeploys via `docker compose down && docker compose up --build -d`

The `home-server` agent is an Ubuntu box running the Docker Compose stack directly; a Cloudflare Tunnel exposes it without opening any inbound ports: the public status page at [dashboard.shahirjalal.com](https://dashboard.shahirjalal.com), and the admin dashboard at `dashboard.shahirjalal.dev` behind Cloudflare Access.

---

## Future Improvements

- Multi-user accounts (currently a single shared admin login)
- Per-container CPU/memory stats (the container list currently shows state/status
  only, not resource usage)
- A proper uptime graph (history is recorded and shown as a list; a visual
  timeline would read faster than text)
- Alert channels beyond ntfy (Discord/Telegram/email)
