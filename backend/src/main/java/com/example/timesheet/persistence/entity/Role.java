package com.example.timesheet.persistence.entity;

/**
 * The two roles from PRD section 2. Stored in {@code users.role} as text
 * (see the {@code ck_users_role} CHECK constraint in {@code V1__init.sql}).
 */
public enum Role {
	ADMIN,
	USER
}
