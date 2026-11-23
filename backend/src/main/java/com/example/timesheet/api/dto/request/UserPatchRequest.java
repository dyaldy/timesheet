package com.example.timesheet.api.dto.request;

import com.example.timesheet.api.dto.UserStatus;
import com.example.timesheet.persistence.entity.Role;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /api/users/{id}} (FR-USER-02).
 *
 * <p>Every field is optional: {@code null} means "leave unchanged". Only
 * {@code name}, {@code role} and {@code status} exist on this record, so an
 * {@code email} or {@code password} sent by a client is simply not bound and
 * cannot modify the account (project rules: "PATCH changes only name, role and
 * status").
 */
public record UserPatchRequest(
		@Pattern(regexp = ".*\\S.*", message = "Name must not be blank")
		@Size(max = 120, message = "Name must be at most 120 characters") String name,
		Role role,
		UserStatus status) {
}
