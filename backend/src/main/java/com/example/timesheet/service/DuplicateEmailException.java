package com.example.timesheet.service;

/**
 * Raised when creating an account would collide with an email that is already
 * in use (FR-USER-01). Mapped to 409.
 *
 * <p>Email uniqueness is case-insensitive: the service trims and lower-cases the
 * address before storing or comparing it (see {@code docs/decisions.md},
 * 2026-11-23), so {@code Admin@Example.com} collides with
 * {@code admin@example.com}.
 */
public class DuplicateEmailException extends RuntimeException {

	/** The message for the 409 body. It names no other user's data. */
	public static final String MESSAGE = "Email is already in use";

	public DuplicateEmailException() {
		super(MESSAGE);
	}

}
