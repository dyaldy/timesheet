package com.example.timesheet.service;

/**
 * Raised when the caller is authenticated but the operation is not allowed for
 * their role or would break a business invariant. Mapped to 403.
 *
 * <p>This is the Service-layer half of authorization: the filter chain already
 * restricts {@code /api/users/**} to ADMIN, and these checks re-run inside the
 * service, as the project rules require.
 */
public class ForbiddenException extends RuntimeException {

	/** Generic message, used when a non-admin reaches an admin-only operation. */
	public static final String MESSAGE = "Access denied";

	public ForbiddenException() {
		super(MESSAGE);
	}

	/** A specific reason, e.g. why an admin cannot deactivate their own account. */
	public ForbiddenException(String message) {
		super(message);
	}

}
