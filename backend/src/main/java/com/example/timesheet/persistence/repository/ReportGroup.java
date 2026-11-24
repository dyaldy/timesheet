package com.example.timesheet.persistence.repository;

/**
 * One (user, project) group of the report query (FR-REPORT-01): how many
 * entries matched and how many minutes they add up to.
 *
 * <p>It is a read model for {@link TimesheetRepository#summarize}, built by the
 * JPQL constructor expression there — not an entity, so it is never persisted
 * and never managed by Hibernate. The service turns it into the API response;
 * the numbers stay in minutes until then, because storing or caching a
 * formatted total is exactly what the rules forbid ("never store or cache
 * totals").
 *
 * <p>The types mirror what JPQL returns: {@code count} and {@code sum} come back
 * as {@code Long}, so the fields are boxed rather than primitive and the
 * constructor expression binds without conversion.
 */
public record ReportGroup(Long userId, String userName, Long projectId, String projectCode, String projectName,
		Long entryCount, Long totalMinutes) {
}
