# kollect

kollect is the metrics library of Davils: meters with bounded cardinality and consistent snapshots, Prometheus and
OpenMetrics exposition for Grafana, OTLP/HTTP export and ingestion, distributed traces, SIEM records in ECS and CEF,
fail-closed health checks and binders for the JVM, coroutines and [konfetti](https://github.com/davils-com/konfetti),
for Kotlin on the JVM, on WebAssembly (`wasmJs`) and on Kotlin/Native, built on
[Kore](https://github.com/davils-com/kore) for use in critical infrastructure. It is published under the
[Apache License 2.0](LICENSE).

| Module | Artifact | What it holds |
|---|---|---|
| `kollect-core` | `com.davils:kollect-core` | The registry and its meters, filters, snapshots, health, service level objectives, distributed tracing with W3C trace contexts, events on konfetti topics, structured logging through kore-kheck and the binders for konfetti, coroutines and the JVM |
| `kollect-exposition` | `com.davils:kollect-exposition` | Prometheus 0.0.4 and OpenMetrics 1.0 exposition for Grafana, bounded by `ExpositionLimits` |
| `kollect-otlp` | `com.davils:kollect-otlp` | OTLP/HTTP protobuf: the encoding and export of snapshots and of spans and the bounded ingestion of requests from other senders |
| `kollect-siem` | `com.davils:kollect-siem` | SIEM records of snapshots, events and ingestions as ECS JSON lines and CEF |

Depend on `kollect-core` and on the formats you serve, nothing more: an application that is only scraped by Prometheus
never ships the protobuf decoder of the OTLP ingestion. Every format module brings `kollect-core` along, and
`kollect-siem` brings the exposition and OTLP modules whose results it records.

kollect is a Kotlin Multiplatform library for `jvm`, `wasmJs`, `linuxX64`, `macosArm64` and `mingwX64`, written for
Kotlin 2.5 or newer. On the JVM it requires JDK 25; every module is a named Java module, such as
`com.davils.kollect.core` and `com.davils.kollect.exposition`. On Wasm it is tested under Node.js.

kollect speaks no HTTP. It writes and reads bytes with a content type and tells you which status to answer with; your
application owns the routes, the server, the client, authentication and TLS. That keeps every feature available on
every target and leaves the choice of the HTTP stack to you.

## Installation

kollect is published to the Davils repository, not to Maven Central. Declare it for the `com.davils` group only:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        exclusiveContent {
            forRepository { maven("https://repo.davils.com/releases") }
            filter { includeGroupAndSubgroups("com.davils") }
        }
        mavenCentral()
    }
}
```

```kotlin
// build.gradle.kts
dependencies {
    implementation("com.davils:kollect-core:3.0.0")
    implementation("com.davils:kollect-exposition:3.0.0")
    implementation("com.davils:kollect-otlp:3.0.0")
    implementation("com.davils:kollect-siem:3.0.0")
}
```

A Maven build names the artifact of its platform directly, such as `com.davils:kollect-core-jvm`.

## A short tour

```kotlin
val registry = meterRegistry()

val requests = registry.counter("http.server.requests") {
    description = "Requests the server answered"
    unit = MeasureUnit.annotation("request")
    labelKeys("method", "status")
}.orThrow()

val duration = registry.timer("http.server.request.duration") {
    labelKeys("method")
}.orThrow()

duration.with("GET").time { handle(request) }
requests.with("GET", "200").increment()
```

A declaration returns a `Registration` that is `Declared`, `Existing` or `Refused` with a reason; `orThrow()` stops a
start-up that declares something invalid. `with(...)` never fails: beyond the series limit of a family it returns the
overflow series `otel.metric.overflow="true"`, and for a refused family it returns a meter that records nothing.

Serve the registry to Prometheus from the route of your choice, with `kollect-exposition`:

```kotlin
val exposition = exposition()

