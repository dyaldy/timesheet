package com.example.timesheet.service;

/**
 * Raised when {@code /api/timesheets/{id}} names an entry that does not exist,
 * or one that is not visible to the caller at all. Mapped to 404.
 *
 * <p>The second case is deliberate. A User asking for another user's entry gets
 * the same 404 as for an id that does not exist, so the endpoint cannot be used
 * to probe which entries exist or how many there are (PRD section 2,
 * {@code docs/decisions.md} 2026-11-24).
 *
 * <p>An Admin does see every entry (PRD section 2: "Baca timesheet milik user
 * lain | Ya"), so an Admin write on someone else's row is a
 * {@link ForbiddenException} (403) instead — the row is visible, the operation
 * is not allowed.
 */
public class TimesheetNotFoundException extends RuntimeException {

	public static final String MESSAGE = "Timesheet not found";

	public TimesheetNotFoundException() {
		super(MESSAGE);
	}

}
