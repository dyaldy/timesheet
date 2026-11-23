package com.example.timesheet.service;

/**
 * Raised when {@code PATCH /api/users/{id}} names an account that does not
 * exist. Mapped to 404.
 */
public class UserNotFoundException extends RuntimeException {

	public static final String MESSAGE = "User not found";

	public UserNotFoundException() {
		super(MESSAGE);
	}

}
