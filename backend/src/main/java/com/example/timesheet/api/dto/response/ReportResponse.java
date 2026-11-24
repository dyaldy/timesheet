package com.example.timesheet.api.dto.response;

import java.util.List;

import com.example.timesheet.persistence.repository.ReportGroup;

/**
 * The timesheet report (FR-REPORT-01), as {@code GET /api/reports/timesheets}
 * returns it.
 *
 * <p>Two levels, because the PRD asks for both the grand total and the split
 * "per user dan project":
 *
 * <ul>
 * <li>{@code totalEntries} / {@code totalMinutes} / {@code totalHoursMinutes}
 * — the totals over every row the filters and the caller's permissions matched;
 * <li>{@code items} — one {@link ReportRow} per (user, project) group, each with
 * its own count and totals.
 * </ul>
 *
 * <p>Every total is carried twice: as minutes and as an {@code h:mm} string
 * (PRD section 4: "konversi total ke format jam-menit"). An empty result is
 * expressed honestly as totals of 0 and an empty list, never as an error or a
 * 404 — that is the one shape the frontend has to handle for "nothing matched"
 * (FR-REPORT-01).
 *
 * <p>{@code hoursMinutes} is the only formatting in the DTO. The mapping from
 * the report's read model ({@link ReportGroup}) lives here so the service is
 * left with the rules and the query with the sum; a DTO decides no
 * authorization, and the caller id is not a field of either record because a
 * report is only ever built for the caller the service has already cleared.
 */
public record ReportResponse(long totalEntries, long totalMinutes, String totalHoursMinutes, List<ReportRow> items) {

	/** One (user, project) group: who, which project, how many entries, how long. */
	public record ReportRow(long userId, String userName, long projectId, String projectCode, String projectName,
			long entryCount, long totalMinutes, String totalHoursMinutes) {
	}

	/**
	 * Builds the response from the grouped rows, deriving the grand totals by
	 * adding the groups up. An empty list yields totals of 0, {@code "0:00"}
	 * and no items.
	 */
	public static ReportResponse of(List<ReportGroup> groups) {
		List<ReportRow> rows = groups.stream().map(ReportResponse::toRow).toList();
		long totalEntries = groups.stream().mapToLong(group -> group.entryCount()).sum();
		long totalMinutes = groups.stream().mapToLong(group -> group.totalMinutes()).sum();
		return new ReportResponse(totalEntries, totalMinutes, hoursMinutes(totalMinutes), rows);
	}

	private static ReportRow toRow(ReportGroup group) {
		return new ReportRow(group.userId(), group.userName(), group.projectId(), group.projectCode(),
				group.projectName(), group.entryCount(), group.totalMinutes(), hoursMinutes(group.totalMinutes()));
	}

	/** A whole number of minutes as {@code h:mm} — 90 minutes is {@code 1:30}. */
	static String hoursMinutes(long minutes) {
		return "%d:%02d".formatted(minutes / 60, minutes % 60);
	}

}
