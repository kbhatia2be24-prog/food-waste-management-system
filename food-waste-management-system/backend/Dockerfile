# Built from the repository root, not from backend/, because the image also needs the seed
# generator under scripts/:
#   docker build -f backend/Dockerfile -t fwms-backend .
# Hosting providers: set the Dockerfile path to backend/Dockerfile and the build context to the
# repository root.

# ---- seed ----
# The image generates its own seed data instead of copying database/seed out of the build context.
# The generator is reproducible and needs nothing but the standard library, so the build does not
# depend on those CSVs being present, current, or matching the schema this jar was built against.
FROM python:3.12-slim AS seed
WORKDIR /gen
COPY scripts/generate_seed_data.py scripts/generate_seed_data.py
RUN python scripts/generate_seed_data.py --out /seed

# ---- build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Dependencies resolve into their own layer, so a code change does not re-download the world.
COPY backend/pom.xml ./pom.xml
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
RUN mvn -B -q clean package -DskipTests

# ---- bake ----
# The database is built HERE, at image build time, and shipped inside the image already migrated
# and already populated. Loading 163k seed rows costs a few seconds, which is nothing once during
# a build but is paid on every cold start otherwise -- and a free-tier instance that sleeps when
# idle cold-starts constantly. At runtime Flyway finds every migration applied and the seeder
# finds a non-empty users table, so both no-op and the app goes straight to serving.
#
# The app cannot be run with web-application-type=none to do this: SecurityConfig needs an
# HttpSecurity bean, which only exists in a servlet context. So the real application starts, and
# the seeder's own "Seed complete" log line is the signal that the data is in.
FROM eclipse-temurin:21-jre AS bake
WORKDIR /bake
COPY --from=build /build/target/*.jar ./app.jar
COPY --from=seed /seed ./seed
RUN set -eu; \
    java -Xmx384m -XX:+UseSerialGC -jar app.jar \
        --spring.profiles.active=demo \
        --spring.main.banner-mode=off \
        --fwms.seed.enabled=true \
        --fwms.seed.dir=/bake/seed \
        --fwms.jobs.enabled=false \
        --spring.datasource.url="jdbc:h2:file:/bake/data/fwms;MODE=MySQL;DATABASE_TO_LOWER=TRUE" \
        > /bake/seed.log 2>&1 & \
    app=$!; \
    ok=0; i=0; \
    while [ "$i" -lt 600 ]; do \
        if grep -q "Seed complete" /bake/seed.log 2>/dev/null; then ok=1; break; fi; \
        if grep -qE "APPLICATION FAILED|Seed skipped" /bake/seed.log 2>/dev/null; then break; fi; \
        if ! kill -0 "$app" 2>/dev/null; then break; fi; \
        i=$((i + 1)); sleep 1; \
    done; \
    if [ "$ok" -ne 1 ]; then echo "=== the build-time seed did not complete ==="; cat /bake/seed.log; exit 1; fi; \
    grep "Seed complete" /bake/seed.log; \
    kill "$app" 2>/dev/null || true; \
    j=0; while kill -0 "$app" 2>/dev/null && [ "$j" -lt 120 ]; do j=$((j + 1)); sleep 1; done; \
    test -s /bake/data/fwms.mv.db; \
    rm -f /bake/seed.log; \
    du -h /bake/data/fwms.mv.db

# ---- run ----
FROM eclipse-temurin:21-jre
WORKDIR /app

# A non-root user: nothing in here needs to write outside /app.
RUN useradd --system --uid 10001 --create-home fwms
COPY --from=build /build/target/*.jar /app/app.jar
COPY --from=seed /seed /app/seed
# The pre-seeded database. It must be writable: bookings, waste entries and donations are written
# back to it while the app runs. A restart resets it to this baked state, which is what a demo
# instance wants and is also all a host without a persistent disk can offer.
COPY --from=bake /bake/data /app/data
RUN chown -R fwms:fwms /app/data
USER fwms

# demo = the self-contained H2 profile, so the image needs no external database.
# SPRING_DATASOURCE_URL points it at the baked file; the profile's own relative path would resolve
# against the working directory and miss it. CACHE_SIZE is in KB and is held down because a free
# 512 MB instance has no room for H2's 64 MB default on top of the heap.
# MaxRAMPercentage=55 keeps the heap near the 280 MB that was measured to serve the analytics
# endpoints comfortably, leaving the rest for metaspace, thread stacks and the page cache.
ENV SPRING_PROFILES_ACTIVE=demo \
    SPRING_DATASOURCE_URL="jdbc:h2:file:/app/data/fwms;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CACHE_SIZE=16384" \
    SPRING_H2_CONSOLE_ENABLED=false \
    FWMS_SEED_DIR=/app/seed \
    SERVER_PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=55 -XX:+UseSerialGC -Xss512k"

EXPOSE 8080

# Most hosts hand the port over in PORT; Spring reads SERVER_PORT, so bridge the two.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-${SERVER_PORT:-8080}} -jar /app/app.jar"]
