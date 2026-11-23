package com.example.timesheet.api.error;

import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.example.timesheet.service.InvalidCredentialsException;
import com.example.timesheet.service.NotAuthenticatedException;

/**
 * Turns the exceptions the service layer raises into HTTP responses, so no
 * controller has to catch anything: the API layer owns the status codes
 * (three-layer rule).
 *
 * <p>Only the errors P2 can produce are mapped. 403 (no role), 404, 409 and 503
 * get their handlers in the phases that introduce those failures. Errors raised
 * before a controller is reached — 401 with no session, 403 from the filter
 * chain — are answered in {@code config/SecurityConfig} instead.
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

}
