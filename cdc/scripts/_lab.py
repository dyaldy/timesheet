"""Shared helpers for the PRD section 8 acceptance-test scripts (AT-06..AT-09).

These scripts *are* the recorded evidence PRD section 7 item 6 asks for ("cara
menjalankannya, dan hasil AT-06 sampai AT-09"): each scenario drives the real
containers from ``docker compose up`` and prints, for every step, what was done,
what was expected and what actually happened. A step whose actual value differs
from its expected value prints FAIL, and the script exits non-zero - so the
recorded output cannot claim a pass that did not happen.

Run them from the ``cdc/`` directory, with the lab up and the local virtualenv::

    docker compose up -d
    .\\.venv\\Scripts\\python.exe scripts\\at06_initial_load_with_changes.py

Nothing here changes production code. The scenarios use the worker exactly as
the CLI does (``CdcPipeline`` over ``PostgresSource`` / ``ProjectionWriter`` /
``CheckpointStore``); they only substitute a test double or stop a container
where the PRD scenario itself calls for it.
"""

from __future__ import annotations

import subprocess
import sys
import time
from pathlib import Path
from typing import Any

import psycopg
from psycopg.rows import dict_row

# Running ``scripts/at06_*.py`` puts ``scripts/`` on sys.path, not ``cdc/``, so
# add the package root here once and re-export what the scripts need. That keeps
# every script free of sys.path fiddling.
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from cdc_worker.checkpoint import CheckpointStore  # noqa: E402
from cdc_worker.config import Config  # noqa: E402
from cdc_worker.pipeline import CdcPipeline  # noqa: E402
from cdc_worker.projection import ProjectionWriter  # noqa: E402
from cdc_worker.source import Message, PostgresSource  # noqa: E402

MONGO_CONTAINER = "timesheet-mongo"

# The timesheet columns the projection stores; used to shape comparisons.
_ROW_FIELDS = ("user_id", "project_id", "work_date", "activity", "duration_minutes", "notes")

_FAILURES: list[str] = []


# --------------------------------------------------------------------- report

def check(number: int, description: str, expected: Any, actual: Any) -> bool:
	"""Print one step's expected/actual and remember whether it matched."""
	ok = expected == actual
	print(f"STEP {number}: {description}")
	print(f"  expected: {expected!r}")
	print(f"  actual  : {actual!r}")
	print(f"  result  : {'PASS' if ok else 'FAIL'}")
	if not ok:
		_FAILURES.append(f"step {number} ({description})")
	return ok


def summary(title: str) -> int:
	"""Print the verdict and return a process exit code."""
	print()
	if _FAILURES:
		print(f"{title}: FAILED -> {'; '.join(_FAILURES)}")
		return 1
	print(f"{title}: ALL STEPS PASSED")
	return 0


# ---------------------------------------------------------------- PostgreSQL

def change_connection(config: Config) -> psycopg.Connection[Any]:
	"""A committed-writes connection for the scenario's own INSERT/UPDATE/DELETE.

	Autocommit, so each statement reaches the slot on its own. The one place a
	step needs a real transaction (the AT-06 rollback) opens its own connection
	through :func:`rollback_probe`.
	"""
	return psycopg.connect(**config.postgres_connect_kwargs(), autocommit=True, row_factory=dict_row)


def insert_timesheet(connection: psycopg.Connection[Any], user_id: int, project_id: int, work_date: str,
		activity: str, duration_minutes: int, notes: str | None = None) -> int:
	"""Insert one fictional timesheet row and return its id."""
	with connection.cursor() as cur:
		cur.execute(
			"insert into timesheets (user_id, project_id, work_date, activity, duration_minutes, notes)"
			" values (%s, %s, %s, %s, %s, %s) returning id",
			(user_id, project_id, work_date, activity, duration_minutes, notes),
		)
		row = cur.fetchone()
		assert row is not None
		return int(row["id"])


def update_timesheet(connection: psycopg.Connection[Any], timesheet_id: int, **fields: Any) -> None:
	assignments = ", ".join(f"{name} = %s" for name in fields)
	with connection.cursor() as cur:
		cur.execute(f"update timesheets set {assignments} where id = %s", [*fields.values(), timesheet_id])


