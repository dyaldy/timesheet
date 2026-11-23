package com.example.timesheet.api.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.request.LoginRequest;
import com.example.timesheet.api.dto.response.MeResponse;
import com.example.timesheet.service.AuthService;
import com.example.timesheet.service.AuthenticatedUser;
import com.example.timesheet.service.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

/**
 * Login, logout and "who am I" (FR-AUTH-01/02).
 *
 * <p>Nothing here decides whether a login is allowed — that is
 * {@link AuthService}'s job. This class only translates the outcome into an HTTP
 * status, a body, and a server-side session.
 */
@RestController
@RequestMapping("/api")
public class AuthController {

	private final AuthService authService;

	private final CurrentUserProvider currentUserProvider;

	private final SecurityContextRepository securityContextRepository;

	private final SessionAuthenticationStrategy sessionAuthenticationStrategy;

	public AuthController(AuthService authService, CurrentUserProvider currentUserProvider,
			SecurityContextRepository securityContextRepository,
			SessionAuthenticationStrategy sessionAuthenticationStrategy) {
		this.authService = authService;
		this.currentUserProvider = currentUserProvider;
		this.securityContextRepository = securityContextRepository;
		this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
	}

	/**
	 * Verifies the credentials and starts a session. 200 with the caller's own
	 * profile; 401 with the single failure message for an unknown email, a wrong
	 * password, or an inactive account (FR-AUTH-01).
	 */
	@PostMapping("/auth/login")
	MeResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {
		AuthenticatedUser user = this.authService.authenticate(request.email(), request.password());

		// The role travels as an authority so the filter chain can restrict
		// endpoints by role later; the business rules themselves are still
		// re-checked in the service layer on every call.
		List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()));
		Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, authorities);

		// Give the caller a new session id before storing the identity, so a
		// session id held before logging in cannot be reused as an authenticated
		// one (session-fixation protection). This is the same strategy Spring
		// Security's form-login filter would run.
		this.sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);

		// Spring Security 6+ no longer persists the context by itself, so it has
		// to be saved explicitly. This is the step that puts the principal in the
		// server-side session.
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		this.securityContextRepository.saveContext(context, httpRequest, httpResponse);

		return MeResponse.of(user);
	}

	/**
	 * Ends the session. 204, with no body.
	 *
	 * <p>The session is destroyed server-side, so the very next request is
	 * unauthenticated even if the browser keeps the old cookie (FR-AUTH-02).
	 */
	@PostMapping("/auth/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(HttpServletRequest httpRequest) {
		HttpSession session = httpRequest.getSession(false);
		if (session != null) {
			session.invalidate();
		}
		SecurityContextHolder.clearContext();
	}

	/**
	 * The caller's own profile. 200 while the session is valid and the account
	 * is still active; 401 otherwise.
	 */
	@GetMapping("/me")
	MeResponse me() {
		return MeResponse.of(this.currentUserProvider.requireCurrent());
	}

}
