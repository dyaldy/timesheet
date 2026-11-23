package com.example.timesheet.service;

/**
 * Raised when a request needs an authenticated, still-active user but the
 * session does not provide one. Mapped to 401.
 */
public class NotAuthenticatedException extends RuntimeException {

	/**
	 * The one message for "no usable session". The filter chain uses it too, for
	 * the requests that never reach a controller, so both look identical to the
	 * caller.
	 */
	public static final String MESSAGE = "Authentication required";

	public NotAuthenticatedException() {
		super(MESSAGE);
	}

}
