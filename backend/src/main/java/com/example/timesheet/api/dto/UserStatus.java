package com.example.timesheet.api.dto;

/**
 * The API spelling of the boolean {@code active} column.
 *
 * <p>PRD section 4 names the column {@code active} (boolean) while PRD section 5
 * and FR-USER-02 describe the HTTP field as {@code status} with the values
 * {@code ACTIVE} / {@code INACTIVE}. The boolean &lt;-&gt; status mapping lives
 * in the DTO layer, not in the database — see {@code docs/decisions.md},
 * 2026-11-23.
 */
public enum UserStatus {

	ACTIVE,
	INACTIVE;

	public static UserStatus of(boolean active) {
		return active ? ACTIVE : INACTIVE;
	}

	public boolean isActive() {
		return this == ACTIVE;
	}

}
