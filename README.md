# LineCheck

LineCheck is a Spring Boot app. It stores one report per browser per Testing Center day in PostgreSQL. Reports survive app restarts and deploys. The page shows the newest report and its age, plus counts for the current day. On the first request after midnight in `America/Chicago`, older reports are deleted. Reports are hidden while the center is closed.

## Neon setup

This repository is linked to the `production` branch of the existing Neon project. `neon.ts` declares the services, and `neon deploy` has provisioned Postgres. The Neon CLI writes the connection string to `.env.local`; this file is excluded from Git.

Run locally:

```sh
npm install
npm run build
npm start
```

`npm run build` invokes Maven for the Java app. `npm start` loads `.env.local` and starts the packaged jar. `npm run test:neon` runs an HTTP report test against the linked Neon database and removes its test row. The normal build uses H2 for tests and does not require Neon access.

## Connect the Render service

In the Render dashboard for the `utdline` web service, add `DATABASE_URL` under **Environment**. Copy the **pooled** connection string from the Neon project's `production` branch (the same value as `DATABASE_URL` in `.env.local`). Mark it as a secret. Do not commit the value or paste it into source files. Deploy this app version after adding the variable.

The Java app converts Neon's PostgreSQL URL to a JDBC connection and creates the `line_reports` table at startup. Render and Neon are separate services: `neon deploy` does not add the variable to Render or deploy the Java app there. Existing reports from the old in-memory version cannot be migrated; new reports are stored in Neon.
