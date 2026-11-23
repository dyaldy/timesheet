package com.example.timesheet.api.error;

/**
 * The body of every error response.
 *
 * <p>A single {@code message} field is all the frontend needs:
 * {@code frontend/src/api/client.ts} reads {@code body.message} to build the
 * {@code ApiError} it hands to its callers. Deliberately minimal — an error body
 * must never carry a stack trace, credentials, or another user's data (project
 * rules).
 */
public record ApiErrorResponse(String message) {
}
