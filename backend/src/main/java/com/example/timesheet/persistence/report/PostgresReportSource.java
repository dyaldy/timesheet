package com.example.timesheet.persistence.report;

import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.example.timesheet.persistence.repository.ReportGroup;
import com.example.timesheet.persistence.repository.TimesheetRepository;

/**
 * The default report source: the {@code timesheets} table itself, through
 * {@link TimesheetRepository#summarize} (FR-REPORT-01).
 *
 * <p>It is a one-line adapter on purpose. The aggregation — the grouping, the
 * {@code SUM(duration_minutes)} and the ordering — stays in the repository's
 * JPQL, because that is where the other timesheet queries live and because a
 * report over PostgreSQL has no reason to be assembled in Java. All this class
 * does is present it behind {@link ReportSource}, so {@code ReportService} does
 * not know which store answered and the switch stays a configuration change.
 *
 * <p>Selected when {@code app.report.source} is {@code postgres} or unset — the
 * default, and the source the acceptance tests AT-01..AT-05 exercise.
 */
@Component
@ConditionalOnProperty(name = "app.report.source", havingValue = "postgres", matchIfMissing = true)
public class PostgresReportSource implements ReportSource {

	private final TimesheetRepository timesheetRepository;

	public PostgresReportSource(TimesheetRepository timesheetRepository) {
		this.timesheetRepository = timesheetRepository;
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>The repository query applies exactly the predicates this contract
	 * promises, and its {@code coalesce(:param, column)} filters are the same
	 * ones {@code findAllForUser} uses, so an omitted filter and a User's forced
	 * scope behave here as they do in the list.
	 */
	@Override
	public List<ReportGroup> summarize(Long scopedUserId, LocalDate dateFrom, LocalDate dateTo, Long projectId) {
		return this.timesheetRepository.summarize(scopedUserId, dateFrom, dateTo, projectId);
	}

}
