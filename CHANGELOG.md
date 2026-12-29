# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## 3.1.0 - 2026-12-29

### Added

- **Distributed traces.** `spanRecorder(sink)` of `kollect-core` builds a `SpanRecorder`, a `Tracer` that gives every
  span an id, links it to its parent, decides at the root of a trace whether it is recorded and hands every recorded
  span to a `SpanSink` once it ended.
  - `SpanContext` holds the `TraceId`, the `SpanId` and the sampling decision. `SpanContext.parse` reads the W3C header
    `traceparent` of another service as a remote parent, or returns null if it breaks the format, and
    `SpanContext.traceparent` writes it.
  - `Tracer.start(operation, kind, parent)` and `traced(operation, kind, parent)` start a child, `Span.context` is the
    context to pass on and `Span.event` records something that happened during the span. All of them have defaults, so
    a `Tracer` or `Span` written for an earlier version compiles, links and works as before, without contexts.
    `metered(registry)` passes them on.
  - `Sampler.Always`, `Sampler.Never` and `Sampler.ratio(fraction)` decide about new traces; children inherit the
    decision, also from a remote parent.
  - `SpanLimits` bounds a span: 64 attributes, 32 events, 16 attributes per event, names of 128 and values of 256
    characters by default. What does not fit or is invalid is left out and counted in the `SpanRecord`, never cut.
  - Values of attributes whose key looks sensitive are stored as `****`; `AttributeRedaction` changes that.
  - A sampler, redaction, entropy or sink that throws never makes a span fail. It is counted in
    `SpanRecorder.failures` and logged once to the new child logger `trace`.
- **OTLP export of traces** in `kollect-otlp`. `spanExporter(scope, resource, transport)` builds a `SpanExporter`, a
  `SpanSink` that sends ended spans in batches through the same `Transport` as the metrics, as OTLP 1.12.0 in protobuf
  for `/v1/traces`.
  - Ending a span never waits: `SpanExportLimits` bounds the queue to 2,048 spans and an estimated 16 MiB by default,
    and a full queue drops the span that just ended with `DropReason.QueueFull`. A batch is sent when 512 spans wait
    and at the latest after 5 seconds, with the retries, backoff and `Retry-After` of the metrics.
  - `accounting()` counts every span as delivered, rejected, dropped by reason or pending; `flush(timeout)` and
    `shutdown(timeout)` send what waits.
  - `encodeOtlp(spans, resource)` encodes spans without an exporter and returns an `OtlpSpanBatch`.
- `ThresholdRuleBuilder.direction` tells whether a rule warns about values that are too high or too low.

### Changed

- **kollect builds on Kore 3.5.0, konfetti 2.1.2, Kreate 5.12.2 and the pipeline of kotlin-workflow 2.2.0.** The JVM
  variants of every module now declare `org.gradle.jvm.version` 25, so Gradle refuses kollect on an older JDK when it
  resolves the dependencies and not at run time.
- `bindJvmMetrics` no longer throws an `IllegalStateException` when the registry refuses `jvm.gc.duration`, such as
  because a filter denies it. The refusal is counted like that of every other family, and the other families are
  reported.

### Fixed

- **Closing the binding of the JVM metrics removes `jvm.gc.duration`.** The timer stayed declared and kept appearing in
  snapshots. A timer that existed before the binding stays.
- The documentation says what the code does: a timer with another unit than seconds is refused, a `LongTaskTimer`
  reports no longest task, an equal family has the same kind of meter, a registry has the family
  `kollect.events.rejected`, SIEM encoders log to the child `siem`, and the exporter logs its events and the failures of
  its observer. The declarations of `kollect-siem` name 3.0.0 as their first version, and the types that moved in 3.0.0
  name their former package.
- `MetricExporter.accounting()` holds `produced = delivered + rejected + dropped + pending` at every moment, also while
  another coroutine settles a request. The counters were read one after the other, so an account taken in that moment
  could be off by the points of that request.

## 3.0.0 - 2026-12-11

### Added

- **Kotlin/Native.** Every module is published for `linuxX64`, `macosArm64` and `mingwX64` besides `jvm` and
  `wasmJs`. The striped counters count with atomics on native, where recording runs on real threads, and a native
  race test checks counters, histograms and the series limit under eight concurrent workers. The binder of the JVM
  stays on the JVM.
