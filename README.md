# java-incident-assistant

[![CI](https://github.com/khaledX5/java-incident-assistant/actions/workflows/ci.yml/badge.svg)](https://github.com/khaledX5/java-incident-assistant/actions/workflows/ci.yml)

An on-call assistant. It receives an alert from Prometheus Alertmanager, searches the runbooks and
postmortems of the team, and answers with a likely cause and the next steps. **Every claim names the passage
it comes from.** When the documents do not explain the alert, it says "not enough evidence" and does not guess.

![A payment alert arrives and gets a likely cause and next steps, each connected by a line to its runbook passage. An alert without a runbook gets "not enough evidence"](docs/demo.gif)

*Real answers from `qwen3:8b` on the sample documents. The wait for the model is shortened.*

Everything runs on one machine: the language model (Ollama), the embeddings, and the documents never leave it.

## How it works

```mermaid
flowchart TB
    docs[Runbooks and postmortems] -->|HTTP| k1[[Kafka: documents]]
    k1 --> index[Split by heading and embed]
    index --> db[(PostgreSQL + pgvector)]
    am[Alertmanager] -->|webhook| k2[[Kafka: alerts]]
    k2 --> search[Search by meaning and exact words]
    db --> search
    search --> gate{Close enough?}
    gate -->|no| none[Not enough evidence]
    gate -->|yes| model[Language model]
    model --> check{Are all cited passages real?}
    check -->|no| rejected[Answer rejected]
    check -->|yes| done[Diagnosis]
```

There are three chances to say no, and two of them are plain code:

1. **Evidence gate.** If the closest passage is not similar enough, the model is not even asked.
2. **The model** may answer that the passages do not explain the alert.
3. **Citation check.** An answer that cites a passage the model was not given is thrown away as a whole.

## What a refusal is good for

A refused alert shows what the team has not written down yet. The page and the API list these alerts as
**missing runbooks**, the most repeated first: ten refusals of the same alert are one missing runbook, not ten
entries. Alerts are the same when their name and service are the same.

An alert leaves the list when it fires again and gets a diagnosis. Adding a document is not enough, because only
the next alert shows whether it helps.

## When a runbook changes

A fix often changes before anybody rewrites the runbook. The change can be a document of its own that names the
runbook in `amends`. Whichever of the two fits an alert, the model gets both, and a section that the change writes
anew **replaces** the original one.

The replacement is plain code. Told that the old fix is no longer valid, the model still repeated it in 2 of 5
answers; it cannot repeat what it does not see.

Write such a section in full. What is still valid in the old one, such as a warning, has to be repeated, because
the old section is gone as a whole. Its headings have to be the same as in the original.

A change can say from when it is valid, in `effectiveFrom`. An alert is explained with what was valid **when it began**:

- Of several changes of one section, the newest valid one replaces the original and the older changes.
- A change that is not valid yet is not found at all.
- A change without a date is valid from the start and older than every one with a date.
- When two have the same date, or both have none, nothing is guessed. The model gets both, and the page and the API
  (`diagnosis.conflicts`) tell the engineer to find out which one is valid.

## When two documents fit

An alert can have two problems at once, each in another runbook or postmortem. The model still gets only the best
one, because with two it explained alerts that it has to refuse. The page and the API name the other
one next to the diagnosis:
**also check**, in the API `diagnosis.alsoCheck`. It is named when it is similar enough to the alert by itself and
not far behind the first one (`incident.evidence.max-lead`).

On the sample alerts it names the right one for 5 of 6 with two problems, and one for 1 of 12 that need no other.
That limit was chosen on the same alerts.

## Try it

Needs Docker and [Ollama](https://ollama.com). The model needs about 6 GB of memory.

```bash
ollama pull qwen3:8b
docker compose --profile app up -d --build --wait
```

The first start downloads the embedding model and takes a few minutes. Then give it something to know, and an
alert to explain:

```bash
curl -X PUT http://localhost:8080/api/v1/documents/orders-lag -H 'Content-Type: application/json' -d '{
  "type": "RUNBOOK", "title": "Orders consumer falls behind", "service": "orders",
  "content": "## Diagnosis\nConsumer lag grows when one slow query blocks the orders consumer.\n\n## Mitigation\nCancel the slow query, then add consumers up to the number of partitions."
}'

curl -X POST http://localhost:8080/api/v1/alerts -H 'Content-Type: application/json' -d '{
  "alerts": [{
    "status": "firing", "fingerprint": "demo-1", "startsAt": "2026-01-01T12:00:00Z",
    "labels": {"alertname": "KafkaConsumerLagHigh", "service": "orders", "severity": "critical"},
    "annotations": {"summary": "Consumer lag of orders is 50000 and growing"}
  }]
}'
```

To change the fix later, send the change and then the alert again with another `fingerprint` and a `startsAt` after
the change:

```bash
curl -X PUT http://localhost:8080/api/v1/documents/orders-lag-june -H 'Content-Type: application/json' -d '{
  "type": "RUNBOOK", "title": "Change of June: no more consumers", "service": "orders", "amends": "orders-lag",
  "effectiveFrom": "2026-06-01T00:00:00Z",
  "content": "## Mitigation\nCancel the slow query and wait. Do not add consumers, the database is at its limit."
}'
```

| Open | To see |
| --- | --- |
| http://localhost:8080 | incidents and the evidence behind them |
| http://localhost:16686 | the trace of an alert, from the webhook to the diagnosis (Jaeger) |
| http://localhost:8080/actuator/prometheus | latency, tokens, and how often a diagnosis was refused |

To use it for real, point a webhook receiver of Alertmanager at `/api/v1/alerts` and set `max_alerts` to 1000
or less. On Linux, see the note about Ollama in [compose.yaml](compose.yaml).

## API

| Request | |
| --- | --- |
| `PUT /api/v1/documents/{id}` | add or replace a runbook or postmortem (Markdown); `amends` is the id of the one it changes and `effectiveFrom` the time from when that is valid, both optional |
| `POST /api/v1/alerts` | Alertmanager webhook |
| `GET /api/v1/incidents?limit=20` | the latest incidents |
| `GET /api/v1/incidents/{id}` | one incident with its diagnosis |
| `GET /api/v1/missing-runbooks?limit=20` | alerts that no document explains, the most repeated first |

Finished diagnoses are also published to Kafka for other systems. Errors are RFC 9457 problem documents.

## How good is it?

Measured on 16 sample documents, with alerts and questions written for this project.

**Finding the right passage** (25 questions, runs in CI and fails the build when it gets worse):

| Search | Recall@5 | MRR@10 |
| --- | --- | --- |
| Meaning only | 0.86 | 0.77 |
| Words only | 0.74 | 0.58 |
| **Both, words only for exact tokens such as error codes** | **0.90** | **0.81** |

**Answers of `qwen3:8b`** (46 alerts, the same scores in three runs, on demand with
`./mvnw test -Dtest=AnswerEvaluation`):

| Alerts | Result |
| --- | --- |
| 12 with a matching runbook | 12 diagnosed from the right document with the right fix, 11 with the right cause as well |
| 8 that no document covers | 8 refused |
| 15 near misses: a known technology, another problem | 15 refused |
| 5 with a matching runbook and a change to it | 5 got the new fix, none the old one |
| 6 with two problems at once, each in another runbook | 5 got the fix for one of them, none for both |

The largest step came from what the model is shown. The five closest passages of any document gave 8 fully
right answers, and one near miss was explained with a runbook that had nothing to do with it. Sometimes the
fix was not among the five, and passages of several documents were mixed into one story. Now the model gets
the best matching document with its changes, and no other one. Adding a close second document was tried for the
alerts with two problems: it solved at most one of them, and one or two near misses were explained again.

Read these numbers with care. The samples are few and my own, and the search, the gate, the prompt and the
choice of passages were made on the same samples, so expect less on other documents.

## Decisions and their price

| Decision | Why | Price |
| --- | --- | --- |
| Kafka between HTTP and the slow work | alerts come in bursts, and an answer takes seconds | the answer comes later, the page has to ask for it |
| Retry in place, then a dead-letter topic | messages about the same document or alert stay in order, without extra topics | a failing message holds up its partition for about 13 seconds |
| Compare when two versions of a document were sent | an old one from the dead-letter topic must never overwrite a newer one | the clocks of several instances have to agree |
| Embeddings inside the process (ONNX) | no key, no cost, and the search can be measured in CI | a smaller model and more memory |
| Vectors and full text in PostgreSQL | one database, and exact comparison is fast enough for thousands of passages | needs an index at a much larger size |
| Explain an alert from one document | several were mixed into wrong answers | an alert with two problems gets the fix for one of them, and at best the title of the other document |
| Reject the whole answer for one invented source | who invents one source cannot be trusted with the others | some good answers are lost |
| One service, split into `knowledge` and `incident` with ports and adapters | one team and one database | both parts scale together |
| A page without a framework | two lists and one map, no second toolchain | a larger interface would need one |

## Known limits

- The citation check proves that a passage exists, **not that it supports the claim**. A person has to read it,
  which is why the page puts both side by side.
- The model gets at most ten passages of a document. Of a longer one, a part that hardly resembles the alert is
  left out, and that can be the fix. Short runbooks, one per problem, work best.
- With a changed runbook the fix was right in every run, but the cause was not: for the full PostgreSQL disk, two
  of three runs named a symptom as the cause.
- A change names the original runbook, not another change. Two changes only count as writing the same section when
  the headings are the same; under different headings the model gets both, and nobody is warned. The same goes for text
  right below the title of the document and for text without a heading, so give a change the heading of its section.
- A change has a start but no end. To take one back, send another change with the old text and a later
  `effectiveFrom`.
- A second document is only named for a diagnosed alert, and only its title is shown. If a change amends it, the page
  names whichever of the two is closer to the alert and does not mention the other one.
- There is no authentication. All ports are bound to localhost; put a proxy with a login in front before
  sharing it.
- Whoever can write runbooks is trusted. Instructions hidden in a runbook were ignored in a test, which is no
  guarantee.
- An event about a finished diagnosis can arrive twice, so consumers have to tolerate that.

## Development

Needs JDK 21, Docker, and Google Chrome for the tests of the page.

```bash
docker compose up -d --wait   # Kafka and PostgreSQL
./mvnw spring-boot:run
./mvnw verify                 # format check, all tests, coverage limits
```

- Unit tests (`*Test`) need no container. Integration tests (`*IT`) run against real Kafka and PostgreSQL with
  Testcontainers, and open the page in Chrome at six widths, with an accessibility check in light and dark.
- The build fails below 95% line or 90% branch coverage.
- CI also builds the image, starts everything, and sends an alert through it.

Java 21, Spring Boot 4.2, Spring AI 2.1, Kafka 4.4, PostgreSQL 18 with pgvector, Flyway, Micrometer and
OpenTelemetry. The look of the page is explained in [DESIGN.md](DESIGN.md).

## License

[MIT](LICENSE). The font Schibsted Grotesk is under the
[SIL Open Font License](src/main/resources/static/fonts/LICENSE.txt).
