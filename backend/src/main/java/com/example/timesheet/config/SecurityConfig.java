package com.example.timesheet.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.example.timesheet.service.NotAuthenticatedException;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The session-based security rules for the whole API.
 *
 * <p>Three things are decided here and nowhere else:
 *
 * <ul>
 * <li><b>Session, not token.</b> The identity lives in the server-side
 * {@link jakarta.servlet.http.HttpSession} through a
 * {@link HttpSessionSecurityContextRepository}, which is what makes logging out
 * or deactivating an account take effect on that account's next request
 * (FR-AUTH-02). A client-side token could not be revoked.
 * <li><b>401 vs 403.</b> No session at all → 401; a session whose account may
 * not do this → 403. Both are answered as the same {@code {"message": …}} shape
 * the controllers use, so the frontend never has to parse two error formats.
 * <li><b>CSRF.</b> The browser sends the session cookie with
 * {@code credentials: 'include'}, so an unsafe request must also carry the CSRF
 * token — otherwise another site could drive the API with the user's cookie.
 * </ul>
 */
@Configuration
public class SecurityConfig {

	private static final String ERROR_BODY_TEMPLATE = "{\"message\":\"%s\"}";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository securityContextRepository)
			throws Exception {
		http.cors(Customizer.withDefaults())
			// The SPA is cross-origin, so it cannot read an HTTP-only cookie: the
			// token is issued in the readable `XSRF-TOKEN` cookie and echoed back
			// in the `X-XSRF-TOKEN` header. `spa()` is Spring Security's own
			// configuration for that pairing — the cookie repository plus the
			// request handler that compares a token from the header as sent (and
			// still masks one that arrives in a form field, against BREACH).
			.csrf(csrf -> csrf.spa())
			.securityContext(context -> context.securityContextRepository(securityContextRepository))
			.authorizeHttpRequests(auth -> auth
				// Login is how you get a session, and logout must stay usable even
				// when the session has already expired, so both are open. Neither
				// reads or reveals another user's data.
				.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/logout").permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
				// User management is admin-only at the route level too (FR-USER-01/02);
				// UserService re-checks the role on every operation as well.
				.requestMatchers("/api/users", "/api/users/**").hasRole("ADMIN")
				.anyRequest().authenticated())
			.exceptionHandling(handling -> handling
				// Default for a session app is a redirect to a login page; an API
				// must answer 401 instead.
				.authenticationEntryPoint((request, response, authException) -> writeError(response,
						HttpStatus.UNAUTHORIZED, NotAuthenticatedException.MESSAGE))
				.accessDeniedHandler((request, response, accessDeniedException) -> writeError(response,
						HttpStatus.FORBIDDEN, "Access denied")));
		return http.build();
	}

	/**
	 * Where the authenticated identity is kept for the length of a request and
	 * between requests: in the HTTP session. A single bean, so the filter chain
	 * and {@code AuthController} read and write the same store.
	 */
	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	/**
	 * Rotates the session id when someone logs in, so a session id captured
	 * before login cannot be replayed as an authenticated one.
	 */
	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy() {
		return new ChangeSessionIdAuthenticationStrategy();
	}

	/**
	 * The SPA is served from a different origin, and it sends the session cookie
	 * with {@code credentials: 'include'}, so the allowed origins are listed
	 * explicitly (a wildcard is not permitted together with credentials).
	 */
	@Bean
	CorsConfigurationSource corsConfigurationSource(
			@Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(allowedOrigins);
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("*"));
		configuration.setAllowCredentials(true);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", configuration);
		return source;
	}

	/**
	 * Writes the same body shape as {@code ApiErrorResponse} for the two errors
	 * answered before a controller is reached. Hand-built rather than serialised
	 * with Jackson so the security layer does not depend on a configured mapper;
	 * both messages are constants that contain no JSON metacharacters.
	 */
	private static void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write(ERROR_BODY_TEMPLATE.formatted(message));
	}

}
