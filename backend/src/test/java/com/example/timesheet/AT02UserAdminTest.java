package com.example.timesheet;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.example.timesheet.service.DuplicateEmailException;
import com.example.timesheet.service.UserNotFoundException;
import com.example.timesheet.service.UserService;

import jakarta.servlet.http.Cookie;

/**
 * AT-02 (PRD section 6): an admin creates, updates and deactivates accounts; a
 * duplicate email is rejected; and the admin API refuses a User. Covers
 * FR-USER-01 (create, duplicate-email rejection) and FR-USER-02 (change name /
 * role / status; a deactivated account is kept, not deleted).
 *
 * <p>Requests go through the real filter chain over HTTP, session and CSRF
 * included, the way the SPA drives it — no test-only bypass. Each test signs in
 * for itself, so it does not depend on another test's session.
 *
 * <p>Accounts created here use the {@code at02.*} prefix and are never deleted
 * (deactivation is the designed end state), which is also what FR-USER-02
 * asserts.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AT02UserAdminTest {

	private static final String ADMIN = "admin@example.com";

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Test
	void AT02_admin_lists_all_accounts_without_a_password_hash() throws Exception {
		MockHttpSession session = adminSession();

		this.mockMvc.perform(get("/api/users").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].email", hasItem(ADMIN)))
			.andExpect(jsonPath("$[*].email", hasItem(USER)))
			// No account's hash may be serialised (project rules).
			.andExpect(jsonPath("$[0].passwordHash").doesNotExist());
	}

	@Test
	void AT02_admin_creates_an_account_with_201_and_a_normalised_email() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);

		this.mockMvc
			.perform(postJson("/api/users", createBody("New Person", "New.User@Example.com", PASSWORD, "USER"), csrf)
				.session(session))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			// Stored trimmed and lower-cased (docs/decisions.md, 2026-11-23).
			.andExpect(jsonPath("$.email").value("new.user@example.com"))
			.andExpect(jsonPath("$.role").value("USER"))
			.andExpect(jsonPath("$.status").value("ACTIVE"))
			.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void AT02_rejects_a_duplicate_email_with_409_case_insensitively() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);

		// The seeded budi@example.com is taken; a different case must still collide.
		this.mockMvc
			.perform(postJson("/api/users", createBody("Budi Clone", "BUDI@example.com", PASSWORD, "USER"), csrf)
				.session(session))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value(DuplicateEmailException.MESSAGE));
	}

	@Test
	void AT02_patch_changes_name_role_and_status_but_never_the_email() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);
		long id = createUser(session, csrf, "Patch Target", "at02.patch@example.com", "USER");

		// `email` is deliberately included: it is not a patchable field, so it must
		// be ignored (project rules: PATCH changes only name, role and status).
		this.mockMvc
			.perform(patchJson("/api/users/" + id,
				"{\"name\":\"Renamed Person\",\"role\":\"ADMIN\",\"status\":\"INACTIVE\",\"email\":\"hacked@example.com\"}",
				csrf)
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Renamed Person"))
			.andExpect(jsonPath("$.role").value("ADMIN"))
			.andExpect(jsonPath("$.status").value("INACTIVE"))
			.andExpect(jsonPath("$.email").value("at02.patch@example.com"));
	}

	@Test
	void AT02_patch_of_an_unknown_account_is_404() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);

		this.mockMvc
			.perform(patchJson("/api/users/999999", "{\"name\":\"Ghost\"}", csrf).session(session))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(UserNotFoundException.MESSAGE));
	}

	@Test
	void AT02_deactivation_keeps_the_account_row() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);
		long id = createUser(session, csrf, "Deactivate Me", "at02.deactivate@example.com", "USER");

		this.mockMvc.perform(patchJson("/api/users/" + id, "{\"status\":\"INACTIVE\"}", csrf).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("INACTIVE"));

		// FR-USER-02: the account is deactivated, never deleted, so it still exists
		// and its timesheets would stay linked.
		UserEntity stored = this.userRepository.findById(id).orElseThrow();
		assertFalse(stored.isActive());
		this.mockMvc.perform(get("/api/users").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].email", hasItem("at02.deactivate@example.com")));
	}

	@Test
	void AT02_blocks_a_user_role_from_the_admin_api_with_403() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc.perform(get("/api/users").session(session)).andExpect(status().isForbidden());

		this.mockMvc
			.perform(postJson("/api/users", createBody("Nope", "at02.forbidden@example.com", PASSWORD, "USER"), csrf)
				.session(session))
			.andExpect(status().isForbidden());
	}

	@Test
	void AT02_requires_a_session_for_the_admin_api() throws Exception {
		this.mockMvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
	}

	@Test
	void AT02_rejects_an_invalid_create_body_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);

		this.mockMvc.perform(postJson("/api/users", "{\"role\":\"USER\"}", csrf).session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT02_rejects_an_unknown_role_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);

		this.mockMvc
			.perform(postJson("/api/users", createBody("Odd", "at02.badrole@example.com", PASSWORD, "SUPER"), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("Malformed or invalid request body"));
	}

	@Test
	void AT02_blocks_deactivating_your_own_account_with_403() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);
		long adminId = idOf(ADMIN);

		this.mockMvc
			.perform(patchJson("/api/users/" + adminId, "{\"status\":\"INACTIVE\"}", csrf).session(session))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(UserService.SELF_DEACTIVATION_MESSAGE));

		// The account is untouched, so the admin still has a working session.
		this.mockMvc.perform(get("/api/me").session(session)).andExpect(status().isOk());
	}

	@Test
	void AT02_blocks_demoting_the_last_active_admin_with_403() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(ADMIN, PASSWORD, csrf);
		long adminId = idOf(ADMIN);

		// admin@example.com is the only active admin in the seed, so demoting it
		// would leave nobody able to administer the system (docs/decisions.md).
		this.mockMvc
			.perform(patchJson("/api/users/" + adminId, "{\"role\":\"USER\"}", csrf).session(session))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(UserService.LAST_ADMIN_MESSAGE));
	}

	private MockHttpSession adminSession() throws Exception {
		String csrf = csrfToken();
		return loginSession(ADMIN, PASSWORD, csrf);
	}

	/** Signs in and returns the resulting server-side session. */
	private MockHttpSession loginSession(String email, String password, String csrfToken) throws Exception {
		return session(this.mockMvc.perform(login(email, password, csrfToken)).andExpect(status().isOk()).andReturn());
	}

	/** Creates an account through the API and returns the new id. */
	private long createUser(MockHttpSession session, String csrf, String name, String email, String role)
			throws Exception {
		this.mockMvc
			.perform(postJson("/api/users", createBody(name, email, PASSWORD, role), csrf).session(session))
			.andExpect(status().isCreated());
		return idOf(email);
	}

	private long idOf(String email) {
		return this.userRepository.findByEmail(email).orElseThrow().getId();
	}

	private static String createBody(String name, String email, String password, String role) {
		return "{\"name\":\"%s\",\"email\":\"%s\",\"password\":\"%s\",\"role\":\"%s\"}".formatted(name, email, password,
				role);
	}

	/**
	 * The CSRF token the way the SPA obtains it: the backend issues it as a
	 * readable cookie on any request, so a first request is enough.
	 */
	private String csrfToken() throws Exception {
		MvcResult result = this.mockMvc.perform(get("/api/me")).andReturn();
		Cookie cookie = result.getResponse().getCookie(CSRF_COOKIE);
		assertNotNull(cookie, "the " + CSRF_COOKIE + " cookie must be issued on the first response");
		return cookie.getValue();
	}

	private MockHttpServletRequestBuilder login(String email, String password, String csrfToken) {
		return post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private MockHttpServletRequestBuilder postJson(String path, String json, String csrfToken) {
		return post(path).contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private MockHttpServletRequestBuilder patchJson(String path, String json, String csrfToken) {
		return patch(path).contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private MockHttpSession session(MvcResult loginResult) {
		MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertNotNull(session, "a successful login must start a session");
		return session;
	}

}
