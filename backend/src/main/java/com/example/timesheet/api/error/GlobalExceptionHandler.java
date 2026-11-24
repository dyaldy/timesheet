package com.example.timesheet.api.error;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.example.timesheet.persistence.report.ReportSourceUnavailableException;
import com.example.timesheet.service.DuplicateEmailException;
import com.example.timesheet.service.ForbiddenException;
import com.example.timesheet.service.InvalidCredentialsException;
import com.example.timesheet.service.InvalidRequestException;
import com.example.timesheet.service.NotAuthenticatedException;
import com.example.timesheet.service.TimesheetNotFoundException;
import com.example.timesheet.service.UserNotFoundException;

/**
 * Turns the exceptions the service layer raises into HTTP responses, so no
 * controller has to catch anything: the API layer owns the status codes
 * (three-layer rule).
 *
 * <p>Errors raised before a controller is reached — 401 with no session, 403
 * from the filter chain — are answered in {@code config/SecurityConfig} instead.
 * The one 503 is the report's: it comes from the {@code mongo} report source,
 * which raises it when MongoDB cannot be read or when it can but the CDC initial
 * load has not finished, so the mirror is still incomplete (PRD section 5,
 * FR-CDC-01; {@code docs/decisions.md}, 2026-11-24). The default PostgreSQL
 * source never produces it.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	/**
	 * A failed login: wrong password, unknown email, or an inactive account.
	 * Always 401 and always the same message, so the response cannot be used to
	 * tell the three cases apart (FR-AUTH-01, {@code docs/decisions.md}).
	 */
	@ExceptionHandler(InvalidCredentialsException.class)
	ResponseEntity<ApiErrorResponse> handleInvalidCredentials(InvalidCredentialsException exception) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * The session is gone, or the account was deactivated after logging in
	 * (FR-AUTH-02). 401 rather than 403, so the SPA returns the user to the
	 * login page.
	 */
	@ExceptionHandler(NotAuthenticatedException.class)
	ResponseEntity<ApiErrorResponse> handleNotAuthenticated(NotAuthenticatedException exception) {
		return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * A structurally invalid request body — a missing email, a malformed
	 * address. 400, with one message naming the offending fields so the form can
	 * show it without any business rule being involved.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException exception) {
		String message = exception.getBindingResult().getFieldErrors().stream()
			.map(error -> error.getField() + ": " + error.getDefaultMessage())
			.collect(Collectors.joining("; "));
		return ResponseEntity.badRequest().body(new ApiErrorResponse(message.isEmpty() ? "Invalid request" : message));
	}

	/**
	 * A request that is well-formed but breaks an input rule the DTO cannot
	 * express — a reversed date range, an unknown or inactive project, a page
	 * size out of range (FR-TIME-01/02, FR-REPORT-01). 400, with the service's
	 * own message so the form can show it.
	 */
	@ExceptionHandler(InvalidRequestException.class)
	ResponseEntity<ApiErrorResponse> handleInvalidRequest(InvalidRequestException exception) {
		return ResponseEntity.badRequest().body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * A body that is not valid JSON, or carries a value the target type does not
	 * accept (an unknown {@code role} or {@code status}, for instance). 400, so a
	 * bad enum value is not answered as a 500.
	 */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException exception) {
		return ResponseEntity.badRequest().body(new ApiErrorResponse("Malformed or invalid request body"));
	}

	/**
	 * Creating an account with an email that is already in use — FR-USER-01. 409,
	 * the status the PRD maps to an email conflict.
	 */
	@ExceptionHandler(DuplicateEmailException.class)
	ResponseEntity<ApiErrorResponse> handleDuplicateEmail(DuplicateEmailException exception) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiErrorResponse(exception.getMessage()));
	}

	/** Patching an account that does not exist. 404. */
	@ExceptionHandler(UserNotFoundException.class)
	ResponseEntity<ApiErrorResponse> handleUserNotFound(UserNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * An entry id that does not exist, or one that is not visible to the caller
	 * (FR-TIME-02/03/04). 404, not 403, so a User cannot probe ids for entries
	 * that exist and belong to someone else — the reasoning is in
	 * {@code docs/decisions.md} (2026-11-24).
	 */
	@ExceptionHandler(TimesheetNotFoundException.class)
	ResponseEntity<ApiErrorResponse> handleTimesheetNotFound(TimesheetNotFoundException exception) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * An operation the caller's role does not allow, or one that would break a
	 * business invariant (deactivating your own account, removing the last active
	 * admin). 403.
	 */
	@ExceptionHandler(ForbiddenException.class)
	ResponseEntity<ApiErrorResponse> handleForbidden(ForbiddenException exception) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiErrorResponse(exception.getMessage()));
	}

	/**
	 * The report's chosen data source cannot answer: MongoDB is unreachable, or it
	 * is reachable but the CDC initial load has not finished so the projection is
	 * still incomplete (PRD section 5, FR-CDC-01/FR-CDC-04). 503 — "report data
	 * source unavailable or not ready" — rather than a 500, because nothing is
	 * broken: the same request is expected to succeed once the worker has caught
	 * up. The message is the source's own and carries no connection string.
	 */
	@ExceptionHandler(ReportSourceUnavailableException.class)
	ResponseEntity<ApiErrorResponse> handleReportSourceUnavailable(ReportSourceUnavailableException exception) {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiErrorResponse(exception.getMessage()));
	}

}