- **SIEM records** in the new module `kollect-siem`, package `com.davils.kollect.siem`: snapshots and the events of
  kollect as lines a SIEM reads natively, as bytes with a content type that the application ships.
  - `siemEncoder { device = Device(vendor, product, version) }` builds a `SiemEncoder` with the device the records
    claim to come from, `ExpositionLimits`, `LabelRedaction` (sensitive labels as `****` by default) and a `logging`
    setting that logs to the child `siem` of its logger: one debug record per written snapshot, a warning when
    families are left out, and a warning instead of the debug record when a limit refuses the snapshot. Vendor and
    product hold 1 to 63 characters, the version 1 to 31, without control characters or the line separators U+2028
    and U+2029.
  - `SiemFormat.Ecs` writes Elastic Common Schema 9.6.0 as JSON lines (`application/x-ndjson`) with `@timestamp`,
    `event.*`, `observer.*`, `labels` and the fields of kollect under `kollect`; `SiemFormat.Cef` writes ArcSight
    Common Event Format records (`text/plain; charset=utf-8`) with the device in the header and `rt` and
    `kollect.*` keys in the extension. One record per line, identical on every target.
  - `encode(format, snapshot)` writes one record per point and returns an `ExpositionResult`; `encode` of a
    `RegistryEvent`, a `HealthEvent` or an `Ingestion` with its `Source` writes one record with an action and a
    severity from 0 to 10 and returns a `Payload`. An ingestion record always carries the `Source`, because
    attributing senders is its purpose.
  - Every text is escaped once for its format, so caller text can neither end a line, add a field nor break the CEF
    header; caller text in events is cut to 256 characters with a visible marker. A family with control characters,
    lone surrogates or the line separators U+2028 and U+2029 in a label value or a state name, or with label keys that
    collide once `.` becomes `_`, is refused and reported. A snapshot past the series or bytes of its
    `ExpositionLimits` is refused as a whole and never truncated; an event record is bounded by construction.

### Changed

- **Breaking: the output formats moved out of `kollect-core` into modules of their own**, so an application ships only
  the formats it serves; one that is only scraped never carries the protobuf decoder of the OTLP ingestion.
  `kollect-core` keeps the registry, meters, filters, snapshots, health, service level objectives, tracing, events,
  logging and the binders. `com.davils:kollect-exposition` holds the Prometheus and OpenMetrics exposition,
  `com.davils:kollect-otlp` the OTLP encoding, ingestion and export, and `com.davils:kollect-siem` the SIEM records;
  each brings `kollect-core` along. Java forbids a package in two modules, so the moved packages are renamed, see the
  migration. Their behaviour, limits and log records are those of 2.0.0.
- **The limits of a format moved with it.** `ExpositionLimits` and `expositionLimits` live in
  `com.davils.kollect.exposition`, `IngestLimits` and `ingestLimits` in `com.davils.kollect.otlp`, and `ExportLimits`
  and `exportLimits` in `com.davils.kollect.otlp.export`. `RegistryLimits` and `HealthLimits` stay in
  `com.davils.kollect.core.limit`.
- **The snapshot types, events and results can be built by the kollect modules.** Their constructors and a few
  helpers of `kollect-core` are public and marked `@DavilsInternal` of Kore, which needs an explicit opt-in and is no
  stable API. Each `module-info.java` exports its `internal` packages only to the kollect modules that use them.
- **kollect is built with Kotlin 2.5.0** and compiled with language version 2.5 and API version 2.4, so it needs
  Kotlin 2.5 or newer. It ships with Kore 3.4.1, konfetti 2.1.1 and kotlinx-coroutines 1.11.0, is built with
  Kreate 5.10.0 and Gradle 9.9.4, and the pipeline runs kotlin-workflow 2.0.3, with macOS as an optional runner on
  `develop`. The Wasm tests run on Node.js 24.22.1, the default of Kotlin 2.5.0.

### Migration

Add the modules of the formats you use and change the imports:

