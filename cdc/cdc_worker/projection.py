"""The MongoDB side of the worker: the ``timesheet_projection`` collection.

One document per source timesheet row, with the source id as ``_id`` - exactly
what PRD section 8 asks for ("Gunakan ID timesheet sumber sebagai ``_id``").

The document is limited to timesheet data (PRD: "Batasi stream ke data
timesheet seperti ID user/project, tanggal, aktivitas, durasi, catatan, dan
posisi event"). The user's *name* and the project's code/name are deliberately
**not** copied: the PRD says those "dapat dibaca dari PostgreSQL", and the
report endpoint reads them from there, so a rename does not need a CDC event to
stay correct.

Every write is an idempotent upsert/delete keyed by ``_id``. That is what makes
event replay safe (FR-CDC-03: "Event replay tidak boleh membuat duplikasi atau
mengubah hasil akhir") and what makes AT-08 pass.
"""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Any, Iterable

from pymongo import MongoClient, ReplaceOne
from pymongo.collection import Collection
from pymongo.database import Database

from .config import Config

# The timesheet columns the projection keeps. Everything else wal2json sends
# (created_at, updated_at, the row's own id column) is either unused or carried
# as _id.
DOCUMENT_FIELDS: tuple[str, ...] = ("user_id", "project_id", "work_date", "activity", "duration_minutes", "notes")


def projection_document(values: dict[str, Any], event_lsn: str) -> dict[str, Any]:
	"""Build one projection document from decoded timesheet columns.

	Raises ``KeyError`` if a required column is missing, which can only happen
	if the ``timesheets`` table changed shape without the worker being updated -
	failing loudly is better than writing a half-document.
	"""
	source_id = int(values["id"])
	document: dict[str, Any] = {"_id": source_id}
	for field in DOCUMENT_FIELDS:
		document[field] = values[field]
	# Normalise the types the report filters depend on, so a JSON number from
	# wal2json and a native integer both land as a real integer.
	document["user_id"] = int(document["user_id"])
	document["project_id"] = int(document["project_id"])
	document["duration_minutes"] = int(document["duration_minutes"])
	document["work_date"] = str(document["work_date"])
	document["event_lsn"] = event_lsn
	document["synced_at"] = datetime.now(timezone.utc)
	return document


class ProjectionWriter:
	"""Idempotent writes into ``timesheet_projection``."""

	def __init__(self, config: Config) -> None:
		self._config = config
		self._client: MongoClient[Any] = MongoClient(config.mongo_uri, serverSelectionTimeoutMS=5000)
		self._database: Database[Any] = self._client[config.mongo_database]
		self._collection: Collection[Any] = self._database[config.projection_collection]

	@property
	def collection(self) -> Collection[Any]:
		return self._collection

	def ping(self) -> None:
		"""Fail fast when MongoDB is unreachable (the AT-07 'MongoDB stopped' case)."""
		self._client.admin.command("ping")

	def ensure_indexes(self) -> None:
		"""Indexes for the two report filters (period and project) and per-user scoping."""
		self._collection.create_index([("work_date", 1)])
		self._collection.create_index([("user_id", 1), ("work_date", 1)])
		self._collection.create_index([("project_id", 1)])

	def upsert(self, document: dict[str, Any]) -> None:
		"""Replace-or-insert by ``_id``. Replaying the same event is a no-op."""
		self._collection.replace_one({"_id": document["_id"]}, document, upsert=True)

	def upsert_many(self, documents: list[dict[str, Any]]) -> int:
		"""Bulk upsert for the snapshot; returns the number of documents written."""
		if not documents:
			return 0
		operations = [ReplaceOne({"_id": document["_id"]}, document, upsert=True) for document in documents]
		result = self._collection.bulk_write(operations, ordered=False)
		return result.upserted_count + result.modified_count

	def delete(self, source_id: int) -> int:
		"""Delete by ``_id``. Deleting an absent document is a no-op (replay-safe)."""
		return self._collection.delete_one({"_id": source_id}).deleted_count

	def apply_change(self, action: str, values: dict[str, Any], event_lsn: str) -> None:
		"""Route one decoded change to the matching idempotent write."""
		if action == "D":
			self.delete(int(values["id"]))
			return
		self.upsert(projection_document(values, event_lsn))

	def clear(self) -> int:
		"""Drop every projected document - used only by ``--reset`` for a clean lab run."""
		return self._collection.delete_many({}).deleted_count

	def count(self) -> int:
		return self._collection.count_documents({})

	def documents(self) -> Iterable[dict[str, Any]]:
		return self._collection.find({}).sort("_id", 1)

	def close(self) -> None:
		self._client.close()
