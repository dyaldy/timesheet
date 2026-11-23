package com.example.timesheet.api.dto.response;

import com.example.timesheet.api.dto.UserStatus;
import com.example.timesheet.persistence.entity.UserEntity;

/**
 * An account as the admin API exposes it (FR-USER-01/02).
 *
 * <p>It carries no {@code password_hash} — the record has no such field, so the
 * hash cannot leak through this DTO. {@code status} is the API spelling of the
 * boolean {@code active} column.
 */
public record UserResponse(Long id, String name, String email, String role, UserStatus status) {

	public static UserResponse of(UserEntity user) {
		return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole().name(),
				UserStatus.of(user.isActive()));
	}

}
