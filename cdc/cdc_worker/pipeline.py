"""Orchestration: snapshot first, then follow the change stream.

Order matters and is the whole of FR-CDC-01 ("Initial load menyalin data awal
dan menangkap perubahan yang terjadi selama snapshot"):

1. **Create the slot first.** From that point PostgreSQL retains every commit
   for the slot, so a change that happens while the snapshot is running is not
   lost - it waits in the slot and is applied on the first streaming pass.
2. **Then copy the snapshot.** Rows that were also changed during the snapshot
   are written twice (once by the copy, once by the stream); the upsert is keyed
   by the source id, so the stream's - newer - version wins and the end state is
   right either way.

Steady state is a loop of :meth:`CdcPipeline.drain_once`: peek a batch, apply it
to MongoDB, and only then advance the slot (FR-CDC-03). A crash anywhere in that
sequence replays from the slot on the next start, and because every write is
idempotent the replay neither duplicates a document nor changes the final
result.
"""

from __future__ import annotations

import logging
import time

from .checkpoint import CheckpointStore
from .config import Config
from .projection import ProjectionWriter, projection_document
from .source import PostgresSource

_logger = logging.getLogger("cdc_worker")


class CdcPipeline:
	def __init__(
		self,
		config: Config,
		source: PostgresSource,
		writer: ProjectionWriter,
		checkpoint: CheckpointStore,
		logger: logging.Logger = _logger,
	) -> None:
		self._config = config
		self._source = source
		self._writer = writer
		self._checkpoint = checkpoint
		self._logger = logger

	# ---------------------------------------------------------------- lifecycle

	def reset(self) -> None:
		"""Drop the slot and empty the projection. Only used by ``--reset``.

		The slot is dropped first: it is the durable position, so leaving it
		behind after clearing the projection would make the worker believe the
		already-applied changes were still ahead of it.
		"""
		self._source.connect()
		if self._source.slot_exists():
			self._source.drop_slot()
			self._logger.info("dropped replication slot %s", self._config.slot_name)
		self._writer.clear()
		self._checkpoint.clear()
		self._logger.info("cleared projection and checkpoint")

	def prepare(self) -> None:
		"""Connect, fail fast on an unreachable MongoDB, and make sure the slot exists."""
		self._writer.ping()
		self._source.connect()
		if not self._source.slot_exists():
			self._source.create_slot()
			self._logger.info("created replication slot %s (changes retained from now)", self._config.slot_name)
		self._checkpoint.save(phase="streaming", slot=self._config.slot_name, last_lsn=self._source.confirmed_lsn())

	# ------------------------------------------------------------------ snapshot

	def snapshot_done(self) -> bool:
		document = self._checkpoint.load()
		return bool(document and document.get("snapshot_done"))

	def initial_load(self) -> int:
		"""Copy every timesheet row into the projection (FR-CDC-01)."""
		self._checkpoint.save(phase="snapshot", snapshot_done=False)
		# Record where the WAL was when the copy started. It is metadata on each
		# snapshot document ("posisi event"), not the resume point - the slot is.
		snapshot_lsn = self._source.current_wal_lsn()
		written = 0
		for batch in self._source.iter_snapshot(self._config.batch_size):
			documents = [projection_document(row, snapshot_lsn) for row in batch]
			self._writer.upsert_many(documents)
			written += len(batch)
			self._logger.info("initial load: %d rows copied", written)
		self._checkpoint.save(phase="streaming", snapshot_done=True, snapshot_rows=written, last_lsn=snapshot_lsn)
		self._logger.info("initial load finished: %d rows at %s", written, snapshot_lsn)
		return written

	# ----------------------------------------------------------------- streaming

	def drain_once(self) -> int:
		"""Apply every currently-available change. Returns the number applied.

		The slot is advanced only after the batch has been written to MongoDB,
		and the checkpoint is saved after that - the exact order FR-CDC-03 asks
		for. An exception (MongoDB down, for instance) leaves the slot where it
		was, so nothing is skipped; the next run replays the batch.
		"""
		messages = self._source.peek(self._config.batch_size)
		if not messages:
			return 0
		applied = 0
		for message in messages:
			if message.is_data_change:
				assert message.values is not None
				self._writer.apply_change(message.action, message.values, message.lsn)
				applied += 1
				self._logger.info("applied %s id=%s lsn=%s", message.action, message.values.get("id"), message.lsn)
		# Advance past the last message of the batch, boundary messages included,
		# so a transaction that produced no timesheet change still moves forward.
		last_lsn = messages[-1].next_lsn
		self._source.advance(last_lsn)
		self._checkpoint.save(phase="streaming", snapshot_done=True, last_lsn=last_lsn, failure=None)
		return applied

	def run_once(self) -> int:
		"""Snapshot if needed, then drain until the stream is empty. Used by ``--once``."""
		if not self.snapshot_done():
			self.initial_load()
		total = 0
		while True:
			applied = self.drain_once()
			if applied == 0:
				break
			total += applied
		self._logger.info("drained %d change(s); projection holds %d document(s)", total, self._writer.count())
		return total

	def run_forever(self) -> None:
		"""Poll the slot until interrupted (the normal worker mode)."""
		if not self.snapshot_done():
			self.initial_load()
		self._logger.info("following changes every %.1fs (Ctrl-C to stop)", self._config.poll_interval_seconds)
		while True:
			try:
				applied = self.drain_once()
			except KeyboardInterrupt:
				raise
			except Exception as error:  # noqa: BLE001 - logged as the recorded failure, then retried
				# A driver error (MongoDB stopped, PostgreSQL restarting). Record
				# it for FR-CDC-04 and keep the slot where it is, so the same
				# changes are replayed once the dependency is back.
				self._record_failure(error)
				self._logger.warning("stream interrupted, retrying: %s", error)
				applied = 0
			if applied == 0:
				time.sleep(self._config.poll_interval_seconds)

	def _record_failure(self, error: Exception) -> None:
		"""Record the failure message, but never a credential (FR-CDC-04)."""
		try:
			self._checkpoint.save(failure=f"{type(error).__name__}: {error}"[:500])
		except Exception:  # noqa: BLE001 - if MongoDB is the thing that is down, there is nowhere to write
			self._logger.debug("could not record the failure", exc_info=True)

	def close(self) -> None:
		self._source.close()
		self._writer.close()
		self._checkpoint.close()
