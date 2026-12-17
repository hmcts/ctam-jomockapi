# Quickstart: checking the operational endpoints (016)

Expected responses are in [contracts/operational-endpoints.md](contracts/operational-endpoints.md).

## 1. Build and test

```bash
./gradlew dependencies --write-locks   # after the dependency change, once
./gradlew check                        # every suite, Checkstyle, coverage, OWASP (don't skip it for this feature: new libraries)
```

## 1a. A build without a git checkout (EC-001)

```bash
T=$(mktemp -d) && git archive HEAD | tar -x -C "$T"
(cd "$T" && ./gradlew bootJar -q)                          # must succeed with no .git directory
java -jar "$T/build/libs/ctam-jomockapi.jar" --server.port=8098 &
curl -s localhost:8098/info                                # {"build":{…}} with no "git" key
kill %1; rm -rf "$T"
```

## 2. Run locally

```bash
./start.sh        # http://localhost:8080
```

## 3. Check each endpoint (no token)

```bash
B=http://localhost:8080
curl -i $B/health                 # 200, application/json, {"status":"UP"}, no X-Correlation-Id
curl -i $B/health/liveness        # 200, {"status":"UP"}
curl -i $B/health/readiness       # 200, {"status":"UP"}
curl -s $B/info                   # build (name ctam-jomockapi, version 0.0.1, …) and git (branch, 7-character commit id, time)
git rev-parse --short=7 HEAD      # same as git.commit.id
curl -s $B/prometheus | grep -E '^(jvm_memory_used_bytes|process_uptime_seconds|http_server_requests_seconds_count)' | head
curl -s -o /dev/null -w '%{http_code}\n' $B/api/v1/healthcheck   # 401: removed (D-9), now an ordinary /api/ path
```

## 4. Check that nothing else is exposed

```bash
for p in /actuator /actuator/health /env /heapdump /metrics /loggers /health/diskSpace /health/anything /info/x; do
  printf '%-20s %s\n' "$p" "$(curl -s -o /dev/null -w '%{http_code}' $B$p)"   # 404 each, shared ErrorResponse body
done
curl -s -X POST -o /dev/null -w '%{http_code}\n' $B/health    # 405
curl -s -o /dev/null -w '%{http_code}\n' -H 'Authorization: Bearer nonsense' $B/info   # 200, never 401
```

## 5. Check the metric labels stay bounded

```bash
curl -s -o /dev/null -H 'Authorization: Bearer local-dev-token' $B/api/v1/people/00000000-0000-0000-0000-000000000000
for i in $(seq 1 50); do curl -s -o /dev/null $B/scan-$RANDOM; done
curl -s $B/prometheus | grep '^http_server_requests_seconds_count' | grep -o 'uri="[^"]*"' | sort | uniq -c
# uri="/api/v1/people/{id}" (a template, not the id) and a single uri="/**" for all 50 unknown paths
```

## 6. Postman

```bash
npx newman run postman/ctam-jomockapi.postman_collection.json -e postman/ctam-jomockapi.postman_environment.json
```

The "Health and platform" folder covers every endpoint above, including `/health`'s new body.

## 7. On preview and AAT

- **Preview:** the pull request's Jenkins build passes its post-deploy `/health` check (SC-009), and `smoke` checks every endpoint on the preview copy (FR-018). For a manual check (HMCTS VPN), open `https://ctam-jomockapi-pr-<N>.preview.platform.hmcts.net/info` and confirm `git.commit.id` is the pull request's head commit, and `git.branch` (expected `PR-<N>`; R-7).
- **AAT:** the first `master` build after merging passes the same check. On the long-lived copy, `/info` shows the commit Flux deployed.
