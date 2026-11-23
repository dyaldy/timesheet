package com.example.timesheet.persistence.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.timesheet.persistence.entity.UserEntity;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

	/**
	 * Looks up an account by its login email. The comparison is exact, matching
	 * the {@code uq_users_email} unique constraint: email normalisation (trim /
	 * lower-case) is not part of the PRD and is deferred to the phase that creates
	 * users (P3).
	 */
	Optional<UserEntity> findByEmail(String email);

}
