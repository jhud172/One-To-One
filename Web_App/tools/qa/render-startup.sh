#!/usr/bin/env bash
# Run from Web_App after bootJar. Use only disposable containers and generated credentials.
set -euo pipefail
test -s build/libs/one-to-one.jar
tag="one-to-one-qa-$(openssl rand -hex 8)"
db="$tag-db"
web="$tag-web"
cleanup() {
  docker rm -fv "$web" "$db" >/dev/null 2>&1 || true
  docker network rm "$tag" >/dev/null 2>&1 || true
  docker image rm "$tag" >/dev/null 2>&1 || true
}
trap cleanup EXIT

# Reuse the real runtime stage, substituting only the already tested build output.
grep -q '^FROM eclipse-temurin:' Dockerfile
{
  echo 'FROM scratch AS build'
  echo 'COPY one-to-one.jar /app/build/libs/one-to-one.jar'
  sed -n '/^FROM eclipse-temurin:/,$p' Dockerfile
} | docker build --quiet -t "$tag" -f - build/libs

docker network create "$tag" >/dev/null
POSTGRES_PASSWORD=$(openssl rand -hex 24)
APP_ENCRYPTION_CARD_KEY=$(openssl rand -base64 32)
export POSTGRES_PASSWORD APP_ENCRYPTION_CARD_KEY
export DATABASE_PASSWORD="$POSTGRES_PASSWORD"
docker run --detach --name "$db" --network "$tag" -e POSTGRES_PASSWORD \
  -e POSTGRES_DB=coaching postgres:18 >/dev/null
for i in $(seq 1 60); do
  if docker exec "$db" pg_isready -h 127.0.0.1 -U postgres -d coaching >/dev/null; then break; fi
  sleep 1
done
docker exec "$db" pg_isready -h 127.0.0.1 -U postgres -d coaching

docker run --detach --name "$web" --network "$tag" --cpus=1 \
  --memory=512m --memory-swap=512m --publish 127.0.0.1::8080 \
  -e DATABASE_URL="jdbc:postgresql://$db:5432/coaching" \
  -e DATABASE_USER=postgres -e DATABASE_PASSWORD -e PGSSLMODE=disable \
  -e APP_DATABASE_SCHEMA=coaching_qa -e APP_ENCRYPTION_CARD_KEY \
  -e APP_EMAIL_PROVIDER=none -e APP_SMS_PROVIDER=none -e APP_AI_ENABLED=false \
  -e RENDER=true -e APP_BASE_URL=http://127.0.0.1:8080 "$tag" >/dev/null

check_boot() {
  local origin="http://$(docker port "$web" 8080/tcp)"
  for i in $(seq 1 120); do
    if [ "$(docker inspect -f '{{.State.Running}}' "$web")" != true ]; then
      docker inspect -f 'Container stopped, exit={{.State.ExitCode}} OOM={{.State.OOMKilled}}' "$web"
      docker logs "$web" 2>&1 | grep -oE '([a-zA-Z0-9_.]+Exception|OutOfMemoryError)' | sort -u || true
      return 1
    fi
    if curl -fs --max-time 3 "$origin/actuator/health/readiness" | grep -q '"status":"UP"'; then break; fi
    sleep 1
  done
  curl -fsS --max-time 5 "$origin/actuator/health/readiness" | grep -q '"status":"UP"'
  for route in / /explore /pricing /login /signup /faq; do
    test "$(curl -sS --max-time 15 -o /dev/null -w '%{http_code}' "$origin$route")" = 200
  done
  docker stats --no-stream --format 'Web memory {{.MemUsage}}' "$web"
  docker exec "$db" psql -At -U postgres -d coaching -v ON_ERROR_STOP=1 \
    -c "select count(*) from coaching_qa.flyway_schema_history where version in ('12','13') and success" | grep -qx '2'
}
check_boot
docker restart "$web" >/dev/null
check_boot
echo 'Render profile passed on PostgreSQL 18 with a 512 MiB limit, including restart.'
