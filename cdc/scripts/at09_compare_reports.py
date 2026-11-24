"""AT-09 - the PostgreSQL and MongoDB recaps agree (PRD section 6/8).

Scenario (PRD): "Bandingkan rekap PostgreSQL dan MongoDB setelah sinkronisasi
dengan filter dan akun yang sama."

What it proves (FR-CDC-04)
--------------------------
After the worker has synced, the endpoint's own aggregation - the (user, project)
grouping of FR-REPORT-01, which both ReportSource implementations produce - gives
the same totals from the two stores, for the same filters and the same account.
The script runs that aggregation directly against both stores for an Admin view
and a scoped User view. Names (user name, project code/name) come from PostgreSQL
on both sides, exactly as MongoReportSource reads them; the projection itself
stores only ids and timesheet data.

The endpoint-level comparison (MongoReportSource behind GET /api/reports with
REPORT_SOURCE=mongo) is covered by the backend test AT09MongoReportTest; this
script is the end-to-end check that the *worker's* output agrees with the source.
"""

from __future__ import annotations

from typing import Any

import _lab
from _lab import CheckpointStore, CdcPipeline, Config, PostgresSource, ProjectionWriter

# Group tuple shared by both sides, matching ReportGroup field for field.
Group = tuple[int, str, int, str, str, int, int]


def postgres_report(connection: Any, scoped_user_id: int | None, date_from: str, date_to: str,
		project_id: int | None) -> list[Group]:
	"""The report aggregation of FR-REPORT-01, over PostgreSQL."""
	with connection.cursor() as cur:
		cur.execute(
			"""
			select u.id as user_id, u.name as user_name,
			       p.id as project_id, p.code as project_code, p.name as project_name,
			       count(t.id) as entry_count, sum(t.duration_minutes) as total_minutes
			  from timesheets t
			  join users u on u.id = t.user_id
			  join projects p on p.id = t.project_id
			 where (%(scoped_user_id)s::bigint is null or t.user_id = %(scoped_user_id)s::bigint)
			   and t.work_date >= %(date_from)s::date
			   and t.work_date <= %(date_to)s::date
			   and (%(project_id)s::bigint is null or t.project_id = %(project_id)s::bigint)
			 group by u.id, u.name, p.id, p.code, p.name
			 order by u.name asc, p.code asc
			""",
			{"scoped_user_id": scoped_user_id, "date_from": date_from, "date_to": date_to, "project_id": project_id},
		)
		return [
			(int(row["user_id"]), row["user_name"], int(row["project_id"]), row["project_code"],
				row["project_name"], int(row["entry_count"]), int(row["total_minutes"]))
			for row in cur.fetchall()
		]


def name_lookup(connection: Any) -> dict[tuple[int, int], tuple[str, str, str]]:
	"""user name / project code / project name by (user id, project id)."""
	with connection.cursor() as cur:
		cur.execute(
			"select u.id as user_id, u.name as user_name, p.id as project_id, p.code as project_code,"
			" p.name as project_name from users u cross join projects p")
		return {
			(int(row["user_id"]), int(row["project_id"])): (row["user_name"], row["project_code"], row["project_name"])
			for row in cur.fetchall()
		}


def mongo_report(writer: ProjectionWriter, names: dict[tuple[int, int], tuple[str, str, str]],
		scoped_user_id: int | None, date_from: str, date_to: str, project_id: int | None) -> list[Group]:
	"""The same aggregation, over the timesheet_projection collection."""
	match: dict[str, Any] = {"work_date": {"$gte": date_from, "$lte": date_to}}
	if scoped_user_id is not None:
		match["user_id"] = scoped_user_id
	if project_id is not None:
		match["project_id"] = project_id

	groups = writer.collection.aggregate([
		{"$match": match},
		{"$group": {"_id": {"user_id": "$user_id", "project_id": "$project_id"},
			"entry_count": {"$sum": 1}, "total_minutes": {"$sum": "$duration_minutes"}}},
	])
	rows: list[Group] = []
	for group in groups:
		user_id = int(group["_id"]["user_id"])
		project_key = int(group["_id"]["project_id"])
		user_name, project_code, project_name = names[(user_id, project_key)]
		rows.append((user_id, user_name, project_key, project_code, project_name,
			int(group["entry_count"]), int(group["total_minutes"])))
	rows.sort(key=lambda row: (row[1], row[3]))
	return rows


def main() -> int:
	config = Config.from_env()
	conn = _lab.change_connection(config)
	writer = ProjectionWriter(config)
	checkpoint = CheckpointStore(config)
	source = PostgresSource(config)
	pipeline = CdcPipeline(config, source, writer, checkpoint)

	try:
		# 0. Clean slate, then sync so the projection follows every commit.
		pipeline.reset()
		_lab.clear_timesheets(conn)
		pipeline.prepare()

		# 1. Fictional report data: two users, two projects, July 2034.
		budi_project_one = _lab.insert_timesheet(conn, 2, 1, "2034-07-05", "AT-09 Budi Apollo 1", 60, "at09")
		_lab.insert_timesheet(conn, 2, 1, "2034-07-06", "AT-09 Budi Apollo 2", 90, "at09")
		budi_internal = _lab.insert_timesheet(conn, 2, 2, "2034-07-07", "AT-09 Budi Internal", 30, "at09")
		_lab.insert_timesheet(conn, 1, 1, "2034-07-08", "AT-09 Admin Apollo", 120, "at09")
		_lab.drain_all(pipeline)

		# 2. Keep changing: an UPDATE, a DELETE and an INSERT. The recap must
		#    follow the changes, not just a one-off snapshot.
		_lab.update_timesheet(conn, budi_project_one, duration_minutes=75)
		_lab.delete_timesheet(conn, budi_internal)
		_lab.insert_timesheet(conn, 2, 1, "2034-07-09", "AT-09 Budi Apollo 3", 45, "at09")
		_lab.drain_all(pipeline)

		names = name_lookup(conn)
		scenarios: list[tuple[str, int | None, str, str, int | None]] = [
			("Admin, whole period", None, "2034-07-01", "2034-07-31", None),
			("User Budi (id 2), whole period", 2, "2034-07-01", "2034-07-31", None),
			("Admin, project Apollo (id 1) only", None, "2034-07-01", "2034-07-31", 1),
		]

		# 3. The comparison must not be vacuous: the period must hold rows.
		admin_rows = postgres_report(conn, None, "2034-07-01", "2034-07-31", None)
		_lab.check(1, "the compared period holds report rows", True, sum(row[5] for row in admin_rows) > 0)

		for number, (label, scoped, date_from, date_to, project) in enumerate(scenarios, start=2):
			expected = postgres_report(conn, scoped, date_from, date_to, project)
			actual = mongo_report(writer, names, scoped, date_from, date_to, project)
			_lab.check(number, f"PostgreSQL and MongoDB recaps are identical - {label}", expected, actual)

		print()
		print("Admin recap, 2034-07 (user, project, entries, minutes):")
		for user_id, user_name, project_id, project_code, _project_name, entry_count, minutes in admin_rows:
			print(f"  user={user_id} {user_name:<12} project={project_id} {project_code:<9} "
				f"entries={entry_count} minutes={minutes}")
	finally:
		pipeline.close()
		conn.close()

	return _lab.summary("AT-09")


if __name__ == "__main__":
	raise SystemExit(main())
