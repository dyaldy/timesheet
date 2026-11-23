package com.example.timesheet;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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

import jakarta.servlet.http.Cookie;

/**
 * {@code GET /api/projects} (PRD section 4, endpoint table in section 5): the
 * active projects an authenticated account picks from when recording a
 * timesheet (FR-TIME-01). Covers the success path (active only) and the failure
 * path (no session → 401).
 *
 * <p>Requests go through the real filter chain, session and CSRF included, the
 * way the SPA drives it — no test-only bypass. The seed supplies two active
 * projects (APOLLO, INTERNAL) and one inactive (LEGACY); this test reads that
 * seed and does not modify it.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ProjectApiTest {

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void FRTIME01_lists_only_active_projects_to_an_authenticated_account() throws Exception {
		MockHttpSession session = loginSession();

		this.mockMvc.perform(get("/api/projects").session(session))
			.andExpect(status().isOk())
			// The two active seed projects are listed...
			.andExpect(jsonPath("$[*].code", hasItem("APOLLO")))
			.andExpect(jsonPath("$[*].code", hasItem("INTERNAL")))
			// ...and the inactive one is not (PRD section 4: active projects only).
			.andExpect(jsonPath("$[*].code", not(hasItem("LEGACY"))))
			// Only id, code and name are exposed.
			.andExpect(jsonPath("$[0].active").doesNotExist());
	}

	@Test
	void FRTIME01_requires_a_session_for_the_project_list() throws Exception {
		this.mockMvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
	}

	/** Signs in as the seeded User and returns the resulting server-side session. */
	private MockHttpSession loginSession() throws Exception {
		String csrf = csrfToken();
		MvcResult login = this.mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(USER, PASSWORD))
				.cookie(new Cookie(CSRF_COOKIE, csrf))
				.header(CSRF_HEADER, csrf))
			.andExpect(status().isOk())
			.andReturn();
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
		assertNotNull(session, "a successful login must start a session");
		return session;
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

}