def delete_timesheet(connection: psycopg.Connection[Any], timesheet_id: int) -> None:
	with connection.cursor() as cur:
		cur.execute("delete from timesheets where id = %s", (timesheet_id,))


def clear_timesheets(connection: psycopg.Connection[Any]) -> int:
	"""Delete every timesheet row so a scenario starts from the empty seed.

	The seed ships no timesheets on purpose (see V2__seed.sql), so emptying the
	table simply restores the documented starting state and keeps each
	scenario's numbers readable. Call it *after* the slot has been dropped:
	with no slot there is nothing to stream, so this cleanup is invisible to the
	worker.
	"""
	with connection.cursor() as cur:
		cur.execute("delete from timesheets")
		return cur.rowcount


def rollback_probe(config: Config, **columns: Any) -> None:
	"""INSERT a row and roll the transaction back.

	A rolled-back transaction is never committed, so logical decoding never
	emits it and it must never reach the projection (AT-06).
	"""
	with psycopg.connect(**config.postgres_connect_kwargs(), row_factory=dict_row) as connection:
		insert_timesheet(connection, **columns)
		connection.rollback()


def postgres_rows(connection: psycopg.Connection[Any]) -> dict[int, dict[str, Any]]:
	"""Every timesheet row as {id: {user_id, project_id, work_date, ...}}."""
	with connection.cursor() as cur:
		cur.execute(
			"select id, user_id, project_id, work_date::text as work_date, activity, duration_minutes, notes"
			" from timesheets order by id")
		return {int(row["id"]): {field: row[field] for field in _ROW_FIELDS} for row in cur.fetchall()}


# --------------------------------------------------------------------- MongoDB

def projected_rows(config: Config) -> dict[int, dict[str, Any]]:
	"""The projection the same way: {source id: {timesheet columns}}.

	``notes`` is normalised to "" when null so a PostgreSQL NULL and a MongoDB
	null compare equal.
	"""
	writer = ProjectionWriter(config)
	try:
		rows: dict[int, dict[str, Any]] = {}
		for document in writer.documents():
			rows[int(document["_id"])] = {
				field: (document[field] or "") if field == "notes" else document[field] for field in _ROW_FIELDS
			}
		return rows
	finally:
		writer.close()


# ------------------------------------------------------------------ utilities

def fingerprint(rows: dict[int, dict[str, Any]]) -> tuple[tuple[Any, ...], ...]:
	"""A compact, order-independent summary of rows for expected/actual output."""
	return tuple(sorted(
		(source_id, row["user_id"], row["project_id"], row["work_date"], row["activity"],
			row["duration_minutes"], row["notes"] or "")
		for source_id, row in rows.items()))


def count_activity(rows: dict[int, dict[str, Any]], activity: str) -> int:
	return sum(1 for row in rows.values() if row["activity"] == activity)


def drain_all(pipeline: CdcPipeline, max_passes: int = 100) -> int:
	"""Peek-and-apply until the stream is empty; returns how many changes applied."""
	total = 0
	for _ in range(max_passes):
		applied = pipeline.drain_once()
		if applied == 0:
			return total
		total += applied
	raise AssertionError("the change stream did not settle")


def pending_data_changes(source: PostgresSource, batch_size: int) -> list[Message]:
	"""The data changes currently sitting in the slot, without consuming them."""
	return [message for message in source.peek(batch_size) if message.is_data_change]


# ----------------------------------------------------------------------- docker

def docker(*arguments: str) -> str:
	result = subprocess.run(["docker", *arguments], check=True, capture_output=True, text=True)
	return (result.stdout + result.stderr).strip()


def wait_for_mongo_healthy(timeout_seconds: float = 90.0, interval_seconds: float = 1.0) -> str:
	"""Poll the container health until it is healthy (AT-07 restart)."""
	deadline = time.monotonic() + timeout_seconds
	while True:
		status = docker("inspect", "-f", "{{.State.Health.Status}}", MONGO_CONTAINER)
		if status == "healthy":
			return status
		if time.monotonic() >= deadline:
			raise TimeoutError(f"{MONGO_CONTAINER} did not become healthy (last status: {status})")
		time.sleep(interval_seconds)
