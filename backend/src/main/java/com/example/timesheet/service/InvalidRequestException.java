package com.example.timesheet.service;

/**
 * Raised when a request is structurally valid but violates an input rule the
 * DTO layer cannot express on its own — a reversed date range, an unusable
 * project, a page size out of range. Mapped to 400 by
 * {@code api/error/GlobalExceptionHandler}.
 */
public class InvalidRequestException extends RuntimeException {

	public InvalidRequestException(String message) {
		super(message);
	}

}
