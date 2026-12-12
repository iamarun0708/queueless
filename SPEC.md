# QueueLess: Build Spec for Codex

## How to use this with Codex

Save this spec as `SPEC.md` in an empty project folder. Then give Codex this prompt:

> Read SPEC.md. Build Phase 1 only, with tests. Run the tests, tell me how to try it, then stop and wait for me.

Ask for one phase at a time, test it yourself, and commit before moving on.

## Goal

QueueLess is a live token system for clinics, salons and college offices. Customers scan a QR code, get a token on their phone and watch their place in line. Staff manage the queue from a dashboard.

## Tech stack

- Java 17 or later, latest stable Spring Boot, Maven
- Spring Web, Spring Data JPA, Spring Security, Validation
- Spring WebSocket with STOMP for live updates
- PostgreSQL with pgvector, run with Docker Compose; schema in Flyway SQL scripts
- ZXing for QR codes
- Plain HTML, CSS and JavaScript served by Spring Boot, mobile first
- JUnit 5 for tests

## Users and screens

- **Join page** `/q/{queueCode}`: name, optional phone number, and a "Get token" button.
- **Ticket page** `/t/{ticketKey}`: token number, now serving, people ahead, estimated wait and a "Leave queue" button.
- **Staff login** `/login`: username and password.
- **Dashboard** `/staff`: waiting list, current token, and buttons for Call next, Done, No-show, Add walk-in, Pause and Resume.
- **Display board** `/board/{queueCode}`: large current token and the next three, for a TV. It shows no names or phone numbers.
- **QR page** `/staff/qr`: printable QR code for the join page.

## Data model

- **ServiceQueue:** id, code, name, status (OPEN, PAUSED), defaultServiceMinutes, lastTokenNumber, tokenDate
- **Ticket:** id, ticketKey (random UUID), queueId, tokenNumber, customerName, phone, status, createdAt, calledAt, finishedAt
- **StaffUser:** id, username, passwordHash

Ticket status is WAITING, SERVING, DONE, NO\_SHOW or CANCELLED.

## Rules

1. Token numbers start at 1 each day, per queue, and are never repeated within that day.
2. Only one ticket per queue can be SERVING. "Call next" is refused until the current one is Done or No-show.
3. "Call next" picks the lowest waiting token from today.
4. Two simultaneous joins or "Call next" requests must not produce duplicate results. Use a transaction with a pessimistic lock on the queue row.
5. A paused queue rejects new customer joins, but staff can still serve people.
6. Only a WAITING ticket can be cancelled.

## Wait estimate

Estimated wait = people ahead × average service time, plus the time left for the person being served (never below zero).

Average service time is the mean of the last 10 DONE tickets today, measured from calledAt to finishedAt. With fewer than 3, use defaultServiceMinutes.

## API

Public:

- `POST /api/queues/{code}/tickets`
- `GET /api/tickets/{ticketKey}`
- `DELETE /api/tickets/{ticketKey}`
- `GET /api/queues/{code}/board`

Staff only:

- `GET /api/staff/queues/{code}`
- `POST /api/staff/queues/{code}/next`
- `POST /api/staff/queues/{code}/walk-ins`
- `POST /api/staff/tickets/{id}/done`
- `POST /api/staff/tickets/{id}/no-show`
- `POST /api/staff/queues/{code}/pause`
- `POST /api/staff/queues/{code}/resume`

Return clear JSON errors with status 400, 404 or 409.

## Live updates

After every queue change is saved, publish to `/topic/queues/{code}`. The message carries no personal data. Ticket, board and dashboard pages then reload their data. They also reload after reconnecting.

When two or fewer people are ahead, the ticket page shows a banner and vibrates or beeps where the browser allows it.

## Security

- Hash passwords with BCrypt and keep CSRF protection on for staff actions.
- Read the first staff password from an environment variable.
- Never expose numeric ticket ids or phone numbers on public endpoints.
- Escape customer names when showing them.

## Configuration

`app.base-url` sets the address inside the QR code. For a phone demo, set it to the laptop's local network address, not `localhost`.

## SQL database

Create tables with Flyway, including primary keys, foreign keys and status checks. Store token_date on Ticket and enforce uniqueness of queue, token date and token number. Add a partial unique index allowing one SERVING ticket per queue and index tickets by queue, date and status. The staff daily report uses native SQL for tickets served, no-shows and average service time.

## RAG help assistant

Customers can ask questions on the join and ticket pages. Use Spring AI with local Ollama, qwen2.5:7b for answers and nomic-embed-text for embeddings, stored in pgvector. Staff upload, list and delete .txt or .md files for a queue. Split files into overlapping chunks, embedding each with its queue and document IDs. Retrieve the four closest chunks from that queue only. Answer from those chunks and show source filenames. If nothing is relevant, say "Please ask at the desk." Treat questions and documents as data, limit question length and request rate, and always obtain live queue positions and wait times from SQL. When Ollama is offline, keep the queue working and show the assistant as unavailable.

Public endpoint: POST /api/queues/{code}/ask. Staff endpoints: GET and POST /api/staff/queues/{code}/documents and DELETE /api/staff/documents/{id}.

## Build phases

1. **Core:** PostgreSQL, Flyway, entities, seed data for one queue, join, ticket view, cancel and token numbering.
2. **Staff:** login, dashboard, call next, done, no-show, walk-ins, pause and resume.
3. **Live:** WebSocket updates, display board and near-turn alert.
4. **Smart and polish:** wait estimate, daily SQL report, QR page and mobile styling.
5. **RAG:** document upload, embeddings, help assistant and README.

## Done when

- The assistant names the uploaded source and refers unsupported questions to the desk.
- Database tests run against real PostgreSQL using Testcontainers.

- A phone can scan the QR code and get a token.
- Calling the next token updates the phone without a manual refresh.
- A test with 20 simultaneous joins gives 20 different token numbers.
- A test with simultaneous "Call next" requests leaves only one ticket SERVING.
- `mvn test` passes and the README explains how to run the demo.
