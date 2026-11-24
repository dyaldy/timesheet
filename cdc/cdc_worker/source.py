"""The PostgreSQL side of the worker: the timesheet snapshot and the logical
replication slot that streams committed changes as wal2json JSON.

Why SQL functions instead of the replication protocol
-----------------------------------------------------
PRD section 8 suggests "WAL logical decoding, wal2json, Psycopg 2". psycopg 2
has no wheel for the Python running here, and psycopg 3 does not ship the
replication-protocol client (it is still an open proposal upstream - see
``requirements.txt``). PostgreSQL implements the same logical decoding through
SQL functions, so the worker drives the slot with a normal psycopg connection:

``pg_create_logical_replication_slot(slot, 'wal2json')``
    Creates the slot. From this moment PostgreSQL retains the write-ahead log
    for it, so every commit that follows is still there to be read.
``pg_logical_slot_peek_changes(slot, NULL, n, ...)``
    Reads up to ``n`` changes **without consuming them**. Nothing is lost if the
    process dies right after - the same changes come back on the next call.
``pg_replication_slot_advance(slot, lsn)``
    Moves the slot's confirmed position forward. This is the durable checkpoint.

The peek/advance pair is what makes FR-CDC-03 possible: the worker reads a
batch, applies it to MongoDB, and only then advances the slot. A crash between
the two replays the batch on the next start, which is harmless because every
MongoDB write is idempotent (see :mod:`cdc_worker.projection`).
"""

from __future__ import annotations

import json
from dataclasses import dataclass
from typing import Any, Iterator

import psycopg
from psycopg.rows import dict_row

from .config import Config

# wal2json options, passed as the variadic text[] of the decoding functions.
#   format-version 2   one JSON object per change ({"action":"I"|"U"|"D"...})
#   add-tables         stream only public.timesheets (PRD: "Batasi stream ke
#                      data timesheet"); other tables are filtered out server-side
#   include-lsn        add "nextlsn" to every message, the position *after* it
WAL2JSON_OPTIONS: tuple[str, ...] = (
	"format-version",
	"2",
	"add-tables",
	"public.timesheets",
	"include-lsn",
	"true",
)

_WAL2JSON_PLUGIN = "wal2json"

# The snapshot query. work_date is cast to text so the snapshot and the stream
# agree on the wire format ("YYYY-MM-DD", PRD section 4) instead of one side
# producing a date and the other a string.
_SNAPSHOT_SQL = """
	select id,
	       user_id,
	       project_id,
	       work_date::text as work_date,
	       activity,
	       duration_minutes,
	       notes
	  from timesheets
	 order by id
"""


@dataclass(frozen=True)
class Message:
	"""One decoded wal2json message.

	``action`` is ``'I'``, ``'U'`` or ``'D'`` for a timesheet change, or ``'B'``
	/ ``'C'`` for a transaction boundary. ``values`` holds the row columns for a
	change (the new row for ``I``/``U``, the old key for ``D``) and is ``None``
	for a boundary. ``lsn`` is this message's position; ``next_lsn`` is the
	position after it and is what the worker advances the slot to.
	"""

	action: str
	lsn: str
	next_lsn: str
	values: dict[str, Any] | None

	@property
	def is_data_change(self) -> bool:
		return self.action in ("I", "U", "D")


def _row_to_dict(entries: list[dict[str, Any]] | None) -> dict[str, Any]:
	"""Turn wal2json's ``[{"name": ..., "value": ...}, ...]`` into a plain dict."""
	if not entries:
		return {}
	return {entry["name"]: entry["value"] for entry in entries}


def _decode(payload: str) -> Message | None:
	"""One row of ``pg_logical_slot_peek_changes`` -> :class:`Message`.

	Returns ``None`` for anything the worker does not act on, so an unexpected
	message type is skipped rather than crashing the stream.
	"""
	document = json.loads(payload)
	action = document.get("action")
	lsn = document.get("lsn")
	next_lsn = document.get("nextlsn", lsn)
	if action in ("I", "U"):
		return Message(action=action, lsn=lsn, next_lsn=next_lsn, values=_row_to_dict(document.get("columns")))
	if action == "D":
		return Message(action=action, lsn=lsn, next_lsn=next_lsn, values=_row_to_dict(document.get("identity")))
	if action in ("B", "C"):
		return Message(action=action, lsn=lsn, next_lsn=next_lsn, values=None)
	return None


