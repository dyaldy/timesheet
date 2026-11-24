package com.example.timesheet.api.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/timesheets} (FR-TIME-01) and of
 * {@code PUT /api/timesheets/{id}} (FR-TIME-03): work date, project, activity,
 * minutes and optional notes.
 *
 * <p>One record for both, because a PUT here is a full replacement with exactly
 * the same fields as a create — keeping them together means the duration and
 * project rules cannot drift between the two endpoints.
 *
 * <p>No owner field exists on this record on purpose — the owner is the session
 * user (project rules), so a {@code userId} in the body is simply not bound.
 *
 * <p>{@code durationMinutes} is a {@link BigDecimal} rather than an
 * {@code Integer} so that a fractional value is answered with a 400 instead of
 * being silently truncated: JSON has no integer type, and a binder that accepts
 * {@code 90.5} into an {@code int} would round it to 90 and accept it, which
 * AT-03 forbids. {@code @Digits(fraction = 0)} rejects a fractional value,
 * {@code @Positive} rejects 0 and negatives, and {@code @NotNull} rejects an
 * absent one; {@code TimesheetService} checks the same thing again.
 */
public record TimesheetRequest(
		@NotNull(message = "Work date is required") LocalDate workDate,
		@NotNull(message = "Project is required") Long projectId,
		@NotBlank(message = "Activity is required")
		@Size(max = 200, message = "Activity must be at most 200 characters") String activity,
		@NotNull(message = "Duration is required")
		@Positive(message = "Duration must be greater than 0")
		@Digits(integer = 7, fraction = 0, message = "Duration must be a whole number of minutes")
		BigDecimal durationMinutes,
		@Size(max = 1000, message = "Notes must be at most 1000 characters") String notes) {
}
