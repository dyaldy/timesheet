# PostgreSQL 17 with the wal2json logical-decoding output plugin.
#
# The official `postgres` image does not ship wal2json, so the CDC worker
# (PRD section 8) needs the plugin added from the PostgreSQL Global Development
# Group (PGDG) apt repository. Everything else is the stock postgres:17 image,
# so the on-disk data directory format is unchanged and the existing
# `timesheet-pgdata` volume keeps working.
FROM postgres:17

# PGDG publishes per-Debian-codename repositories; $VERSION_CODENAME comes from
# the base image's /etc/os-release (bookworm for postgres:17 today).
RUN set -eux; \
    apt-get update; \
    apt-get install -y --no-install-recommends curl ca-certificates gnupg; \
    install -d /usr/share/postgresql-common/pgdg; \
    curl -fsSL https://www.postgresql.org/media/keys/ACCC4CF8.asc \
        -o /usr/share/postgresql-common/pgdg/apt.postgresql.org.asc; \
    . /etc/os-release; \
    echo "deb [signed-by=/usr/share/postgresql-common/pgdg/apt.postgresql.org.asc] https://apt.postgresql.org/pub/repos/apt ${VERSION_CODENAME}-pgdg main" \
        > /etc/apt/sources.list.d/pgdg.list; \
    apt-get update; \
    apt-get install -y --no-install-recommends postgresql-17-wal2json; \
    apt-get purge -y --auto-remove curl gnupg; \
    rm -rf /var/lib/apt/lists/*