class PostgresSource:
	"""The logical-decoding source: one slot, one snapshot query."""

	def __init__(self, config: Config) -> None:
		self._config = config
		self._conn: psycopg.Connection[Any] | None = None

	def connect(self) -> None:
		"""Open the long-lived decoding connection.

		Autocommit, so each decoding call is its own short transaction and the
		slot is never held inside a session the worker forgets to close.
		"""
		if self._conn is None or self._conn.closed:
			self._conn = psycopg.connect(**self._config.postgres_connect_kwargs(), autocommit=True,
				row_factory=dict_row)

	def close(self) -> None:
		if self._conn is not None and not self._conn.closed:
			self._conn.close()
		self._conn = None

	def _cursor(self) -> psycopg.Cursor[Any]:
		if self._conn is None or self._conn.closed:
			self.connect()
		assert self._conn is not None
		return self._conn.cursor()

	def slot_exists(self) -> bool:
		with self._cursor() as cur:
			cur.execute("select 1 from pg_replication_slots where slot_name = %s", (self._config.slot_name,))
			return cur.fetchone() is not None

	def create_slot(self) -> str:
		"""Create the slot if it is missing; return nothing useful, just the name.

		Calling this *before* the snapshot is the whole of FR-CDC-01: the slot
		starts retaining changes at creation time, so any commit during the
		snapshot is still in the stream afterwards and nothing is missed.
		"""
		with self._cursor() as cur:
			cur.execute(
				"select slot_name from pg_create_logical_replication_slot(%s, %s)",
				(self._config.slot_name, _WAL2JSON_PLUGIN),
			)
			row = cur.fetchone()
			assert row is not None
			return str(row["slot_name"])

	def drop_slot(self) -> None:
		with self._cursor() as cur:
			cur.execute("select pg_drop_replication_slot(%s)", (self._config.slot_name,))

	def confirmed_lsn(self) -> str | None:
		"""The slot's confirmed position, or ``None`` when the slot does not exist."""
		with self._cursor() as cur:
			cur.execute(
				"select confirmed_flush_lsn::text as lsn from pg_replication_slots where slot_name = %s",
				(self._config.slot_name,),
			)
			row = cur.fetchone()
			return None if row is None else str(row["lsn"])

	def current_wal_lsn(self) -> str:
		with self._cursor() as cur:
			cur.execute("select pg_current_wal_lsn()::text as lsn")
			row = cur.fetchone()
			assert row is not None
			return str(row["lsn"])

	def peek(self, limit: int) -> list[Message]:
		"""Read up to ``limit`` changes without consuming them."""
		sql = (
			"select lsn::text as lsn, data"
			" from pg_logical_slot_peek_changes(%s, null, %s, %s, %s, %s, %s, %s, %s)"
		)
		params = (self._config.slot_name, limit, *WAL2JSON_OPTIONS)
		with self._cursor() as cur:
			cur.execute(sql, params)
			messages: list[Message] = []
			for row in cur.fetchall():
				message = _decode(row["data"])
				if message is not None:
					messages.append(message)
			return messages

	def advance(self, lsn: str) -> str:
		"""Move the slot forward to ``lsn``; returns the new confirmed position."""
		with self._cursor() as cur:
			cur.execute("select end_lsn::text as lsn from pg_replication_slot_advance(%s, %s::pg_lsn)",
				(self._config.slot_name, lsn))
			row = cur.fetchone()
			assert row is not None
			return str(row["lsn"])

	def iter_snapshot(self, batch_size: int) -> Iterator[list[dict[str, Any]]]:
		"""Yield the initial snapshot, ``batch_size`` rows at a time (FR-CDC-01).

		Uses its own connection and a server-side (named) cursor, so the worker
		holds one batch in memory rather than the whole table.
		"""
		with psycopg.connect(**self._config.postgres_connect_kwargs(), row_factory=dict_row) as conn:
			with conn.cursor(name="timesheet_snapshot") as cur:
				cur.itersize = batch_size
				cur.execute(_SNAPSHOT_SQL)
				while True:
					rows = list(cur.fetchmany(batch_size))
					if not rows:
						return
					yield rows
