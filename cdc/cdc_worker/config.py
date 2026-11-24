"""Worker configuration, read from the environment (PRD section 9: "Atur
konfigurasi lewat environment variable").

Every value has a local-development default so the lab starts with no setup;
``cdc/.env.example`` documents the names with fictional values. The password is
part of the connect parameters but is never printed: :meth:`Config.describe` is
the only summary the worker logs, and it leaves the password out (FR-CDC-04:
"tanpa mengekspos credential").
"""

from __future__ import annotations

import os
from dataclasses import dataclass
from typing import Any


def _env(name: str, default: str) -> str:
	value = os.environ.get(name)
	return value if value not in (None, "") else default


def _env_int(name: str, default: int) -> int:
	return int(_env(name, str(default)))


def _env_float(name: str, default: float) -> float:
	return float(_env(name, str(default)))


@dataclass(frozen=True)
class Config:
	"""Everything the worker needs, resolved once at start-up."""

	pg_host: str
	pg_port: int
	pg_database: str
	pg_user: str
	pg_password: str

	mongo_uri: str
	mongo_database: str
	projection_collection: str
	checkpoint_collection: str

	slot_name: str
	poll_interval_seconds: float
	batch_size: int

	@classmethod
	def from_env(cls) -> "Config":
		return cls(
			pg_host=_env("PGHOST", "localhost"),
			pg_port=_env_int("PGPORT", 5432),
			pg_database=_env("PGDATABASE", "timesheet"),
			pg_user=_env("PGUSER", "timesheet"),
			pg_password=_env("PGPASSWORD", "timesheet"),
			mongo_uri=_env("MONGO_URI", "mongodb://localhost:27017"),
			mongo_database=_env("CDC_MONGO_DATABASE", "timesheet"),
			projection_collection=_env("CDC_PROJECTION_COLLECTION", "timesheet_projection"),
			checkpoint_collection=_env("CDC_CHECKPOINT_COLLECTION", "cdc_checkpoint"),
			slot_name=_env("CDC_SLOT_NAME", "timesheet_cdc"),
			poll_interval_seconds=_env_float("CDC_POLL_INTERVAL_SECONDS", 1.0),
			batch_size=_env_int("CDC_BATCH_SIZE", 500),
		)

	def postgres_connect_kwargs(self) -> dict[str, Any]:
		"""The keyword arguments handed to ``psycopg.connect``.

		A dict rather than a connection string, so no value is ever pasted into
		text that could end up in a log line or a traceback.
		"""
		return {
			"host": self.pg_host,
			"port": self.pg_port,
			"dbname": self.pg_database,
			"user": self.pg_user,
			"password": self.pg_password,
		}

	def describe(self) -> str:
		"""A log-safe one-line summary. The password is deliberately absent."""
		return (
			f"postgres={self.pg_user}@{self.pg_host}:{self.pg_port}/{self.pg_database} "
			f"slot={self.slot_name} "
			f"mongo={self.mongo_database}.{self.projection_collection} "
			f"batch={self.batch_size} poll={self.poll_interval_seconds}s"
		)