fun scrape(accept: String?): Response {
    val format = negotiateExposition(accept)
    return when (val result = exposition.write(format, registry.snapshot())) {
        is ExpositionResult.Written -> Response(200, result.payload.contentType, result.payload.copyBytes())
        is ExpositionResult.Refused -> Response(503, "text/plain", "refused: ${result.limit}".encodeToByteArray())
    }
}
```

Push to an OpenTelemetry Collector, Grafana Alloy or Mimir instead, with `kollect-otlp` and a transport you write
with your HTTP client:

```kotlin
val exporter = metricExporter(
    scope = applicationScope,
    registry = registry,
    resource = resource("checkout") { attribute("deployment.environment.name", "production") },
    transport = Transport { payload ->
        val answer = httpClient.post(otlpUrl, payload.contentType, payload.copyBytes())
        OtlpResponses.deliveryOf(answer.status, answer.body, answer.retryAfter)
    },
)
```

## Distributed traces

A `Tracer` starts spans. `Tracer.None` records nothing, an application can adapt a tracing library to it, and
`spanRecorder` of `kollect-core` is a tracer of kollect's own: it gives every span an id, links it to its parent,
decides at the root of a trace whether the trace is recorded and hands every recorded span to a `SpanSink` once it
ended. The `spanExporter` of `kollect-otlp` is such a sink and sends the spans in batches to an OpenTelemetry Collector
or any other OTLP receiver:

```kotlin
val exporter = spanExporter(
    scope = applicationScope,
    resource = resource("checkout") { attribute("deployment.environment.name", "production") },
    transport = Transport { payload ->
        val answer = httpClient.post(tracesUrl, payload.contentType, payload.copyBytes())  // …/v1/traces
        OtlpResponses.deliveryOf(answer.status, answer.body, answer.retryAfter)
    },
)
val tracer = spanRecorder(exporter) { sampler = Sampler.ratio(0.1) }.metered(registry)
```

The context of a span travels to its children as a `SpanContext`. Within a process, pass it on as the parent; between
services, write it into the header `traceparent` of the W3C Trace Context and read it back with `SpanContext.parse`,
which returns null for anything that breaks the format:

```kotlin
suspend fun handle(request: Request): Response {
    val caller = request.header("traceparent")?.let(SpanContext::parse)
    return tracer.traced("checkout", SpanKind.Server, caller) { server ->
        tracer.traced("payment", SpanKind.Client, server.context) { client ->
            client.attribute("peer.service", "payment")
            client.event("retry", mapOf("attempt" to "2"))
            paymentClient.pay(request, traceparent = client.context?.traceparent)
        }
    }
}
```

- **Sampling.** The sampler decides once, at the root. Every child inherits the decision, across services too, and a
  span of a trace that is not recorded keeps its context, so the decision travels on. `Sampler.Always` is the default;
  `Sampler.ratio` decides by the trace id alone, so services with the same fraction decide alike. The sampled flag of a
  caller is the word of that caller: pass no parent for callers you do not trust.
- **Limits.** `SpanLimits` bounds the attributes and events of a span and the length of its names and values. What does
  not fit or breaks the rules is left out and counted in the span, never cut, and the counts are exported.
- **Redaction.** The values of attributes whose key looks sensitive are replaced by `****` before they are stored, by
  the words the expositions redact labels by; `redaction` changes that. A span is recorded with the attributes you give
  it and nothing else: no message of a failure, no detail of the host.
- **A slow or dead receiver costs spans, never time or memory.** Ending a span only puts it into a queue bounded by
  `SpanExportLimits`, in spans and in estimated bytes. When the queue is full, the span that just ended is dropped and
  counted. Call `shutdown(timeout)` when the application stops, to send what still waits.
- **Every span is accounted for.** `exporter.accounting()` tells how many spans were delivered, rejected, dropped by
  reason or are pending. Publish it with the metrics:

  ```kotlin
  registry.observedCounter("app.spans.dropped", { labelKeys("reason") }) {
      exporter.accounting().dropped.forEach { [reason, spans] -> observe(spans.toDouble(), reason.name) }
  }
  ```

Do not trace the calls of the transport with the tracer it exports for, or every export causes another. Attributes are
strings; kollect writes no links and leaves `tracestate` to the application. `encodeOtlp(spans, resource)` encodes spans
without an exporter, for an application that ships them another way.

## SIEM records

The module `kollect-siem`, package `com.davils.kollect.siem`, writes snapshots and the events of kollect as lines a SIEM reads natively:
ECS JSON lines (Elastic Common Schema, `application/x-ndjson`) or CEF (ArcSight Common Event Format). As with exposition
and OTLP, kollect hands you bytes with a content type and you ship them to the SIEM. Overflowing families, rejected
measurements, refused declarations, unreadable families, health that goes Down and OTLP requests that are malformed,
throttled or partly rejected reach the security team without a Collector in between.

```kotlin
val siem = siemEncoder { device = Device(vendor = "Acme", product = "billing", version = "4.2.0") }

bus[MetricTopics.REGISTRY].consume("siem", applicationScope) {
    handle { envelope ->
        val record = siem.encode(SiemFormat.Cef, envelope.payload, envelope.occurredAt)
        siemClient.send(record.contentType, record.copyBytes())
    }
}.getOrThrow()

