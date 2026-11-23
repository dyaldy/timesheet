package com.example.timesheet.service;

import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.UserRepository;

/**
 * The single place the session principal is read.
 *
 * <p>Every service that needs to know who is calling asks this class, rather
 * than trusting a {@code user_id} in a request body (project rules). It is also
 * what makes FR-AUTH-02 work: {@code active} is re-read from the database on
 * every call, so a deactivated user loses access on their very next request even
 * though the session is still valid.
 */
@Service
public class CurrentUserProvider {

	private final UserRepository userRepository;

	public CurrentUserProvider(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	/** The logged-in identity, or empty when the request is not authenticated. */
	public Optional<AuthenticatedUser> current() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
			return Optional.empty();
		}
		return Optional.of(principal);
	}

	/**
	 * The logged-in identity, still active.
	 * @throws NotAuthenticatedException (401) when there is no session user, the
	 * account no longer exists, or it has been deactivated since login
	 */
	@Transactional(readOnly = true)
	public AuthenticatedUser requireCurrent() {
		AuthenticatedUser principal = current().orElseThrow(NotAuthenticatedException::new);
		UserEntity user = this.userRepository.findById(principal.id())
			.orElseThrow(NotAuthenticatedException::new);
		if (!user.isActive()) {
			throw new NotAuthenticatedException();
		}
		// A fresh copy, so a rename or a role change is reflected immediately
		// instead of being read from the stale session principal.
		return AuthenticatedUser.of(user);
	}

}
