package com.example.timesheet.api.dto.request;

import com.example.timesheet.persistence.entity.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/users} (FR-USER-01): admin creates an account with a
 * name, email, role and initial credentials.
 *
 * <p>Only the shape is validated here. Whether the email is already taken is a
 * service decision (409). The column widths are checked here too, so an
 * over-long value is a clean 400 rather than a database error.
 *
 * <p>{@code status} is not part of the request: a new account starts active.
 */
public record UserCreateRequest(
		@NotBlank(message = "Name is required") @Size(max = 120, message = "Name must be at most 120 characters") String name,
		@NotBlank(message = "Email is required") @Email(message = "Email must be a valid address")
		@Size(max = 254, message = "Email must be at most 254 characters") String email,
		@NotBlank(message = "Password is required")
		@Size(max = 72, message = "Password must be at most 72 characters") String password,
		@NotNull(message = "Role is required") Role role) {
}
