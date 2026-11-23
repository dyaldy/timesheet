package com.example.timesheet.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.UserRepository;

/**
 * Login business rules (FR-AUTH-01).
 *
 * <p>All three failure cases — unknown email, wrong password, inactive account —
 * raise the same {@link InvalidCredentialsException} carrying the same message,
 * so the response cannot be used to work out which one happened. That covers
 * both the PRD requirement ("gunakan pesan gagal yang sama untuk email yang
 * belum terdaftar dan password yang salah") and the decision recorded in
 * {@code docs/decisions.md} (2026-11-23) for a deactivated account.
 *
 * <p>Note what this class does <em>not</em> do: it never touches the HTTP
 * session. Creating and destroying the session is the presentation layer's job,
 * which keeps the credential rules testable on their own.
 */
@Service
public class AuthService {

	private final UserRepository userRepository;

	private final PasswordEncoder passwordEncoder;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Checks an email/password pair and returns the identity to store in the
	 * session.
	 * @return the authenticated identity, which carries no password hash
	 * @throws InvalidCredentialsException when the email is unknown, the password
	 * is wrong, or the account is inactive
	 */
	@Transactional(readOnly = true)
	public AuthenticatedUser authenticate(String email, String rawPassword) {
		UserEntity user = this.userRepository.findByEmail(email).orElseThrow(InvalidCredentialsException::new);
		if (!this.passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
			throw new InvalidCredentialsException();
		}
		// A deactivated account cannot log in (FR-AUTH-01) and must look exactly
		// like a wrong password to the caller.
		if (!user.isActive()) {
			throw new InvalidCredentialsException();
		}
		return AuthenticatedUser.of(user);
	}

}
