package com.example.timesheet.service;

/**
 * A failed login (FR-AUTH-01).
 *
 * <p>An unknown email, a wrong password and an inactive account all raise this
 * same exception with the same message, so the response cannot be used to tell
 * which case occurred (see {@code docs/decisions.md}, 2026-11-23).
 */
public class InvalidCredentialsException extends RuntimeException {

	/** The single login failure message, used for all three failure cases. */
	public static final String MESSAGE = "Invalid email or password";

	public InvalidCredentialsException() {
		super(MESSAGE);
	}

}