fun receive(source: Source, contentType: String, body: ByteArray): Ingestion {
    val ingestion = otlp.ingest(source, contentType, body)
    if (ingestion.verdict != IngestVerdict.Accepted) {
        val record = siem.encode(SiemFormat.Ecs, ingestion, source, clock.now())
        siemClient.send(record.contentType, record.copyBytes())
    }
    return ingestion
}
```

Every record is one line ending in a line feed; a caller that batches concatenates payloads. Health events encode the
same way, and `siem.encode(SiemFormat.Ecs, registry.snapshot())` writes one record per point, returning the same
`ExpositionResult` as an exposition. Events carry no time, so you pass the one at which you received them.

- **Escaping.** Every text is escaped once for its format, so a label value, a declaration name or a health path can
  neither end a line, add a field nor break the CEF header. Caller text in an event is cut to 256 characters with a
  visible marker and written without control characters; a family whose label values or state names hold control
  characters, lone surrogates or the line separators U+2028 and U+2029 is refused and listed in the report, never
  altered, so a reader that splits lines on them sees no forged record.
- **Redaction.** Labels whose key looks sensitive are written as `****`, as in every exposition; `redaction` changes
  that. Event records never carry label values.
- **The `Source`.** An ingestion record always carries the `Source` the application authenticated, as
  `kollect.ingestion.source`, because attributing senders is what these records are for. Logs show it only on opt-in.
- **Limits.** A snapshot is encoded within the `ExpositionLimits` of the encoder: past its series or bytes the whole
  call is refused with the limit it exceeded, and nothing is truncated. An event record is bounded by construction and
  never refused.
- **Numbers in Elasticsearch.** kollect writes whole numbers without a decimal point, such as `3` rather than `3.0`.
  Elasticsearch maps a field from the first document that carries it, so a counter that starts at `3` becomes a
  `long` field and later values such as `2.5` lose their fraction, and a field that starts with a fraction becomes a
  32-bit `float` that rounds large counters. Map the fields of `kollect` in an index template before the first record
  arrives.

A component template for the fields of kollect, created with `PUT _component_template/kollect` and composed into the
index template of the data stream together with the ECS templates of Elastic for `@timestamp`, `event`, `observer` and
`labels`:

```json
{
  "template": {
    "mappings": {
      "dynamic_templates": [
        { "kollect_rejected": { "path_match": "kollect.ingestion.rejected.*", "mapping": { "type": "long" } } },
        {
          "kollect_text": {
            "path_match": "kollect.*",
            "match_mapping_type": "string",
            "mapping": { "type": "keyword" }
          }
        }
      ],
      "properties": {
        "kollect": {
          "properties": {
            "metric": {
              "properties": {
                "value": { "type": "double" },
                "sum": { "type": "double" },
                "min": { "type": "double" },
                "max": { "type": "double" },
                "bounds": { "type": "double" },
                "count": { "type": "long" },
                "bucket_counts": { "type": "long" },
                "start": { "type": "date" },
                "observed_at": { "type": "date" }
              }
            },
            "rejection": { "properties": { "count": { "type": "long" } } },
            "ingestion": { "properties": { "status_code": { "type": "long" }, "accepted": { "type": "long" } } }
          }
        }
      }
    }
  }
}
```

The numbers of a metric are `double` and its counts `long`; the rejected points of an ingestion are keyed by reason
and mapped as `long` by the first dynamic template; every other field of kollect is a `keyword`. CEF needs nothing of
this: its extension carries every value as text.

## Service level objectives

The package `com.davils.kollect.core.slo` computes what an SLO needs from counts the application collects: error
budgets, the multi-window, multi-burn-rate alerts of the Google SRE workbook and quantiles of histograms. It reads no
clock; the application decides which window a sample covers.

```kotlin
val availability = objective { target = 0.999 }
val latency = objective {
    target = 0.99
    threshold = 300.milliseconds
}

val budget = ErrorBudget(availability, RatioSample(good = 99_950, total = 100_000))
budget.remaining  // 0.5

val burn = BurnRate(availability)  // BurnWindow.FAST (1h/5m above 14.4) and BurnWindow.SLOW (6h/30m above 6)
val check = burn.check(
    mapOf(1.hours to lastHour, 5.minutes to lastFiveMinutes, 6.hours to lastSixHours, 30.minutes to lastHalfHour),
)
val shouldPage = check.isFiring || check.undetermined.isNotEmpty()