| Before | Artifact | After |
|---|---|---|
| `com.davils.kollect.core.exposition` | `com.davils:kollect-exposition` | `com.davils.kollect.exposition` |
| `com.davils.kollect.core.limit.ExpositionLimits`, `expositionLimits` | `com.davils:kollect-exposition` | `com.davils.kollect.exposition` |
| `com.davils.kollect.core.otlp` | `com.davils:kollect-otlp` | `com.davils.kollect.otlp` |
| `com.davils.kollect.core.limit.IngestLimits`, `ingestLimits` | `com.davils:kollect-otlp` | `com.davils.kollect.otlp` |
| `com.davils.kollect.core.export` | `com.davils:kollect-otlp` | `com.davils.kollect.otlp.export` |
| `com.davils.kollect.core.limit.ExportLimits`, `exportLimits` | `com.davils:kollect-otlp` | `com.davils.kollect.otlp.export` |

The Java modules are `com.davils.kollect.exposition`, `com.davils.kollect.otlp` and `com.davils.kollect.siem`; each
requires `com.davils.kollect.core` transitively.

## 2.0.0 - 2026-12-06

### Changed

- **Breaking: the logging API moved from kheck-api to kore-kheck.** `kollect-core` depends on
  `com.davils:kore-kheck` of Kore 3.2.0 instead of `com.davils:kheck-api` 2.0.0, so `MetricLogging.logger` and
  `MetricLoggingBuilder.logger` take a `com.davils.kore.kheck.Logger`. Its Java module `com.davils.kollect.core`
  requires `com.davils.kore.kheck` transitively instead of `com.davils.kheck.api`. The records, levels, fields and the
  prefix `kheck.logging` that is silenced by default are those of 1.3.0.
- **kollect builds on Kore 3.2.0 and konfetti 2.0.0**, which logs through kore-kheck as well.
- **kollect takes part in local development with Kreate 5.7.1.** A build of Kore, konfetti or kheck installed with
  `kreateLocalPublish` on the same machine replaces the release; the pipeline runs kotlin-workflow 1.2.2, which
  removes the trust rule for local builds before every CI build.

### Fixed

- **An OTLP export answered with 408 Request Timeout is retried instead of dropped.** OTLP 1.12.0 lists 408 among the
  retryable OTLP/HTTP statuses; `OtlpResponses.deliveryOf` now maps it to `Delivery.Retryable`, like 502 and 504, so
  the exporter retries it with backoff within the same retry bounds. Before, it was `Delivery.Rejected` and its points
  were dropped.

### Migration

- The logging API moved from kheck-api to kore-kheck: replace the dependency `com.davils:kheck-api` with
  `com.davils:kore-kheck` 3.2.0 or later and the imports `com.davils.kheck.api` → `com.davils.kore.kheck`. A logger
  from kheck 3.0.0 or later implements this API. An application that uses kollect together with konfetti moves to
  konfetti 2.0.0 as well.

## 1.3.0 - 2026-12-04

### Added

- **Service level objectives** in the new package `com.davils.kollect.core.slo`, pure computation that reads no clock:
  the caller hands in the samples of the windows it chose.
  - `objective { target = 0.999 }` builds an `Objective.Availability`, and with a `threshold` an `Objective.Latency`
    whose target is the percentile. Targets lie within 0.9 and 0.99999; the allowed error ratio is `1 - target`,
    rounded to twelve decimal places so that 0.999 allows exactly 0.001.
  - `RatioSample(good, total)` counts good events among all events; `since(earlier)` turns two cumulative samples
    into the sample of the window between them and refuses a reset of the counters.
  - `ErrorBudget(objective, sample)` tells how many bad events the objective allows, how much of the budget is
    consumed and remains, and whether it is exhausted.
  - `BurnRate` measures how fast a budget burns and checks the multi-window, multi-burn-rate alerts of the Google SRE
    workbook: `check(samples)` fires a `BurnWindow` when both its long and its short span exceed its threshold and
    reports the windows it cannot decide. It checks `BurnWindow.FAST` (1 h and 5 min above 14.4) and
    `BurnWindow.SLOW` (6 h and 30 min above 6) by default and at most eight windows.
  - `HistogramPoint.quantile(q, bounds)` estimates a quantile by linear interpolation within the bucket that holds the
    rank, narrowed to the minimum and maximum of the point. It returns null when the quantile cannot be determined,
    such as for a point without values, with inconsistent counts, with more than 64 buckets or with its rank in the
    `+Inf` bucket and no maximum.
- **`MetricViolationCodes.OUT_OF_RANGE`** for a target of an objective outside its range.

## 1.2.1 - 2026-12-03

### Changed

