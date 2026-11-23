package com.example.timesheet.service;

import java.security.Principal;

import com.example.timesheet.persistence.entity.Role;
import com.example.timesheet.persistence.entity.UserEntity;

/**
 * The identity of the logged-in account.
 *
 * <p>This is what is stored in the server-side session as the Spring Security
 * principal, and it is the only thing services read from the session — never a
 * {@code user_id} from a request body (project rules). It deliberately carries
 * no password hash.
 */
public record AuthenticatedUser(Long id, String name, String email, Role role) implements Principal {

	public static AuthenticatedUser of(UserEntity user) {
		return new AuthenticatedUser(user.getId(), user.getName(), user.getEmail(), user.getRole());
	}

	@Override
	public String getName() {
		return this.email;
	}

}