val p99 = point.quantile(latency.target, ExplicitBounds.SECONDS)  // null when it cannot be determined
```

`RatioSample.since(earlier)` turns two cumulative readings of counters into the sample of the window between them. A
burn rate checks at most eight windows, and a quantile is determined for points of at most 64 buckets.

## Logging

kollect writes what happens to its registry, exporters, span recorders, ingestions, health registries and expositions as
structured records to a `Logger` of `com.davils:kore-kheck`, the logging API of
[Kore](https://github.com/davils-com/kore). Every module of kollect logs through `kore-kheck` alone; the application
takes the logger from its own [kheck](https://github.com/davils-com/kheck) engine. Without a `logging` setting nothing
is logged.

```kotlin
val metricLogs = metricLogging {
    logger = logging.logger("kollect")
    failures = FailureLogging.Type  // Type, or Full for the message and the stack
    areSourcesLogged = false        // opt-in: kollect.ingest.source
    silence("app.audit")            // never log the records about these families
}

val registry = meterRegistry { logging = metricLogs }
val health = healthRegistry(registry) {
    logging = metricLogs
    indicator("database") { database.ping() }
}
```

`MeterRegistryBuilder`, `ExporterBuilder`, `SpanRecorderBuilder`, `SpanExporterBuilder`, `OtlpIngestionBuilder`,
`HealthRegistryBuilder` and `ExpositionBuilder` each take a `logging` setting. The binders and the metered tracer write
to the logger of the registry they are bound to. Records go to children of the logger, so each category gets its own
level in the configuration of kheck:

| Logger | Records |
|---|---|
| `<logger>.registry` | Created (Debug), closed (Info), families declared and removed (Debug), refused declarations (Warn, Info once closed), families that overflow (Warn, once), unreadable families and failing filters (Warn), rejected measurements and events (Warn, one record per snapshot with the counts per reason), snapshots (Trace) |
| `<logger>.binders` | Binders bound and closed (Info), refused dispatches (Warn), the first failure of a tracer and of its spans (Warn), ended jobs (Trace, Debug when failed) |
| `<logger>.trace` | An entropy other than the secure default (Warn), the first failure of the sampler, the redaction, the entropy and the sink of a span recorder each (Warn) |
| `<logger>.export` | Started (Info), encoded snapshots or spans and deliveries (Debug), partial deliveries, failing transports, observers and entropy and an entropy other than the secure default (Warn), retries (Info), drops (Warn, Info when a newer snapshot replaced them), flush timeouts (Warn), shutdowns (Info, Warn when points or spans were dropped); spans a full queue dropped are one record per cycle with their number |
| `<logger>.ingest` | Created and accepted requests (Debug), partially accepted and refused requests (Warn, with the counts per reason), forgotten and expired sources (Info) |
| `<logger>.health` | Built and evaluated (Debug), status changes (Info to Up, Warn to Degraded, Error to Down), members that are not up (Debug), failing and slow indicators (Warn) |
| `<logger>.exposition` | Written expositions (Debug), one record for the families left out, with their count per problem and the first eight names (Warn), expositions refused by a limit (Warn) |

Messages are constant sentences; the details are fields. Failures follow OpenTelemetry with `error.type` and status
codes with `http.response.status_code`; the rest start with `kollect.`, such as `kollect.metric.name`,
`kollect.refusal`, `kollect.rejections`, `kollect.export.drop_reason`, `kollect.ingest.verdict` and
`kollect.health.status`.

Nothing is logged per measurement, per series, per point or per span: meters, snapshots and the OTLP and exposition
loops only count, and one record per snapshot, request, exposition or export cycle carries the counts. A disabled level
costs one level check and allocates nothing. The registry writes its records after it releases its locks and keeps at
most 1,024 of them between two writes; the rest are counted in one warning. Label values are never logged, and ingestion
sources only on opt-in; span operations are label values and are never logged either. A request, a declaration or a
refused dispatch writes at most one record; limit a storm of them with the sampling of kheck. A logger that throws is
contained and counted in `loggingFailures` of every component, and the registry reports it in its own family
`kollect.logging.failures`. The prefix `kheck.logging` is silenced by default, so a registry that carries the telemetry
of kheck never logs about it; `unsilence("kheck.logging")` turns that off.

## Security

kollect assumes that label values, span attributes, OTLP requests, the headers `Accept` and `traceparent` and the text
of failures may come from an attacker.
Every structure is bounded by a limits class with hard ceilings, hostile bytes are decoded within a work budget, every
source of ingested metrics is fenced into its own series, sensitive labels are redacted, foreign code runs contained,
health fails closed, and logs carry no label values and no text from callers in their messages.
[SECURITY.md](SECURITY.md) describes the threat model and how to report a vulnerability.

## Building

```bash
./gradlew check
```

It needs JDK 25 and network access. [AGENTS.md](AGENTS.md) holds the rules every change follows and
[CONTRIBUTING.md](CONTRIBUTING.md) how a change gets in.

## License

Copyright 2026 Davils. Licensed under the [Apache License, Version 2.0](LICENSE).
