# Subscription Tracker

## Team development setup

Use Docker Compose to run the frontend, backend, and development database together. Docker provides Node.js, Java, PostgreSQL, and the build tools, so you do not need to install them separately to run the project. A separate test database is available when needed.

| Component | Stack |
| --- | --- |
| Frontend | React, TypeScript, Vite, Node.js 24 |
| Backend | Java 25, Spring Boot 4.1.1, Maven Wrapper |
| Database | PostgreSQL 17, stored in a persistent Docker volume |
| Email (local) | Mailpit, which catches every email the app sends |

This configuration is for local development.

### What the app does

Signed-in users track their subscriptions in one place:

- **Dashboard**: monthly and yearly spend, active subscription count, next renewal, and the subscription list. Subscriptions are added by hand or from charges found on a linked bank.
- **Analytics**: spending trend and category breakdown.
- **Profile**: name, email, phone, password, and account deletion.
- **Settings**: light, dark, or system theme, notification emails, and linked banks.
- **AI assistant**: a chat helper on every signed-in page that answers questions about the user's subscriptions.

### Feature docs

| Doc | Covers |
| --- | --- |
| [Registration](docs/Registration.md) | Creating an account: request format, validation rules, password hashing |
| [Login and Sessions](docs/Login-and-Sessions.md) | Signing in and out, the session cookie, protected pages |
| [Password Reset](docs/Password-Reset.md) | Forgot-password and change-password flows |
| [Profile and Notifications](docs/Profile-and-Notifications.md) | Profile and Settings pages, email change, account deletion, dark mode, notification emails |
| [Plaid Sandbox](docs/Plaid-Sandbox.md) | Bank linking and the subscriptions API |
| [AI Assistant](docs/AI-Assistant.md) | The chat helper, its Groq API key, and what data it sends |

Class documents (charter, plan, requirements, architecture, test documents, user guide) are linked from the files in [docs](docs).

## 1. Install the prerequisites

