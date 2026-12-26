# Request Logging App

Spring Boot Products API that demonstrates **request logging and error tracing throughout the app**:
a logging filter, a trace id on every request, per-package log levels, tests for the log output and a
production log-rotation policy.

## Task steps implemented
| Step | Implementation |
|------|----------------|
| 1. Filter that logs incoming HTTP requests | `filter/RequestLoggingFilter` (logs `-->` on arrival and `<--` with status and duration; puts a trace id in the MDC) |
| 2. Logger levels for different packages | `application-dev.properties` (chatty) and `application-prod.properties` (quiet) |
| 3. Test log output for success and failure | `RequestLoggingTest` (12 tests) + `DevLoggingConfigTest` / `ProdLoggingConfigTest` |
| 4. Log rotation policy for production | rolling-policy settings in `application-prod.properties` |

## Run
```bash
mvn spring-boot:run                                   # no profile: INFO logs to the console
SPRING_PROFILES_ACTIVE=dev  mvn spring-boot:run       # DEBUG logs, console only
SPRING_PROFILES_ACTIVE=prod mvn spring-boot:run       # WARN root, INFO for the app, rotating file logs/app.log
```
(PowerShell: `$env:SPRING_PROFILES_ACTIVE="prod"; mvn spring-boot:run`)

Try it:
```bash
curl -i -X POST localhost:8080/api/products -H "Content-Type: application/json" -d '{"name":"Mouse","price":599}'
curl -i localhost:8080/api/products/999        # 404  -> WARN
curl -i localhost:8080/api/demo/crash          # 500  -> ERROR + stack trace (dev only)
curl -i -H "X-Trace-Id: my-own-id-1" localhost:8080/api/products
```

## What the logs look like (format example)
```
2026-12-26 10:15:01.120 INFO  [a3f9c1d27b4e] c.i.r.filter.RequestLoggingFilter - --> GET /api/products/999 from 127.0.0.1
2026-12-26 10:15:01.131 WARN  [a3f9c1d27b4e] c.i.r.exception.GlobalExceptionHandler - Not found: Product not found with id 999 (GET /api/products/999)
2026-12-26 10:15:01.133 WARN  [a3f9c1d27b4e] c.i.r.filter.RequestLoggingFilter - <-- GET /api/products/999 404 in 13 ms
```
Level by outcome: 2xx/3xx = INFO, 4xx = WARN (one line, no stack trace), 5xx = ERROR (with stack trace).
Bodies and headers are never logged, and values of `password`, `token`, `secret`, `apikey` and `authorization` query parameters are masked as `***`.

## Error tracing with the trace id
Every request gets a trace id (or reuses a safe `X-Trace-Id` sent by the caller). It appears
1. in every log line of that request (`[a3f9c1d27b4e]`),
2. in the `X-Trace-Id` response header, and
3. in the `traceId` field of error responses:
```json
{"timestamp":"...","status":500,"message":"Unexpected error. Please quote the trace id when contacting support.",
 "path":"/api/demo/crash","traceId":"a3f9c1d27b4e"}
```
When a user reports a problem, ask for the trace id and search the logs:
```bash
grep "a3f9c1d27b4e" logs/app.log
zgrep "a3f9c1d27b4e" logs/archive/*.gz     # also search rotated files
```
The client never sees stack traces or internal messages for 500 errors; those stay in the log.

## Logger levels per package (Step 2)
| Logger | dev | prod |
|--------|-----|------|
| root | INFO | WARN |
| `com.ishant.requestlogging` (our code) | DEBUG | INFO |
| `com.ishant.requestlogging.service` | DEBUG | INFO |
| `org.springframework` / `org.springframework.web` | `web`: DEBUG | WARN |
| `org.hibernate` | `SQL`: DEBUG (and bind values TRACE) | WARN |
| Output | console | console + `logs/app.log` |

Change a level without code changes: `LOGGING_LEVEL_COM_ISHANT_REQUESTLOGGING=DEBUG` (environment variable)
or `--logging.level.com.ishant.requestlogging=DEBUG`.

## Log rotation policy for production (Step 4)
Settings in `application-prod.properties`:
| Setting | Value | Meaning |
|---------|-------|---------|
| `logging.file.name` | `${LOG_DIR:logs}/app.log` | active log file (folder can be changed with `LOG_DIR`) |
| `file-name-pattern` | `logs/archive/app-%d{yyyy-MM-dd}.%i.log.gz` | rolls every day and when the size limit is hit; archives are gzipped |
| `max-file-size` | 10MB | start a new file after 10 MB |
| `max-history` | 30 | keep 30 days of archives |
| `total-size-cap` | 1GB | never keep more than 1 GB of archives; oldest are deleted first |
| `clean-history-on-start` | true | apply the clean-up when the app starts |

**See rotation happen quickly** with tiny limits (20 KB per file, keep 5 files, 200 KB total):
```bash
SPRING_PROFILES_ACTIVE=prod,rotation-demo mvn spring-boot:run
./scripts/generate-traffic.sh 300      # in a second terminal
ls -l logs logs/archive                # app.log plus app-<date>.0.log.gz, .1.log.gz, ...
```
PowerShell traffic: `1..300 | % { curl.exe -s -o NUL http://localhost:8080/api/products/999999 }`
(the `/api/demo/crash` endpoint does not exist in prod, so use 404s, 400s and normal calls).

In Docker/Kubernetes prefer logging to the console only and let the platform collect and rotate it
(for Docker: `logging: driver: json-file, options: max-size: "10m", max-file: "5"` in compose).

## Tests
```bash
mvn test
```
| Test class | What it proves |
|------------|----------------|
| `RequestLoggingTest` | A Logback `ListAppender` captures the real log events: INFO for 200/201, WARN for 404/400, ERROR with stack trace for 500, trace id in every line / header / error body, caller ids reused or replaced when unsafe, MDC cleared, secrets masked, favicon ignored |
| `DevLoggingConfigTest` | dev levels per package, console only |
| `ProdLoggingConfigTest` | prod levels per package and the rotation settings above |
