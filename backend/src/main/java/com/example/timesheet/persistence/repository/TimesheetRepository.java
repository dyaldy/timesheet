package com.example.timesheet.persistence.repository;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.timesheet.persistence.entity.TimesheetEntity;

public interface TimesheetRepository extends JpaRepository<TimesheetEntity, Long> {

	/**
	 * One page of the caller's own entries (FR-TIME-02), filtered by period and
	 * project. Every filter is optional: {@code null} means "no constraint" on
	 * that field.
	 *
	 * <p>The {@code user_id} predicate is always present, so the query cannot
	 * return another account's row even if a caller passes a project or a period
	 * that would match one — that is what keeps a User out of other users' data
	 * through the list (PRD section 2, project rules).
	 *
	 * <p>{@code dateFrom} / {@code dateTo} are inclusive bounds (PRD section 4);
	 * rejecting a reversed range is a service decision (400), not a query.
	 *
	 * <p>An absent filter is expressed as {@code coalesce(:param, column)} rather
	 * than {@code :param is null or ...}: PostgreSQL cannot infer the type of a
	 * parameter that only ever appears next to {@code is null} (it fails with
	 * "could not determine data type of parameter"), while {@code coalesce} takes
	 * its type from the column. Either form means the same thing here — the
	 * predicate is true when the parameter is {@code null}.
	 *
	 * <p>{@code @EntityGraph} fetches the project in the same query, because the
	 * response shows its code and name while Hibernate runs with
	 * {@code open-in-view: false} — a lazy load in the controller would throw.
	 * The graph applies to this query only; Spring Data derives the count query
	 * from it without the fetch.
	 */
	@EntityGraph(attributePaths = "project")
	@Query("""
			select t from TimesheetEntity t
			where t.user.id = :userId
			  and t.workDate >= coalesce(:dateFrom, t.workDate)
			  and t.workDate <= coalesce(:dateTo, t.workDate)
			  and t.project.id = coalesce(:projectId, t.project.id)
			""")
	Page<TimesheetEntity> findAllForUser(@Param("userId") Long userId, @Param("dateFrom") LocalDate dateFrom,
			@Param("dateTo") LocalDate dateTo, @Param("projectId") Long projectId, Pageable pageable);

	/**
	 * One entry by id with its project fetched, for the detail and update
	 * responses (FR-TIME-02/03).
	 *
	 * <p>The fetch matters for the same reason as above: the response shows the
	 * project's code and name, Hibernate runs with {@code open-in-view: false},
	 * and the controller maps the entity after the service transaction has
	 * closed — so a lazy project would throw there rather than load.
	 *
	 * <p>This query answers "does this row exist"; whether the caller may see or
	 * change it is a service decision, not a query.
	 */
	@EntityGraph(attributePaths = "project")
	@Query("select t from TimesheetEntity t where t.id = :id")
	Optional<TimesheetEntity> findByIdWithProject(@Param("id") Long id);

}