- [Git](https://git-scm.com/downloads).
- [Docker Desktop](https://docs.docker.com/get-started/get-docker/), which includes Docker Compose. On Windows, follow the [Windows installation instructions](https://docs.docker.com/desktop/setup/install/windows-install/), enable the required WSL 2 support, and use Linux containers. On Linux, Docker Engine with the Compose plugin is also an option.
- An editor such as VS Code.

Start Docker Desktop and wait for its engine to be ready. Open a terminal and check:

```sh
git --version
docker version
docker compose version
```

`docker version` should show both Client and Server information. If it cannot connect to the server, make sure Docker Desktop is running.

## 2. Clone the repository

```sh
git clone https://github.com/Mitchelljones22/HearForTheVibes.git
cd HearForTheVibes
```

If you already cloned the repository, use that existing folder. Open it in your editor. Run all Docker Compose commands below from this root folder, which contains `compose.yaml`, `frontend`, and `backend`.

## 3. Start the project

Before the first start, create your local settings from the repository root:

```sh
cp .env.sample .env
```

In Windows PowerShell, use `Copy-Item .env.sample .env`. Set both database passwords in `.env` before initializing fresh databases. The Plaid and Groq keys are optional: without them the app still runs, but bank linking and the AI assistant say they are unavailable. See [Plaid Sandbox](docs/Plaid-Sandbox.md#setup-each-developer) and [AI Assistant](docs/AI-Assistant.md#setup) to get keys. Git ignores `.env` and other `.env.*` files except `.env.sample`. Keep real credentials in the ignored file.

`DATABASE_URL` is the full JDBC connection URL passed directly to the backend. The sample connects to the local Docker database. `DATABASE_NAME` tells PostgreSQL which local database to create. If you change that name, also update the database name at the end of `DATABASE_URL`. If you already have a `.env` from an earlier version, add the `DATABASE_URL` entry from `.env.sample` and match it to your database name.

If you already have a PostgreSQL volume, keep its existing credentials in `.env`. Changing the file does not rotate a password stored in PostgreSQL. To change that password, run an explicit `ALTER ROLE` through an authenticated database connection, then update `.env` to match.

Stop any frontend or backend servers you previously started outside Docker, then run:

```sh
docker compose up
```

The first start downloads container images, Node dependencies, Maven, and Java dependencies. It can take several minutes and requires internet access. The backend waits for the development PostgreSQL service to be healthy. The test database does not start by default and is not required to run the app. Wait for Vite's ready message and Spring Boot's `Started BackendApplication` message.

| Application | Local address |
| --- | --- |
| Frontend | [http://localhost:5173](http://localhost:5173) |
| Backend | [http://localhost:8080](http://localhost:8080) |
| Mailpit (emails sent by the app, such as password reset links) | [http://localhost:8025](http://localhost:8025) |

The frontend opens on the login page. On a fresh database, choose **Register** to create an account first. A 404 at the backend's root address is expected, because every backend route starts with `/api`. Check the backend startup logs to confirm it is running.

Keep this terminal open to see logs. Alternatively, start in the background with `docker compose up -d`.

## Emails and Mailpit

Locally, the app never sends real email. Every email goes to Mailpit, which starts with `docker compose up` and needs no setup or account. Open [http://localhost:8025](http://localhost:8025) to read them. The backend sends mail to Mailpit's SMTP port, 1025.

| Email | When it is sent |
| --- | --- |
| Password reset link | Someone requests a reset on the Forgot password page |
| Confirm your new email | A signed-in user changes their email on the Profile page. The link goes to the new address. |
| Email change notice | Sent to the old address when a change is requested and again when it is confirmed |
| Password changed | After a password is reset or changed on the Profile page |
| Account deleted | After a user deletes their account, sent to the address the account had |
| Renewal reminder | Daily at 8:00, for active subscriptions renewing within the user's reminder window (1, 3, or 7 days) |
| Weekly summary | Mondays at 8:00, for users who turned it on in Settings |

Links in emails point to `APP_BASE_URL`, which Compose sets to `http://localhost:5173`. Times use `America/Chicago`.

The reminder and summary jobs only run on their schedule. To test them without waiting, add these lines to `.env` and run `docker compose up -d`, so both jobs run at the start of every minute. Each reminder is still sent only once, and each summary once a week. Remove the lines when you are done.

```dotenv
REMINDER_CRON=0 * * * * *
SUMMARY_CRON=0 * * * * *
```

## Logs

The backend writes its logs to the console. Read them with `docker compose logs backend`, or `docker compose logs -f backend` to follow along. They last only as long as the container.

Each line written while handling a request shows that request's ID in brackets after the level, such as `INFO [3f9a1c2b7d4e]`. The same ID comes back in the `X-Request-Id` response header (visible in the browser's network tab), so you can find every log line for a request that went wrong. Emails sent in the background keep the ID of the request that sent them. In JSON logs, the signed-in user's ID is included too.

| What is logged | Examples |
| --- | --- |
| Startup | One line with the database host, mail server, and whether bank linking and the AI assistant are on |
| Sign-in and accounts | Sign-ins, failed sign-ins, sign-outs, registrations, sessions ended by a password change, password and email changes, account deletion, rate-limit blocks |
| Subscriptions and banks | Subscriptions added or changed, banks linked or removed, recurring-charge lookups with counts and timing, Plaid errors |
| AI assistant | Each answer with its model, response time, and token count, and Groq errors |
| Emails and scheduled jobs | Each notification email, each reminder and summary run with how many went out, and cleanup jobs that deleted anything |

Logs never contain passwords, tokens, reset or confirmation links, session IDs, API keys, or the AI prompt. Failed sign-ins show only a masked email such as `z***@gmail.com`; everything else identifies people by user ID. Keep it that way when you add log lines.

For JSON logs (one JSON object per line, for log tools that read JSON), add `SPRING_PROFILES_ACTIVE=json-logs` to `.env` and run `docker compose up -d`.

## New Relic (optional)

New Relic can collect the backend's logs, requests, errors, and database queries so you can search them in its web UI. It is off by default, so nothing changes for anyone who hasn't set it up.

1. Create a free New Relic account and copy your **license key** (also called the ingest key).
2. Add these lines to `.env`:

   ```dotenv
   NEW_RELIC_AGENT_ENABLED=true
   NEW_RELIC_LICENSE_KEY=your-license-key
   ```

3. Run `docker compose up -d`. Maven downloads the New Relic Java agent into `target/newrelic`, and the backend log shows `Attaching agents:` with `newrelic.jar` in it.
4. Use the app for a minute, then open New Relic: **APM & Services → HearForTheVibes (local)** for requests and errors, and **Logs** for the log lines. Each log line carries its `requestId` and `userId` as fields you can filter on.

Keep the key in `.env` only. Everything the backend logs is sent to New Relic, so the rules under "Logs" about what never goes in a log matter even more here. To turn it off, set `NEW_RELIC_AGENT_ENABLED=false` and run `docker compose up -d`.

## Daily development

Edit files normally in your local `frontend` and `backend` folders. The containers read those same files.

| Task | Action or command |
| --- | --- |
| Edit frontend components/styles | Save the file; Vite reloads automatically. |
| Apply Java or backend configuration changes | `docker compose restart backend` recompiles and restarts Spring Boot. |
| Apply frontend dependency changes | `docker compose restart frontend` reruns `npm ci` using the lockfile. |
| Apply changes to `compose.yaml` or `.env` | `docker compose up -d` recreates affected services as needed. |
| Check service status | `docker compose ps` |
| Follow logs | `docker compose logs -f` |
| View backend logs | `docker compose logs backend` |
| Stop and remove containers | `docker compose down` |

With an attached `docker compose up` session, Ctrl+C stops the services. Run `docker compose up` again to restart them.

After saving or committing your work, a straightforward way to pick up teammates' changes is:

```sh
docker compose down
git pull
docker compose up
```

Commit frontend dependency changes together with `frontend/package-lock.json`. The container uses `npm ci`, which requires the lockfile to agree with `package.json`. Backend dependencies are declared in `backend/pom.xml`.

## Run checks inside Docker

With the services running, use a second terminal in the project root:

```sh
docker compose exec frontend npm run lint
docker compose exec frontend npm run build
docker compose up -d --wait database-test
docker compose exec backend sh ./mvnw test
```

These use the container tools; no local Node or Java installation is required. Explicitly starting `database-test` enables that service's Compose `test` profile and waits for it to be healthy. To start the entire stack including the test database, use `docker compose --profile test up -d --wait`.

Backend tests cover application startup, registration, sessions, password reset and change, the profile and member-since date, email change, account deletion, notification settings and emails, subscriptions, Plaid, and AI assistant request validation. Tests replace the mail sender with a mock, so they never send email or need Mailpit. Spring's separate `test` profile selects the test database credentials and recreates the schema for each integration test class. The test service stores data in memory and discards it when the container stops. Stop it after testing with `docker compose stop database-test`. To remove the entire stack including the optional test service, use `docker compose --profile test down`.

Run one backend test process at a time. Host and container test runs share the test database, so concurrent runs can reset each other's schema.

## Run the backend from your host

Install Java 25 and create `.env` as described above. If the backend container is running, stop it with `docker compose stop backend` to free port 8080. Then run these commands from the repository root in a POSIX shell:

```sh
docker compose up -d --wait database
set -a
. ./.env
set +a
export DATABASE_URL="jdbc:postgresql://localhost:5432/${DATABASE_NAME}"
cd backend
sh ./mvnw spring-boot:run
```

Spring does not load `.env` automatically. Each host terminal must export the settings it needs. To run backend tests from another terminal, use these commands from the repository root:

```sh
docker compose up -d --wait database-test
set -a
. ./.env
set +a
cd backend
sh ./mvnw test
```

Keep `.env` compatible with both Compose and your shell. Use single quotes around values that contain shell metacharacters. In PowerShell, set the corresponding `$env:DATABASE_*` or `$env:TEST_DATABASE_*` variables before running Maven.

The backend requires `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD`. The commands above connect it to the local development database on port 5432. Tests require `TEST_DATABASE_USERNAME` and `TEST_DATABASE_PASSWORD`. Their default URL connects to `TEST_DATABASE_NAME` on `localhost:5433`. Set `TEST_DATABASE_URL` to override that URL for another disposable PostgreSQL server. URLs use the JDBC format `jdbc:postgresql://host:port/database`.

The test profile uses `create-drop`, which deletes and recreates tables. Point `TEST_DATABASE_*` only at a disposable test database. Use these custom environment variables instead of `SPRING_DATASOURCE_*`, which override the test profile and can send tests to the development database.

## Backend layout

Backend code is grouped by feature under `backend/src/main/java/com/hereforthevibes/backend`. Tests mirror these folders under `backend/src/test`.

| Folder | Contents |
| --- | --- |
| `auth` | Registration, login, logout, and the session classes (`SessionUser`, `SessionValidationInterceptor`) |
| `password` | Forgot password, reset password, reset tokens, and the password encoder. See [Password Reset](docs/Password-Reset.md) |
| `profile` | The signed-in user's profile: view and edit it, change the password, delete the account. See [Profile and Notifications](docs/Profile-and-Notifications.md) |
| `emailchange` | Changing the account email through a confirmation link sent to the new address |
| `notification` | Notification settings, renewal popups, and the reminder and weekly summary emails |
| `user` | The `User` entity, its repository, and `UserResponse` |
| `plaid` | Bank linking and subscription detection through Plaid |
| `subscription` | The user's tracked subscriptions |
| `ai` | The AI assistant's chat endpoint and its Groq client. See [AI Assistant](docs/AI-Assistant.md) |
| `mail` | `AccountMailer` and `NotificationMailer`, which write the plain-text emails |
| `common` | Shared helpers: validation annotations, error responses, `RateLimiter`, `SecureTokens`, `AppTime` |
| `config` | Spring settings that belong to no single feature |

A feature folder only reaches into another folder through its public classes. Put new code in the folder for its feature rather than the top level.

## Frontend-to-backend requests

Use relative paths beginning with `/api` in frontend requests. Vite forwards these requests to `http://backend:8080` inside Docker and preserves the path. For example, a frontend request to `/api/example` needs a corresponding backend route at `/api/example`.

The hostname `backend` is internal to Docker. Use the localhost addresses above when accessing applications directly from your browser. Outside Docker, the Vite configuration falls back to `http://localhost:8080`.

## Database and local files

The `database` Compose service runs development PostgreSQL. Its `postgres_data` named volume stores data at `/var/lib/postgresql/data`. Hibernate updates the development schema when the backend starts.

Use [.env.sample](.env.sample) as the reference for local database names and credential settings. Compose reads your root `.env` and requires every listed setting. The `database` service binds to `localhost:5432`. The optional `database-test` service binds to `localhost:5433` when started.

Both ports bind only to the host's loopback interface. Inside Docker, the backend uses the service names `database` and `database-test` on port 5432. Compose passes `DATABASE_URL` from `.env` directly to the backend and builds the separate test JDBC URL from `TEST_DATABASE_NAME`. `DATABASE_NAME` only sets the local PostgreSQL database name; it does not build or override `DATABASE_URL`.

- Each teammate has their own local PostgreSQL volume.
- Container restarts and `docker compose down` preserve the database.
- **Do not add `-v` to `docker compose down` unless you intend to delete the database and the other named volumes.**
- Share schema and sample-data scripts through Git as they are implemented. Working database files are not committed.

Docker also keeps frontend dependencies, Maven downloads, and backend build output in separate volumes. Your host's existing `node_modules` and `target` folders are not used by these containers.

## Connect a hosted backend to Supabase

Use Supabase PostgreSQL for production. `compose.yaml` runs the local development stack only. Configure the hosted backend with environment variables in its hosting service.

In the Supabase Dashboard, open **Connect** and select the **Session pooler** connection. Copy its host and username into the following settings. Keep the database password in a separate secret rather than embedding it in the JDBC URL.

```dotenv
DATABASE_URL=jdbc:postgresql://YOUR_SESSION_POOLER_HOST:5432/postgres?sslmode=require&currentSchema=app
DATABASE_USERNAME=postgres.YOUR_PROJECT_REF
DATABASE_PASSWORD=YOUR_SUPABASE_DATABASE_PASSWORD
```

Before starting the hosted backend, run this SQL in the Supabase SQL Editor:

```sql
CREATE SCHEMA IF NOT EXISTS app;
```

`currentSchema=app` places application tables, including users and password hashes, in `app` instead of the default exposed `public` schema. Keep `app` out of Supabase's exposed schemas. Hibernate continues to update the application's schema at startup.

Follow the official [Supabase Spring Boot guide](https://supabase.com/docs/guides/getting-started/quickstarts/spring-boot) and [PostgreSQL connection guide](https://supabase.com/docs/guides/database/connecting-to-postgres) for the connection details for your project. Keep tests on the disposable local test database. Never point `TEST_DATABASE_*` at Supabase production because tests delete and recreate tables.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| `docker` is not recognized | Install Docker Desktop and reopen your terminal. |
| Cannot connect to the Docker daemon | Start Docker Desktop and wait for the engine to be ready. |
| No Compose configuration found | Run the command from the folder containing `compose.yaml`. |
| Compose reports `Set ... in .env` | Copy `.env.sample` to `.env` if needed and fill in the named setting. |
| PostgreSQL rejects the password after an `.env` change | Use the credentials stored in the existing volume, or update the database role's password and `.env` together. |
| Port 5173, 8080, 5432, 5433, 8025, or 1025 is already allocated | Stop the old local server or other container using that port, then retry. |
| Backend waits for PostgreSQL or cannot connect | Check `docker compose ps` and `docker compose logs database`. Only the development database is required for the app. |
| Backend tests cannot connect to PostgreSQL | Run `docker compose up -d --wait database-test`, then check `docker compose logs database-test`. |
| Frontend appears before backend is ready | Wait for Spring Boot's startup message; inspect `docker compose logs backend` if it exits. |
| `/api/...` returns 404 | Confirm that the backend implements that exact route. Registration uses `POST /api/auth/register`. |
| The AI assistant says it is unavailable | Set `GROQ_API_KEY` in `.env`, run `docker compose up -d`, and check `docker compose logs backend` for Groq errors. |
| An expected email does not appear in Mailpit | Check `docker compose ps` for the `mailpit` service and `docker compose logs backend` for mail errors. Reminder and summary emails only go out on their schedule; see [Emails and Mailpit](#emails-and-mailpit). |
| `npm ci` reports a lockfile mismatch | Ensure `package.json` and `package-lock.json` came from the same dependency update. |
| Java edits do not take effect | Run `docker compose restart backend`; automatic Java reload is not configured. |
| Maven script reports carriage-return or shell syntax errors | Ensure `backend/mvnw` uses LF line endings. The backend's `.gitattributes` specifies this for Git checkouts. |

For optional editor support, VS Code's Java tooling may require a local JDK even though Docker can build and run the backend without one.
