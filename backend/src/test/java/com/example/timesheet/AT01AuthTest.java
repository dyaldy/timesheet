package com.example.timesheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.UserRepository;
import com.example.timesheet.service.InvalidCredentialsException;
import com.example.timesheet.service.NotAuthenticatedException;

import jakarta.servlet.http.Cookie;

/**
 * AT-01 (PRD section 6): log in with an active account, then try a wrong
 * password and an inactive account, and check access after logging out and after
 * the account is deactivated. Covers FR-AUTH-01 (login and its rejection) and
 * FR-AUTH-02 (logout / deactivation take effect immediately).
 *
 * <p>Requests are made the way the browser makes them: the CSRF token is read
 * from the {@code XSRF-TOKEN} cookie of a first request and echoed back in the
 * {@code X-XSRF-TOKEN} header, and the session is carried forward by hand. So
 * these tests exercise the same CSRF and session wiring the SPA depends on,
 * rather than a test-only bypass.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AT01AuthTest {

	private static final String PASSWORD = "Password123!";

	private static final String ACTIVE_USER = "budi@example.com";

	private static final String INACTIVE_USER = "siti@example.com";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private static final String LOGIN_BODY = "{\"email\":\"%s\",\"password\":\"%s\"}";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Test
	void AT01_logs_in_an_active_account_and_returns_only_its_own_profile() throws Exception {
		String csrf = csrfToken();

		MvcResult login = this.mockMvc.perform(login(ACTIVE_USER, PASSWORD, csrf))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(ACTIVE_USER))
			.andExpect(jsonPath("$.role").value("USER"))
			// The hash must never leave the service layer (project rules).
			.andExpect(jsonPath("$.passwordHash").doesNotExist())
			.andReturn();

		MockHttpSession session = session(login);
		this.mockMvc.perform(get("/api/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(ACTIVE_USER));
	}

	@Test
	void AT01_requires_a_session_for_me() throws Exception {
		this.mockMvc.perform(get("/api/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.message").value(NotAuthenticatedException.MESSAGE));
	}

	@Test
	void AT01_rejects_a_wrong_password_with_the_generic_message() throws Exception {
		this.mockMvc.perform(login(ACTIVE_USER, "not-the-password", csrfToken()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.message").value(InvalidCredentialsException.MESSAGE));
	}

	@Test
	void AT01_rejects_an_unknown_email_with_the_same_message_as_a_wrong_password() throws Exception {
		String csrf = csrfToken();

		String wrongPassword = body(login(ACTIVE_USER, "not-the-password", csrf), 401);
		String unknownEmail = body(login("nobody@example.com", PASSWORD, csrf), 401);

		// FR-AUTH-01: the two failures must be indistinguishable.
		assertEquals(wrongPassword, unknownEmail);
	}

	@Test
	void AT01_rejects_an_inactive_account_with_the_same_message_as_a_wrong_password() throws Exception {
		String csrf = csrfToken();

		String wrongPassword = body(login(ACTIVE_USER, "not-the-password", csrf), 401);
		String inactiveAccount = body(login(INACTIVE_USER, PASSWORD, csrf), 401);

		// docs/decisions.md 2026-11-23: an inactive account is answered exactly
		// like a bad password, so the response cannot be used to discover that
		// the account exists.
		assertEquals(wrongPassword, inactiveAccount);
		assertTrue(inactiveAccount.contains(InvalidCredentialsException.MESSAGE));
	}

	@Test
	void AT01_rejects_a_login_without_a_csrf_token() throws Exception {
		this.mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(LOGIN_BODY.formatted(ACTIVE_USER, PASSWORD)))
			.andExpect(status().isForbidden());
	}

	@Test
	void AT01_rejects_a_structurally_invalid_login_body() throws Exception {
		String csrf = csrfToken();

		this.mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"password\":\"%s\"}".formatted(PASSWORD))
				.cookie(new Cookie(CSRF_COOKIE, csrf))
				.header(CSRF_HEADER, csrf))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT01_logout_invalidates_the_session_server_side() throws Exception {
		String csrf = csrfToken();
		MvcResult login = this.mockMvc.perform(login(ACTIVE_USER, PASSWORD, csrf))
			.andExpect(status().isOk())
			.andReturn();
		MockHttpSession session = session(login);

		this.mockMvc.perform(post("/api/auth/logout").session(session).cookie(new Cookie(CSRF_COOKIE, csrf))
			.header(CSRF_HEADER, csrf)).andExpect(status().isNoContent());

		// FR-AUTH-02: the session is gone on the server, not just on the client.
		assertTrue(session.isInvalid(), "logout must destroy the server-side session");
		this.mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
	}

	@Test
	void AT01_deactivated_account_loses_access_on_its_next_request() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = session(this.mockMvc.perform(login(ACTIVE_USER, PASSWORD, csrf))
			.andExpect(status().isOk())
			.andReturn());

		setActive(ACTIVE_USER, false);
		try {
			// The session itself is still valid — the account is what changed, and
			// the check happens per request (FR-AUTH-02).
			this.mockMvc.perform(get("/api/me").session(session))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value(NotAuthenticatedException.MESSAGE));
		}
		finally {
			// The seeded database is shared by the test suite; leave it as found.
			setActive(ACTIVE_USER, true);
		}
	}

	/**
	 * The CSRF token the way the SPA obtains it: it is issued as a readable
	 * cookie on any request, so a first request is enough.
	 */
	private String csrfToken() throws Exception {
		MvcResult result = this.mockMvc.perform(get("/api/me")).andReturn();
		Cookie cookie = result.getResponse().getCookie(CSRF_COOKIE);
		assertNotNull(cookie, "the " + CSRF_COOKIE + " cookie must be issued on the first response");
		return cookie.getValue();
	}

	private MockHttpServletRequestBuilder login(String email, String password, String csrfToken) {
		return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content(LOGIN_BODY.formatted(email, password))
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private String body(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
		MvcResult result = this.mockMvc.perform(request).andReturn();
		assertEquals(expectedStatus, result.getResponse().getStatus());
		return result.getResponse().getContentAsString();
	}

	private MockHttpSession session(MvcResult loginResult) {
		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertNotNull(session, "a successful login must start a session");
		return session;
	}

	private void setActive(String email, boolean active) {
		UserEntity user = this.userRepository.findByEmail(email).orElseThrow();
		user.setActive(active);
		this.userRepository.saveAndFlush(user);
	}

}
