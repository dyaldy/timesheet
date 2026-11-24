"""AT-07 - a change made while MongoDB is stopped (PRD section 6/8).

Scenario (PRD): "Hentikan worker atau MongoDB, buat perubahan, lalu jalankan
kembali. Pastikan data lengkap dan bebas duplikasi."

What it proves (FR-CDC-03)
--------------------------
The durable resume point is the replication slot, and the worker advances the
slot only *after* a change has been written to MongoDB. So an outage that starts
after a change was committed but before it was applied loses nothing: the change
stays in the slot and the next run applies it. Every write is an idempotent
upsert/delete keyed by the source id, so catching up cannot duplicate a document.

"Stop the worker" and "stop MongoDB" are the same test from the data's point of
view - the worker only runs when this script runs it, and changes made between
runs wait in the slot. The script stops the real MongoDB container, which is the
stronger of the two and also exercises the driver's reconnect behaviour.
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
		# 0. Clean slate, then bring the projection in step with PostgreSQL.
		pipeline.reset()
		_lab.clear_timesheets(conn)
		pipeline.prepare()
		pipeline.run_once()

		_lab.check(1, "projection matches PostgreSQL before the outage",
			_lab.fingerprint(_lab.postgres_rows(conn)), _lab.fingerprint(_lab.projected_rows(config)))

		# 1. Stop MongoDB for real.
		print(f"       docker stop {_lab.MONGO_CONTAINER}")
		_lab.docker("stop", _lab.MONGO_CONTAINER)
		_lab.check(2, "MongoDB is stopped", "exited",
			_lab.docker("inspect", "-f", "{{.State.Status}}", _lab.MONGO_CONTAINER))

		# 2. Commit a change while the target is down.
		new_id = _lab.insert_timesheet(conn, 2, 1, "2034-06-10", "AT-07 inserted while MongoDB down", 120, "at07")
		lsn_before = source.confirmed_lsn()

		# 3. The worker cannot apply it: the write fails and the slot must not move.
		raised: Exception | None = None
		try:
			pipeline.drain_once()
		except Exception as error:  # noqa: BLE001 - the failure is the point of the step
			raised = error
		print(f"       drain failed with: {type(raised).__name__}: {raised}" if raised else "       drain did not fail")
		_lab.check(3, "the drain fails while MongoDB is down", True, raised is not None)
		_lab.check(4, "the slot did not advance, so the change is still pending", lsn_before, source.confirmed_lsn())
		_lab.check(5, "the pending change is still sitting in the slot", 1,
			len(_lab.pending_data_changes(source, config.batch_size)))

		# 4. Restart MongoDB and let the worker catch up.
		print(f"       docker start {_lab.MONGO_CONTAINER}")
		_lab.docker("start", _lab.MONGO_CONTAINER)
		_lab.check(6, "MongoDB is healthy again", "healthy", _lab.wait_for_mongo_healthy())

		applied = _lab.drain_all(pipeline)
		_lab.check(7, "the missed change is applied on the next run", 1, applied)

		postgres = _lab.postgres_rows(conn)
		projected = _lab.projected_rows(config)
		_lab.check(8, "the projection is complete and free of duplicates",
			_lab.fingerprint(postgres), _lab.fingerprint(projected))
		_lab.check(9, "exactly one document per source row (no duplicates)", len(postgres), len(projected))
		_lab.check(10, "the row created during the outage is present, unchanged",
			120, projected[new_id]["duration_minutes"])
	finally:
		pipeline.close()
		conn.close()

	return _lab.summary("AT-07")


if __name__ == "__main__":
	raise SystemExit(main())
