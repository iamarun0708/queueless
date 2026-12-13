# QueueLess · Phase 1

A visitor can join Reception, see their token and the number of people ahead, refresh the ticket, and leave the queue. The private ticket URL works after a browser or application restart. The queue uses Asia/Kolkata for daily numbering by default.

## Run the local demo

Use Java 17 or later, Maven, and a running Docker engine with Compose. The first build downloads Maven dependencies and the pgvector PostgreSQL 16 image. From the project directory, run these commands in Bash.

```bash
mvn test
read -rsp 'PostgreSQL administrator password: ' QUEUELESS_ADMIN_PASSWORD && echo
read -rsp 'Application database password: ' QUEUELESS_DB_PASSWORD && echo
export QUEUELESS_ADMIN_PASSWORD QUEUELESS_DB_PASSWORD
docker compose up -d --wait db
unset QUEUELESS_ADMIN_PASSWORD
mvn spring-boot:run
```

Generate two different passwords in a password manager. Use 32–128 random alphanumeric characters for the application password. Save both for subsequent runs. The container initializes its volume once, enables pgvector, and creates the application login with schema creation privileges. Spring runs the versioned Flyway migrations using that login and validates the entity mappings. The database port binds to loopback. PostgreSQL stores records in the `postgres-data` Docker volume. Use encrypted storage and encrypted backups for personal data.

Wait for the application log to show `Started QueueLess` and leave that terminal open. Stop the app with Ctrl+C. To stop PostgreSQL, re-export the administrator password and run `docker compose stop db`. The next start reuses the volume and its original credentials. Existing H2 records, if any, require a separate data import.

Open [Reception](http://127.0.0.1:8080/q/reception), enter a name, and select **Get token**. Open Reception in a second tab to join again. Leave the queue in the first tab, then select **Refresh ticket** in the second tab to see the updated position. The demo binds to loopback. Staff actions, live updates, wait estimates, and QR codes belong to later phases in [the spec](SPEC.md).

## API

| Method | Path | Purpose |
|---|---|---|
| GET | /api/csrf | Get a CSRF token and its header name |
| GET | /api/queues/{code} | Read the queue name and availability |
| POST | /api/queues/{code}/tickets | Join with JSON containing `name` and optional `phone` |
| GET | /api/tickets/{ticketKey} | Read a private ticket |
| DELETE | /api/tickets/{ticketKey} | Cancel a waiting ticket |

For writes, fetch the CSRF token, retain the session cookie, and send the returned header and token with the request. A successful join returns HTTP 201 and a random ticket key. Malformed input returns 400, an unknown queue or ticket returns 404, and a conflicting queue or ticket state returns 409. POST bodies require a content length and are limited to 4 KiB. The single-instance join limit is 60 submissions per minute per connecting IP. Behind a proxy the limit applies to the proxy address.

## Security and operations

The ticket URL is a bearer credential. Anyone with it can read that ticket and cancel it while it is waiting. Public responses omit names, phone numbers, and database IDs. The UI inserts returned text using DOM text properties. The application sets a same-origin content security policy, suppresses referrers, disables caching of ticket responses, and restricts access to the Phase 1 routes. Staff accounts and login are introduced in Phase 2.

For access beyond the laptop, put the app behind HTTPS, set `QUEUELESS_SECURE_COOKIES=true`, and exclude ticket URLs, request bodies, and cookies from proxy and application access logs. Limit filesystem access to the application account. Set a retention period for the contact information in the database and its backups before collecting real customer details. The join form accepts an empty phone number.

Set `QUEUELESS_ZONE` to the service location’s IANA time zone before opening the queue. Keep the application clock accurate. A transaction locks each queue row before allocating a token or cancelling a ticket. A database uniqueness constraint protects the queue, date and token number together.

## Tests

`mvn test` exercises the queue service, 20 concurrent joins, daily numbering, cancellation, validation, PostgreSQL persistence across application restarts, migration constraints, and HTTP security through Spring MVC’s test dispatcher. Testcontainers starts isolated pgvector PostgreSQL databases, provisions the application role, and applies the same Flyway migrations used by the demo. Tests require Docker access and manage their own credentials.
# queueless
