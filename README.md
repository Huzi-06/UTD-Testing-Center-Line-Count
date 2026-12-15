# UTDline

UTDline is an independent, student-run view of the UT Dallas Testing Center line. Students report the line size they see, and the page displays the most recent report, its age, and the number of reports in each category that day. It also shows configured center hours and an approximate wait time. UTDline is not affiliated with or operated by UT Dallas; reports and wait estimates are unverified.

## How it works

- Choose **No line**, **Short** (under 20 people), **Long** (20 to 50), or **Very long** (over 50) while reporting is open.
- The latest report sets the headline. Counts include one current report per browser for the current Testing Center day. A later report from the same browser updates its entry, with a 15-second cooldown.
- The browser receives a long-lived, HTTP-only `who` cookie so its reports can be associated with one entry per day. The app does not ask for an account.
- Reports are stored in PostgreSQL and survive application restarts and deployments. The app retains the current Monday–Sunday week in `America/Chicago` and deletes earlier weeks' rows on the first status request or report in a new week.
- A **This week** section always lists Monday through Sunday. Past and current days show report counts, category breakdowns, and the most reported line category; future days say **Upcoming**. It remains visible after closing. Counts represent current browser reports for each day, not every submission or a measured queue length.
- When the center is closed, the page hides the live headline and disables reporting. The page refreshes its status and history every 30 seconds.
- Wait times on the page are rough estimates based on line-size categories, not measured queue times.

The hours are coded in [`src/main/java/linecheck/Hours.java`](src/main/java/linecheck/Hours.java). That file contains Fall 2026 exceptions and a winter-break closure through January 18, 2027. **Check the [official Testing Center hours](https://teachinginnovation.utdallas.edu/students/testing/) and update the schedule before relying on it for Spring 2027 or later dates.** The general weekly hours in the file are a fallback, not a verified future schedule.

## Technology

- Java 21, Spring Boot, Spring Web MVC, and Spring JDBC
- PostgreSQL hosted on Neon for the linked deployment
- A plain HTML, CSS, and JavaScript frontend served by Spring Boot
- H2 for the normal automated tests
- Maven for the Java build; npm scripts for the local build, startup, and Neon test

The Java package, Maven artifact, and generated `target/linecheck.jar` still use the internal `linecheck` name. The public project name is UTDline.

## Run locally

You need Java 21, Maven, Node.js with `process.loadEnvFile` support (Node.js 22 or newer), npm, and access to a PostgreSQL database. The application requires either `DATABASE_URL` or a Spring JDBC datasource configuration; it does not use an in-memory database for normal startup.

1. From the repository root, install the Node dependencies:

   ```sh
   npm install
   ```

2. Put a PostgreSQL connection string in `.env.local`:

   ```dotenv
   DATABASE_URL=postgresql://USER:PASSWORD@HOST/DATABASE?sslmode=require
   ```

   This repository is linked to the `production` branch of an existing Neon project. If you use that project, copy its **pooled** connection string. `.env.local` and `.env` are ignored by Git. Keep credentials out of source files and commits. You can also set `DATABASE_URL` in your shell instead of using `.env.local`.

3. Build and start the app:

   ```sh
   npm run build
   npm start
   ```

4. Open <http://localhost:8080>. Set `PORT` to change the listening port.

`npm run build` runs `mvn -q clean package`, including the normal tests. `npm start` loads `.env.local` when present and starts `target/linecheck.jar`. For a direct Java launch, use `java -jar target/linecheck.jar` with the database environment already set.

If you use Spring's `SPRING_DATASOURCE_URL` instead of `DATABASE_URL`, provide a JDBC URL (`jdbc:postgresql://...`) and the matching `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. `DATABASE_URL` accepts a `postgresql://` or `postgres://` URL with credentials and is converted to a JDBC connection by the app.

## Tests

```sh
npm run build
```

The normal Maven tests use H2 and do not need Neon access. To run the optional HTTP and database integration test against the configured Neon database:

```sh
npm run test:neon
```

That command requires `DATABASE_URL` in `.env.local` or the environment. The test posts a report through HTTP, checks that it was stored in PostgreSQL, reads `/status`, and deletes its test row afterward. It uses a fixed date of December 12, 2026; use a test database or review its behavior before running it against shared data.

## API

The frontend calls these endpoints on the same server:

| Endpoint | Purpose |
| --- | --- |
| `GET /status` | Return the current day's live reports, configured center hours, and this week's history. |
| `POST /report` | Submit or update this browser's line-size report. |

`POST /report` accepts JSON such as `{"size":"under20"}`. Valid `size` values are `none`, `under20`, `20to50`, and `over50`. A successful request returns `200` and sets the `who` cookie. Invalid sizes return `400`, reports outside configured hours return `403`, and another report from the same browser within 15 seconds returns `429`.

`GET /status` returns fields including `open`, `today_hours`, `size` (the latest live report or `null`), `counts` (live reports per category), and `total`. When a live report is available it also returns `minutes_ago`; while closed it returns `next_opening`. Live counts and the latest report are hidden while closed. The `history` field always contains seven entries ordered Monday through Sunday. Each entry has a Central Time `day`, `total`, per-category `counts`, and an `upcoming` flag for future dates. Past dates with no reports have a total of zero. The page derives its "most reported" category from those counts and shows ties when needed.

## Data storage

At startup, the app creates a `line_reports` table if it does not exist. Its primary key is `(report_day, browser_id)`, so each browser has one entry per Testing Center day. Rows contain the selected size and report time. A new report by the same browser updates that day's row. Reports from the current Central Time Monday–Sunday week are retained. Earlier weeks' rows are removed on the next request after a new Monday begins; cleanup is request-driven rather than a scheduled job. History from dates already deleted by an earlier version cannot be reconstructed from this table.

The app's `DATABASE_URL` configuration uses a connection pool of at most three connections. Existing reports from an older in-memory deployment cannot be recovered automatically.

## Deployment

The repository includes a multi-stage `Dockerfile`. It builds the Java app with Maven and runs the jar on Java 21. The server listens on `PORT`, defaulting to `8080`.

For the existing Render web service named `utdline`:

1. In Render, add `DATABASE_URL` under **Environment** using the **pooled** PostgreSQL connection string from the Neon project's `production` branch. Mark it as a secret.
2. Deploy this repository with the included `Dockerfile`.
3. Open the deployed page and check `/status` to confirm that the app starts and can reach its database.

[`neon.ts`](neon.ts) defines Neon branch settings for this repository. A Neon deployment provisions or configures the database; it does not set Render environment variables or deploy the Java app. The local `.neon` link and `.env.local` credentials are excluded from Git.

## Project layout

| Path | Role |
| --- | --- |
| `src/main/java/linecheck/` | Application, reporting API, hours, and PostgreSQL storage. |
| `src/main/resources/static/index.html` | Browser interface. |
| `src/test/java/linecheck/` | H2 tests and the optional Neon integration test. |
| `scripts/` | npm startup and Neon test runners. |
| `neon.ts` | Neon project configuration. |
| `Dockerfile` | Container build and runtime. |
