package com.example.timesheet.persistence.report;

import java.time.LocalDate;
import java.util.List;

import com.example.timesheet.persistence.repository.ReportGroup;

/**
 * Where the report's grouped totals come from (FR-REPORT-01): the one thing the
 * two report sources have in common.
 *
 * <p>Which implementation runs is decided by {@code app.report.source}
 * ({@code REPORT_SOURCE}), not by the caller:
 *
 * <ul>
 * <li>{@link PostgresReportSource} — the default. {@code SUM(duration_minutes)}
 * over the {@code timesheets} table, the same data every other endpoint reads;
 * <li>{@link MongoReportSource} — the CDC projection the {@code cdc_worker}
 * mirrors into MongoDB (PRD section 8). Selected for the "switch the report
 * source" demonstration and for AT-09, which compares the two.
 * </ul>
 *
 * <p>The contract carries one permission input and nothing else, so neither
 * implementation can widen a caller's view: {@code scopedUserId} is the single
 * user the totals may cover — the caller's own id for a User, a chosen id or
 * {@code null} for an Admin. <b>It is decided in the service layer</b>
 * ({@code ReportService}), which owns the 403 for a User asking to be filtered
 * by someone else; a source only reads what it is told to read.
 *
 * <p>Implementations return the same grouped read model, in the same order
 * (user name, then project code), so the API response — and its grand total —
 * is identical whichever store answered. An empty list means "nothing matched"
 * and is not an error.
 */
public interface ReportSource {

	/**
	 * The totals per (user, project) for the rows the filters and
	 * {@code scopedUserId} allow.
	 *
	 * @param scopedUserId the one user the totals may cover, or {@code null} for
	 * "every user" (Admin only); never {@code null} for a User
	 * @param dateFrom / {@code dateTo} inclusive bounds, either may be
	 * {@code null}
	 * @param projectId an optional single project
	 * @return one row per (user, project) group, ordered by user name then
	 * project code; empty when nothing matched
	 */
	List<ReportGroup> summarize(Long scopedUserId, LocalDate dateFrom, LocalDate dateTo, Long projectId);

}
