package com.example.timesheet.api.dto.response;

import com.example.timesheet.service.AuthenticatedUser;

/**
 * Identity and role of the logged-in account: the body of {@code GET /api/me},
 * and also returned by a successful login so the caller does not need a second
 * request (PRD section 5).
 *
 * <p>It is built from {@link AuthenticatedUser}, which has no password hash
 * field, so {@code password_hash} cannot leak through this DTO.
 */
public record MeResponse(Long id, String name, String email, String role) {

	public static MeResponse of(AuthenticatedUser user) {
		return new MeResponse(user.id(), user.name(), user.email(), user.role().name());
	}

}