- **kollect builds on Kore 3.0.0 and konfetti 1.2.1.** Kore 3.0.0 removes `contained`; kollect already contained
  every foreign callback with `isolated` or `attempted` since 1.2.0, so its API and behaviour are those of 1.2.0.
  Built again, the Wasm klib of `kollect-core` links against Kore 3.0.0.

## 1.2.0 - 2026-12-03

### Added

- **Logging to a kheck logger.** The registry, the exporter, the OTLP ingestion, the health registry and the
  exposition take a `logging` setting, built with `metricLogging { }` in the new package `com.davils.kollect.core.log`,
  and write what happens to them as structured records to the children `registry`, `binders`, `export`, `ingest`,
  `health` and `exposition` of its logger: declarations, refusals, overflows, unreadable families, rejected
  measurements per snapshot, exports, retries, drops, shutdowns, ingested and refused requests, changes of health,
  failing indicators and refused families, among others. The binders and the metered tracer write to the logger of
  their registry. `kollect-core` depends on `com.davils:kheck-api` alone.
- **Logging stays off the hot paths.** Nothing is logged per measurement, series or point; one record per snapshot,
  request, exposition or export cycle carries the counts. A disabled level costs one level check and allocates
  nothing, and the registry writes its records only after it releases its locks.
- **Safe defaults.** Messages are constant sentences; label values are never logged, ingestion sources only with
  `areSourcesLogged`, and the messages of failures only with `FailureLogging.Full`. `silence(prefix)` keeps the records
  about families out of the log, and the prefix `kheck.logging` is silenced by default, so a registry that carries the
  telemetry of kheck never logs about it.
- **`loggingFailures`** on `MeterRegistry`, `MetricExporter`, `OtlpIngestion`, `HealthRegistry` and `Exposition`
  counts the calls of the logger that threw, which never disturb a metric; a registry with a logger also reports them
  in its own family `kollect.logging.failures`.
- **`MetricViolationCodes.INVALID_NAME`** for a silenced prefix that is not a valid metric name.

### Changed

- **Built with Kore 2.6.0, konfetti 1.2.0 and kheck-api 2.0.0**, the newest released ones.

### Fixed

- **A callback that throws a `CancellationException` is contained like any other failure.** Filters, observed
  callbacks, tracers and their spans, the export observer, the entropy, the publication of events and the GC listener
  of the JVM binder run inside `isolated` of Kore 2.6.0, which turns such a cancellation into an
  `IllegalStateException` with the cancellation as its cause. Before, such a cancellation passed through `contained`
  and could end a snapshot, an export cycle or a declaration in silence, as if the caller had been cancelled.
- **A binding of the JVM metrics can be closed twice.** The second `close()` of `JvmMetrics` removed the listener of
  garbage collections again and threw a `ListenerNotFoundException`; `JvmMetrics` and `BusMetrics` now ignore a
  second call.
- **Concurrent snapshots report every rejected measurement once.** Two snapshots that read the counts of rejected
  measurements at the same time could move the reported baseline back, so a later snapshot published the same
  rejections again in `MeasurementsRejected` events; the baseline now only grows.

## 1.1.2 - 2026-12-01

### Changed

- **Built with Kore 2.5.2 and konfetti 1.1.3**, the newest released ones; the API and the behaviour of `kollect-core`
  are unchanged from 1.1.1.

## 1.1.1 - 2026-12-01

### Changed

- **Built with Kore 2.5.1, konfetti 1.1.2, Kreate 5.6.3 and Gradle 9.9.3.** The build tools, Kore and konfetti are
  the newest released ones; the API of `kollect-core` is unchanged from 1.1.0.
- **The pipeline runs on kotlin-workflow 1.1.4** and takes the distribution of Gradle with a longer timeout and three
  attempts.

### Fixed

- **The KDoc links what it names.** The limit builders name `ValidationException` in its package
  `com.davils.kore.core.validation.report`, `Temporality.Delta` points at `MetricExporter` instead of an internal
  type, and `jobMonitor` no longer links a parameter it does not have.

## 1.1.0 - 2026-11-26

### Fixed

- **An exporter whose entropy fails waits before it retries.** The export backoff fell back to no wait at all when its
  entropy threw, so the retries of a failing export fired back to back; it now waits the whole ceiling of the attempt,
  as konfetti and kontinuity do.

