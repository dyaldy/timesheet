package com.example.timesheet.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.api.dto.response.ReportResponse;
import com.example.timesheet.persistence.entity.Role;
import com.example.timesheet.persistence.report.ReportSource;
import com.example.timesheet.persistence.repository.ReportGroup;

/**
 * The timesheet report (FR-REPORT-01/02).
 *
 * <p>The single rule this class owns is <b>whose rows a report may cover</b>,
 * and it is decided here rather than in the query or the UI:
 *
 * <ul>
 * <li>a <b>User</b> only ever sees their own totals. The scope is forced to the
 * session user's id, so the query cannot return anyone else's minutes; asking
 * for another user is not silently ignored but refused with 403, so the caller
 * learns the filter is not theirs to use (FR-REPORT-02);
 * <li>an <b>Admin</b> may see every user's totals, or narrow to one by id
 * (PRD section 2: "Admin dapat memfilter rekap berdasarkan user").
 * </ul>
 *
 * <p>The totals themselves are never stored or cached: every request re-runs
 * {@code SUM(duration_minutes)} over the rows matching the filters (project
 * rules). The inclusive-range rule and the reversed-range 400 match the
 * timesheet list, and the empty case is a normal 200 with totals of 0 and an
 * empty list, not an error.
 *
 * <p><b>Where the rows come from is not decided here.</b> The class delegates to
 * whatever {@link ReportSource} the configuration selected — PostgreSQL by
 * default, or the CDC projection in MongoDB when {@code REPORT_SOURCE=mongo}
 * (PRD section 8). What stays here is the part that must never move: the scope,
 * the 403 and the 400 are the same for both stores, so switching the source
 * cannot change who sees what or how a bad request is answered. The one response
 * this class does not produce is 503, and it can only come from the MongoDB
 * source, which raises it when MongoDB is unreadable or its initial load has not
 * finished; {@code api/error/GlobalExceptionHandler} maps it.
 */
@Service
public class ReportService {

	/** A User may not use the admin-only user filter on their own report (FR-REPORT-02). */
	public static final String USER_FILTER_MESSAGE = "Only an admin may filter the report by another user";

	private final ReportSource reportSource;

	private final CurrentUserProvider currentUserProvider;

	public ReportService(ReportSource reportSource, CurrentUserProvider currentUserProvider) {
		this.reportSource = reportSource;
		this.currentUserProvider = currentUserProvider;
	}

	/**
	 * The caller's report over the entries the filters and their role allow.
	 *
	 * @param dateFrom / {@code dateTo} inclusive bounds, either may be {@code null}
	 * @param projectId an optional single project
	 * @param userId an optional user filter; an Admin may choose any user, a User
	 * only themselves
	 * @return the grouped totals plus the grand total; totals of 0 and an empty
	 * list when nothing matched
	 * @throws InvalidRequestException (400) for a reversed date range
	 * @throws ForbiddenException (403) when a User asks to be filtered by another
	 * user
	 * @throws com.example.timesheet.persistence.report.ReportSourceUnavailableException
	 * (503) when the selected source is the MongoDB projection and it cannot be
	 * read, or its initial load has not finished
	 */
	@Transactional(readOnly = true)
	public ReportResponse summarize(LocalDate dateFrom, LocalDate dateTo, Long projectId, Long userId) {
		AuthenticatedUser caller = this.currentUserProvider.requireCurrent();
		requireOrderedRange(dateFrom, dateTo);

		Long scopedUserId = resolveUserScope(caller, userId);
		List<ReportGroup> groups = this.reportSource.summarize(scopedUserId, dateFrom, dateTo, projectId);
		return ReportResponse.of(groups);
	}

	/**
	 * The user id the query is scoped to, or {@code null} for "every user".
	 *
	 * <p>For a User the scope is always their own id and never {@code null}, so
	 * the report cannot leak another account's totals even if the query is
	 * tampered with; a filter naming someone else is refused rather than
	 * ignored, so the caller is told the option is admin-only. For an Admin the
	 * requested id is passed through — {@code null} meaning "all users".
	 */
	private static Long resolveUserScope(AuthenticatedUser caller, Long requestedUserId) {
		if (caller.role() == Role.ADMIN) {
			return requestedUserId;
		}
		if (requestedUserId != null && !requestedUserId.equals(caller.id())) {
			throw new ForbiddenException(USER_FILTER_MESSAGE);
		}
		return caller.id();
	}

	/**
	 * {@code dateFrom} / {@code dateTo} are inclusive and must be in order
	 * (PRD section 4). The message is shared with the timesheet list, because it
	 * is the same rule.
	 */
	private static void requireOrderedRange(LocalDate dateFrom, LocalDate dateTo) {
		if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
			throw new InvalidRequestException(TimesheetService.DATE_RANGE_MESSAGE);
		}
	}

}
