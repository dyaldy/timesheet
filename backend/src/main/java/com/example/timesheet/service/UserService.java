package com.example.timesheet.service;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.api.dto.UserStatus;
import com.example.timesheet.persistence.entity.Role;
import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.UserRepository;

/**
 * User management business rules (FR-USER-01/02). Admin only.
 *
 * <p>Each method re-checks the caller's role here, on top of the filter chain's
 * route restriction, as the project rules require ("authorization is checked in
 * the Service layer on every operation"). The only source of the caller's
 * identity is {@link CurrentUserProvider}, never a value from the request body.
 *
 * <p>Emails are normalised (trimmed, lower-cased) before they are stored or
 * compared, so uniqueness is case-insensitive (see {@code docs/decisions.md},
 * 2026-11-23).
 *
 * <p>Two invariants protect the admin role itself: an admin cannot deactivate
 * their own account, and no change may leave the system without at least one
 * active admin (see {@code docs/decisions.md}, 2026-11-23). Both answer 403.
 */
@Service
public class UserService {

	public static final String SELF_DEACTIVATION_MESSAGE = "You cannot deactivate your own account";

	public static final String LAST_ADMIN_MESSAGE = "The system must keep at least one active admin";

	private final UserRepository userRepository;

	private final PasswordEncoder passwordEncoder;

	private final CurrentUserProvider currentUserProvider;

	public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
			CurrentUserProvider currentUserProvider) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.currentUserProvider = currentUserProvider;
	}

	/** Every account, active and inactive, so an admin can also reactivate one. */
	@Transactional(readOnly = true)
	public List<UserEntity> list() {
		requireAdmin();
		return this.userRepository.findAllByOrderByIdAsc();
	}

	/**
	 * Creates an account with a BCrypt-hashed initial password. The account starts
	 * active.
	 * @throws DuplicateEmailException (409) when the email is already in use
	 */
	@Transactional
	public UserEntity create(String name, String email, String rawPassword, Role role) {
		requireAdmin();
		String normalizedEmail = normalizeEmail(email);
		if (this.userRepository.existsByEmail(normalizedEmail)) {
			throw new DuplicateEmailException();
		}
		UserEntity user = new UserEntity(name.trim(), normalizedEmail, this.passwordEncoder.encode(rawPassword), role);
		try {
			return this.userRepository.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException exception) {
			// Two admins creating the same address at the same moment: the unique
			// constraint is the final authority (FR-USER-01).
			throw new DuplicateEmailException();
		}
	}

	/**
	 * Changes name, role and/or status only. A {@code null} field is left as it
	 * was.
	 * @throws UserNotFoundException (404) when the id does not exist
	 * @throws ForbiddenException (403) when the change would deactivate the
	 * caller's own account or leave no active admin
	 */
	@Transactional
	public UserEntity patch(Long id, String name, Role role, UserStatus status) {
		AuthenticatedUser caller = requireAdmin();
		UserEntity user = this.userRepository.findById(id).orElseThrow(UserNotFoundException::new);

		// Remember the state before the change so the admin invariants can be
		// evaluated on the transition, not just the end state.
		Role previousRole = user.getRole();
		boolean previouslyActive = user.isActive();

		if (name != null) {
			user.setName(name.trim());
		}
		if (role != null) {
			user.setRole(role);
		}
		if (status != null) {
			user.setActive(status.isActive());
		}

		if (previouslyActive && !user.isActive() && user.getId().equals(caller.id())) {
			throw new ForbiddenException(SELF_DEACTIVATION_MESSAGE);
		}

		boolean wasActiveAdmin = previousRole == Role.ADMIN && previouslyActive;
		boolean isActiveAdmin = user.getRole() == Role.ADMIN && user.isActive();
		if (wasActiveAdmin && !isActiveAdmin && this.userRepository.countByRoleAndActive(Role.ADMIN, true) <= 1) {
			// The target was the last active admin: deactivating or demoting it
			// would leave nobody able to administer the system.
			throw new ForbiddenException(LAST_ADMIN_MESSAGE);
		}

		return this.userRepository.saveAndFlush(user);
	}

	/**
	 * The caller, or a 403 when they are not an admin. {@link
	 * CurrentUserProvider#requireCurrent()} already answers 401 when the session
	 * is gone or the account was deactivated mid-session.
	 */
	private AuthenticatedUser requireAdmin() {
		AuthenticatedUser caller = this.currentUserProvider.requireCurrent();
		if (caller.role() != Role.ADMIN) {
			throw new ForbiddenException();
		}
		return caller;
	}

	private static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

}
