"""The worker's progress record (FR-CDC-04).

FR-CDC-04 asks the worker to record "posisi proses, status initial load, dan
kegagalan tanpa mengekspos credential atau data sesi". A single document in the
``cdc_checkpoint`` collection holds exactly that:

``phase``           ``snapshot`` while the initial load runs, ``streaming`` after
``last_lsn``        the WAL position of the last change successfully applied
``snapshot_rows``   how many rows the initial load copied
``snapshot_done``   whether the initial load finished
``failure``         the last failure message (a driver message - never a credential)

Where the *durable* resume point actually lives
-----------------------------------------------
It is the replication slot, not this document. The slot is what PostgreSQL
retains the write-ahead log for, so ``pg_replication_slot_advance`` (called only
after a change was applied to MongoDB) is the position a restart resumes from.
This document is the same position written down where a person can read it, plus
the initial-load status the PRD asks for. Keeping the two in step is why a crash
between "MongoDB written" and "checkpoint saved" is safe: the events after the
slot's confirmed position are replayed, and replay is idempotent.
"""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Any

from pymongo import MongoClient
from pymongo.collection import Collection

from .config import Config

_DOCUMENT_ID = "timesheet_projection"


class CheckpointStore:
	"""The ``cdc_checkpoint`` document, keyed by a fixed id."""

	def __init__(self, config: Config) -> None:
		self._client: MongoClient[Any] = MongoClient(config.mongo_uri, serverSelectionTimeoutMS=5000)
		self._collection: Collection[Any] = self._client[config.mongo_database][config.checkpoint_collection]

	def save(self, **fields: Any) -> None:
		"""Write the given fields, leaving the rest of the document untouched."""
		fields["updated_at"] = datetime.now(timezone.utc)
		self._collection.update_one({"_id": _DOCUMENT_ID}, {"$set": fields}, upsert=True)

	def load(self) -> dict[str, Any] | None:
		return self._collection.find_one({"_id": _DOCUMENT_ID})

	def clear(self) -> None:
		self._collection.delete_one({"_id": _DOCUMENT_ID})

	def close(self) -> None:
		self._client.close()