### Changed

- **The export backoff and the guards of critical sections come from Kore 2.5.0.** kollect drops its own copies of
  the backoff arithmetic, the random fraction and the lock; the delays are unchanged.
- **Built with Kreate 5.5.2 and Gradle 9.9.2 on Kore 2.5.0 and konfetti 1.1.0**, with the version floors of the build
  tools raised.

## 1.0.1 - 2026-11-26

### Changed

- **The default entropy of the exporter comes from `SecureEntropy` of Kore.** The jitter of retries draws from the
  public secure random source of Kore 2.4.1 instead of the random bits of version 4 UUIDs; the behaviour and the
  public API are unchanged.
- **Built on Kore 2.4.1 and konfetti 1.0.1.**

## 1.0.0 - 2026-11-21

The first version of kollect: the metrics library of Davils as an open source library under the Apache License 2.0,
for Kotlin on the JVM and on `wasmJs`, built with Kreate 5.4.1 on Kore 2.3.2 and konfetti 1.0.0 and published to
`https://repo.davils.com`. The code comes from the metrics library of an internal Davils project and is hardened for
critical infrastructure on the way.

### Added

- **The build** of kollect with Kreate 5.4.1: one convention plugin per concern, strict dependency locking and
  verification, Detekt with every rule over main and test sources, Kover at 97 %, the API and semver check, Trivy,
  the standards audit and the assurance gate.
- **The registry** with counters, up-down counters, gauges, histograms, timers, long task timers, state sets, info
  families and observed counters and gauges, declared with OTel-style names, UCUM units and label keys, each
  declaration answered with `Declared`, `Existing` or `Refused`.
- **Filters** that deny families or drop labels when a family is declared.
- **Snapshots** in a deterministic order, with the start of every series, and a delta conversion for exporters.
- **Exposition** in the Prometheus text format 0.0.4 and OpenMetrics 1.0 with content negotiation, units, `_created`,
  state sets, info families, label redaction and a report of refused families.
- **OTLP/HTTP protobuf encoding** of snapshots, split into payloads by bytes and points, with a resource that carries
  only the attributes the application sets.
- **OTLP ingestion** of requests from clients such as browser and desktop applications, with sources set by the
  application, declared or prefixed families, delta to cumulative conversion, instances summed per source, the
  verdict and the response to answer with, for re-exposition next to the registry.
- **The export pipeline** with a transport of the application's choice, cumulative or delta temporality, a coalescing
  queue, retries with full jitter, throttling, flush, shutdown, an observer and exact accounting.
- **Health** with indicators, threshold rules over values, counts, means and rates, state rules, groups with impact,
  bounded parallel evaluation and probes for liveness and readiness in `application/health+json`.
- **Tracing** with a minimal tracer and a metered tracer that times spans by operation and outcome.
- **Events** of the registry and the health registry on konfetti topics.
- **Binders** for the metrics of a konfetti event bus, metered coroutine dispatchers, job monitors and, on the JVM, the
  memory, garbage collection, threads, classes, CPU and file descriptors of the JVM.
- **Limits** in `RegistryLimits`, `ExpositionLimits`, `ExportLimits`, `IngestLimits` and `HealthLimits`, each with a
  hard ceiling for every structure that grows with use.

### Security

- Histogram points are consistent under concurrent recording: their count equals the sum of their buckets, and their
  sum, minimum and maximum belong to the same observations. A reader waits a bounded time, never forever.
- Every family has an overflow series and the registry a global series budget; a refused meter allocates nothing.
- Names are checked for collisions after their translation to Prometheus, suffixes included.
- Invalid values, such as NaN, negative counts and too large increments, are rejected and counted.
- The protobuf reader checks every length before it allocates, reads bounded varints, refuses groups, decodes UTF-8
  strictly, never recurses and charges every step to a work budget; a malformed request is answered, never thrown.
- Ingested series carry the source the application authenticated; reserved attributes, replayed deltas, points out of
  time and senders beyond their rate are rejected.
- Expositions refuse control characters and lone surrogates instead of changing them, and redact sensitive labels.
- Health fails closed on missing, stale, unreadable and NaN data, on too few samples, on failing and slow indicators
  and on empty groups.
- Filters, callbacks, indicators, tracers, transports, observers and the entropy run contained.
- The runtime lives in packages the Java module does not export.
