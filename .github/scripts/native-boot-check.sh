#!/usr/bin/env bash
set -uo pipefail

: "${IMAGE:?}"
: "${PHOTO_BUCKET:?}"
: "${AWS_REGION:?}"
: "${AWS_ACCESS_KEY_ID:?}"
: "${AWS_SECRET_ACCESS_KEY:?}"

SUFFIX=${GITHUB_RUN_ID:-local}
NET="listing-service-boot-${SUFFIX}"
PG="listing-service-boot-pg-${SUFFIX}"
APP="listing-service-boot-app-${SUFFIX}"
PROD_APP="listing-service-boot-prod-app-${SUFFIX}"
HOST_PORT=18082
DB_LIMIT_SECONDS=120
APP_LIMIT_SECONDS=120
REQUEST_TIMEOUT_SECONDS=10
INTERNAL_TOKEN=boot-check-token

cleanup() {
  docker rm -f "$APP" "$PROD_APP" "$PG" >/dev/null 2>&1
  docker network rm "$NET" >/dev/null 2>&1
}
trap cleanup EXIT

docker network create "$NET" >/dev/null || exit 1
docker run -d --name "$PG" --network "$NET" \
  -e POSTGRES_DB=listing_service -e POSTGRES_USER=listing_service -e POSTGRES_PASSWORD=listing_service \
  postgis/postgis:17-3.6 >/dev/null || exit 1

db_ready=""
for _ in $(seq 1 "$DB_LIMIT_SECONDS"); do
  if docker exec "$PG" pg_isready -h 127.0.0.1 -U listing_service -d listing_service >/dev/null 2>&1; then
    db_ready=yes
    break
  fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$PG")" != "true" ]; then
    break
  fi
  sleep 1
done

if [ -z "$db_ready" ]; then
  echo "::group::database log"
  docker logs "$PG" 2>&1
  echo "::endgroup::"
  echo "::error::database exited or was not ready within ${DB_LIMIT_SECONDS}s"
  exit 1
fi

fail() {
  local container=$1 message=$2
  echo "::group::application log"
  docker logs "$container" 2>&1
  echo "::endgroup::"
  echo "::error::native boot check failed: ${message}"
  exit 1
}

start_app() {
  local container=$1 profile=$2 verdict="" health logs
  docker run -d --name "$container" --network "$NET" -p "${HOST_PORT}:8080" \
    -e SPRING_PROFILES_ACTIVE="$profile" \
    -e DATABASE_URL="jdbc:postgresql://${PG}:5432/listing_service" \
    -e DATABASE_USERNAME=listing_service -e DATABASE_PASSWORD=listing_service \
    -e SUPABASE_URL=https://example.supabase.co \
    -e INTERNAL_TOKEN="$INTERNAL_TOKEN" -e CORS_ALLOWED_ORIGINS=http://localhost:5173 \
    -e PHOTO_BUCKET -e AWS_REGION -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY \
    "$IMAGE" >/dev/null || exit 1

  for _ in $(seq 1 "$APP_LIMIT_SECONDS"); do
    logs=$(docker logs "$container" 2>&1)
    if grep -q 'Application run failed' <<<"$logs" || [ "$(docker inspect -f '{{.State.Running}}' "$container")" != "true" ]; then
      verdict=RED
      break
    fi
    if grep -q 'Started ListingServiceApplication' <<<"$logs"; then
      verdict=GREEN
      break
    fi
    sleep 1
  done

  if [ "$verdict" = GREEN ]; then
    if health=$(curl -sSf --max-time "$REQUEST_TIMEOUT_SECONDS" "http://localhost:${HOST_PORT}/actuator/health"); then
      echo "health under ${profile}: ${health}"
      jq -e '.status == "UP"' >/dev/null <<<"$health" || verdict=RED
    else
      verdict=RED
    fi
  fi

  if [ "$verdict" != GREEN ]; then
    fail "$container" "profile ${profile}: ${verdict:-timed out after ${APP_LIMIT_SECONDS}s}"
  fi
}

expect_deletion_status() {
  local container=$1 profile=$2 expected=$3 status
  status=$(curl -sS -o /dev/null -w '%{http_code}' --max-time "$REQUEST_TIMEOUT_SECONDS" -X DELETE \
    -H "X-Internal-Token: ${INTERNAL_TOKEN}" \
    "http://localhost:${HOST_PORT}/internal/v1/users/$(cat /proc/sys/kernel/random/uuid)/listings")
  if [ "$status" != "$expected" ]; then
    fail "$container" "deletion under profile ${profile} returned ${status}, expected ${expected}"
  fi
}

start_app "$APP" qa
expect_deletion_status "$APP" qa 204
docker rm -f "$APP" >/dev/null || exit 1
start_app "$PROD_APP" prod
expect_deletion_status "$PROD_APP" prod 404

echo "native boot check passed"
