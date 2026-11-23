package com.example.timesheet.api.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Body of {@code POST /api/auth/login} (PRD section 5).
 *
 * <p>Only the shape of the request is validated here — present, non-blank, a
 * well-formed address. Whether the credentials are correct is a service-layer
 * decision, and the answer must not differ between the failure cases.
 */
public record LoginRequest(
		@NotBlank(message = "Email is required") @Email(message = "Email must be a valid address") String email,
		@NotBlank(message = "Password is required") String password) {
}
