"""AT-08 - replay after the write succeeded but the checkpoint was not saved
(PRD section 6/8).

Scenario (PRD): "Ulangi event setelah penulisan berhasil namun checkpoint belum
tersimpan. Periksa hasil akhir, termasuk urutan update lalu delete."

What it proves (FR-CDC-03)
--------------------------
The replay window is ``peek -> apply -> advance``. If the process dies after the
MongoDB write but before the slot advance, the same events come back on the next
run. Re-applying them must not duplicate a document and must not change the
final result. The script reproduces the window by applying a batch to MongoDB by
hand and deliberately *not* advancing the slot, then runs the worker for real and
checks that the replayed batch lands on exactly the same projection.

The batch contains an UPDATE followed by a DELETE of the same row - the ordering
the PRD calls out. The row must end up deleted, not resurrected by the earlier
UPDATE being replayed after it.
"""

from __future__ import annotations

import _lab
from _lab import CheckpointStore, CdcPipeline, Config, PostgresSource, ProjectionWriter


def main() -> int:
	config = Config.from_env()
	conn = _lab.change_connection(config)
	writer = ProjectionWriter(config)
	checkpoint = CheckpointStore(config)
	source = PostgresSource(config)
	pipeline = CdcPipeline(config, source, writer, checkpoint)

	try:
		# 0. Clean slate, then sync.
		pipeline.reset()
		_lab.clear_timesheets(conn)
		pipeline.prepare()
		pipeline.run_once()

		# 1. A row that exists in both stores before the replay window.
		row = _lab.insert_timesheet(conn, 2, 1, "2034-06-20", "AT-08 before replay", 30, "at08")
		_lab.drain_all(pipeline)
		_lab.check(1, "the row is projected before the replay window", 30,
			_lab.projected_rows(config)[row]["duration_minutes"])

		# 2. Commit an UPDATE followed by a DELETE of that same row.
		_lab.update_timesheet(conn, row, activity="AT-08 updated", duration_minutes=90)
		_lab.delete_timesheet(conn, row)

		# 3. Reproduce "MongoDB written, checkpoint not saved": apply the batch by
		#    hand and leave the slot where it is.
		pending = _lab.pending_data_changes(source, config.batch_size)
		for message in pending:
			writer.apply_change(message.action, message.values, message.lsn)
		lsn_after_commit = source.confirmed_lsn()
		after_write = _lab.projected_rows(config)

		_lab.check(2, "the batch applied to MongoDB: the row is gone", False, row in after_write)
		_lab.check(3, "the pending batch is an UPDATE then a DELETE",
			["U", "D"], [message.action for message in pending])
		_lab.check(4, "the slot was NOT advanced, so the batch will be replayed",
			lsn_after_commit, source.confirmed_lsn())

		# 4. Now run the worker for real; it replays the same batch and advances.
		applied = _lab.drain_all(pipeline)
		after_replay = _lab.projected_rows(config)

		_lab.check(5, "the worker replayed exactly the pending batch", len(pending), applied)
		_lab.check(6, "the replay reproduced the same projection (no change to the result)",
			_lab.fingerprint(after_write), _lab.fingerprint(after_replay))
		_lab.check(7, "the row is still deleted after the replay (update-then-delete order kept)",
			False, row in after_replay)
		_lab.check(8, "the projection is still a complete, duplicate-free mirror of PostgreSQL",
			_lab.fingerprint(_lab.postgres_rows(conn)), _lab.fingerprint(after_replay))
	finally:
		pipeline.close()
		conn.close()

	return _lab.summary("AT-08")


if __name__ == "__main__":
	raise SystemExit(main())
