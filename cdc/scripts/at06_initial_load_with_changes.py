"""AT-06 - initial load while changes are being made (PRD section 6/8).

Scenario (PRD): "Jalankan initial load sambil membuat perubahan. Periksa INSERT,
UPDATE, DELETE, dan rollback."

What it proves (FR-CDC-01, FR-CDC-02)
-------------------------------------
The slot is created *before* the snapshot, so a commit that happens while the
snapshot runs is still in the stream afterwards and cannot be lost. The snapshot
copies the row as it was when it read it; the stream then applies the newer
INSERT / UPDATE / DELETE, so the end state matches PostgreSQL. A rolled-back
transaction is never committed, so logical decoding never emits it and it must
not appear in either store.

How the "while the snapshot runs" window is made deterministic
-------------------------------------------------------------
A wall-clock race (start the load, hope a change lands mid-way) would be flaky.
Instead the script substitutes a small test double for the source that pauses
exactly once - after the snapshot's first batch has been written to MongoDB and
before the initial load returns. The changes are made inside that window, on the
script's own connection. The pipeline itself is untouched.
"""

from __future__ import annotations

from typing import Any, Iterator

import _lab
from _lab import CheckpointStore, CdcPipeline, Config, PostgresSource, ProjectionWriter

ROLLBACK_ACTIVITY = "AT-06 rolled-back insert (must never appear)"


class PausingSource(PostgresSource):
	"""A source that runs a callback once, mid-snapshot.

	The callback fires after the first batch has been yielded (and therefore
	after the pipeline upserted it) but before the snapshot finishes - the exact
	FR-CDC-01 window. The same object keeps serving peek/advance for the stream,
	so only *when* the callback runs differs, not how the worker works.
	"""

	def __init__(self, config: Config, on_pause: Any) -> None:
		super().__init__(config)
		self._on_pause = on_pause
		self._paused = False

	def iter_snapshot(self, batch_size: int) -> Iterator[list[dict[str, Any]]]:
		for index, batch in enumerate(super().iter_snapshot(batch_size)):
			yield batch
			if index == 0 and not self._paused:
				self._paused = True
				self._on_pause()


def main() -> int:
	config = Config.from_env()
	conn = _lab.change_connection(config)
	writer = ProjectionWriter(config)
	checkpoint = CheckpointStore(config)
	pipeline: CdcPipeline | None = None
	state: dict[str, Any] = {}

	def during_snapshot() -> None:
		print("       (snapshot paused mid-way: making INSERT / UPDATE / DELETE / rollback now)")
		state["inserted"] = _lab.insert_timesheet(
			conn, 2, 1, "2034-06-01", "AT-06 inserted during snapshot", 45, "at06")
		_lab.update_timesheet(conn, state["updated"], activity="AT-06 updated during snapshot", duration_minutes=75)
		_lab.delete_timesheet(conn, state["deleted"])
		_lab.rollback_probe(config, user_id=2, project_id=1, work_date="2034-06-02",
			activity=ROLLBACK_ACTIVITY, duration_minutes=999, notes="at06")

	try:
		# 1. Clean slate: drop the slot, empty the projection, the checkpoint and
		#    the source table (order matters - with the slot gone, the deletes are
		#    not streamed).
		cleanup_source = PostgresSource(config)
		CdcPipeline(config, cleanup_source, writer, checkpoint).reset()
		cleanup_source.close()
		_lab.clear_timesheets(conn)

		# 2. Baseline rows for the snapshot to copy and the stream to change.
		state["updated"] = _lab.insert_timesheet(conn, 2, 1, "2034-05-01", "AT-06 baseline A", 60, "at06")
		state["deleted"] = _lab.insert_timesheet(conn, 2, 2, "2034-05-02", "AT-06 baseline B", 30, "at06")
		print(f"       baseline rows committed before the slot existed: "
			f"id={state['updated']} (to update), id={state['deleted']} (to delete)")

		# 3. Slot created now; every commit from here on is retained in the stream.
		pipeline = CdcPipeline(config, PausingSource(config, during_snapshot), writer, checkpoint)
		pipeline.prepare()

		# 4. Initial load. The pause callback fires inside it.
		copied = pipeline.initial_load()

		# 5. Apply what the stream captured during the snapshot.
		applied = _lab.drain_all(pipeline)

		# 6. Checks.
		postgres = _lab.postgres_rows(conn)
		projected = _lab.projected_rows(config)

		_lab.check(1, "the snapshot copied the two rows that existed when it started", 2, copied)
		_lab.check(2, "the stream delivered the INSERT, UPDATE and DELETE committed during the snapshot", 3, applied)
		_lab.check(3, "the projection is complete: the same ids as PostgreSQL",
			sorted(postgres), sorted(projected))
		_lab.check(4, "the INSERT committed during the snapshot is present", True, state["inserted"] in projected)
		_lab.check(5, "the UPDATE committed during the snapshot won over the snapshot's copy",
			("AT-06 updated during snapshot", 75),
			(projected[state["updated"]]["activity"], projected[state["updated"]]["duration_minutes"]))
		_lab.check(6, "the DELETE committed during the snapshot removed the row from both stores",
			(False, False), (state["deleted"] in postgres, state["deleted"] in projected))
		_lab.check(7, "the rolled-back INSERT reached neither store", (0, 0),
			(_lab.count_activity(postgres, ROLLBACK_ACTIVITY), _lab.count_activity(projected, ROLLBACK_ACTIVITY)))

		print()
		print("projection after AT-06:")
		for source_id, row in sorted(projected.items()):
			print(f"  _id={source_id:<3} {row['work_date']} project={row['project_id']} "
				f"{row['duration_minutes']:>4}m  {row['activity']}")
	finally:
		if pipeline is not None:
			pipeline.close()
		else:
			writer.close()
			checkpoint.close()
		conn.close()

	return _lab.summary("AT-06")


if __name__ == "__main__":
	raise SystemExit(main())
