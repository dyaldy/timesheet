package com.example.timesheet.persistence.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.timesheet.persistence.entity.Role;
import com.example.timesheet.persistence.entity.UserEntity;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

	/**
	 * Looks up an account by its login email. Both the create flow and this
	 * lookup use the normalised (trimmed, lower-cased) address, so the comparison
	 * is case-insensitive even though the {@code uq_users_email} constraint is on
	 * the raw value.
	 */
	Optional<UserEntity> findByEmail(String email);

	/** Whether an account already uses this (already normalised) email — FR-USER-01. */
	boolean existsByEmail(String email);

	/** The admin user screen wants a stable order rather than an arbitrary one. */
	List<UserEntity> findAllByOrderByIdAsc();

	/** Counts the admins still able to administer the system (FR-USER-02 invariant). */
	long countByRoleAndActive(Role role, boolean active);

}
