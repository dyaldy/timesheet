package com.example.timesheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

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

import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.TimesheetRepository;
import com.example.timesheet.persistence.repository.UserRepository;
import com.example.timesheet.service.TimesheetNotFoundException;
import com.example.timesheet.service.TimesheetService;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * AT-04 (PRD section 6) with FR-TIME-02/03/04 and FR-REPORT-02: who may reach
 * which timesheet through {@code GET}, {@code PUT} and {@code DELETE
 * /api/timesheets/{id}}.
 *
 * <p>Two seed accounts do the work — the Admin ({@code admin@example.com}) and
 * a User ({@code budi@example.com}) — so every case is one account reaching for
 * the other's row. The expectation at each step is the table decided in
 * {@code docs/decisions.md} (2026-11-24):
 *
 * <ul>
 * <li>a <b>User</b> never sees another user's entry — 404, indistinguishable
 * from an id that does not exist, so ids cannot be probed;
 * <li>an <b>Admin</b> may read any entry (200) but may not change or delete one
 * they do not own — 403, because the row is visible to them and only the
 * operation is refused.
 * </ul>
 *
 * <p>Requests go through the real filter chain over HTTP, session and CSRF
 * included, no test-only bypass. Each test uses its own {@code 2031-03-*}
 * work date, so it is independent of the other suites sharing the container.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AT04AuthorizationTest {

	private static final String ADMIN = "admin@example.com";

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private static final String APOLLO = "APOLLO";

	/** An id no entry will ever have, for the "does not exist" cases. */
	private static final long UNKNOWN_ID = 999_999L;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TimesheetRepository timesheetRepository;

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private UserRepository userRepository;

	@Test
	void AT04_a_user_reads_their_own_entry_and_may_edit_it() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		long id = create(session, csrf, "2031-03-01", "My own entry", "30");

		this.mockMvc.perform(get("/api/timesheets/" + id).session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.activity").value("My own entry"))
			.andExpect(jsonPath("$.editable").value(true));
	}

	@Test
	void AT04_a_user_is_refused_another_users_entry_as_if_it_did_not_exist() throws Exception {
		// An entry owned by the admin, reached for by the User.
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		long adminEntry = create(adminSession, adminCsrf, "2031-03-02", "The admin's entry", "45");

		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String path = "/api/timesheets/" + adminEntry;

		// FR-TIME-02: reading it is a 404, not a 403 — a 403 would confirm the row exists.
		this.mockMvc.perform(get(path).session(userSession))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(TimesheetNotFoundException.MESSAGE));

		// FR-TIME-03/04: so are the write and the delete.
		this.mockMvc
			.perform(putJson(path, body("2031-03-02", projectId(APOLLO), "Hijacked", "90", null), csrf)
				.session(userSession))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(TimesheetNotFoundException.MESSAGE));

		this.mockMvc.perform(deleteJson(path, csrf).session(userSession))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(TimesheetNotFoundException.MESSAGE));

		// Neither attempt changed anything: the row is still the admin's, still 45 minutes.
		TimesheetEntity stored = this.timesheetRepository.findById(adminEntry).orElseThrow();
		assertEquals(idOf(ADMIN), stored.getUser().getId());
		assertEquals(45, stored.getDurationMinutes());
		assertEquals("The admin's entry", stored.getActivity());
	}

	@Test
	void AT04_an_admin_reads_another_users_entry_but_may_not_change_or_delete_it() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		long userEntry = create(userSession, csrf, "2031-03-03", "The user's entry", "60");

		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String path = "/api/timesheets/" + userEntry;

		// PRD section 2: an admin may read another user's timesheet for review —
		// 200, but flagged as not editable so the UI does not offer the controls.
		this.mockMvc.perform(get(path).session(adminSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(userEntry))
			.andExpect(jsonPath("$.activity").value("The user's entry"))
			.andExpect(jsonPath("$.editable").value(false));

		// PRD section 2: "Ubah atau hapus timesheet milik user lain | Tidak" — for
		// an admin the row is visible, so the refusal is 403, not 404.
		this.mockMvc
			.perform(putJson(path, body("2031-03-03", projectId(APOLLO), "Admin edit", "90", null), adminCsrf)
				.session(adminSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(TimesheetService.MODIFY_MESSAGE));

		this.mockMvc.perform(deleteJson(path, adminCsrf).session(adminSession))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(TimesheetService.MODIFY_MESSAGE));

		// The entry is untouched and still the user's.
		TimesheetEntity stored = this.timesheetRepository.findById(userEntry).orElseThrow();
		assertEquals(idOf(USER), stored.getUser().getId());
		assertEquals(60, stored.getDurationMinutes());
		assertEquals("The user's entry", stored.getActivity());
	}

	@Test
	void AT04_an_unknown_entry_id_is_404_for_both_roles() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String userCsrf = csrf;
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String path = "/api/timesheets/" + UNKNOWN_ID;

		this.mockMvc.perform(get(path).session(userSession))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(TimesheetNotFoundException.MESSAGE));
		this.mockMvc.perform(get(path).session(adminSession))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value(TimesheetNotFoundException.MESSAGE));

		this.mockMvc
			.perform(putJson(path, body("2031-03-04", projectId(APOLLO), "Nowhere", "30", null), userCsrf)
				.session(userSession))
			.andExpect(status().isNotFound());
		this.mockMvc
			.perform(putJson(path, body("2031-03-04", projectId(APOLLO), "Nowhere", "30", null), adminCsrf)
				.session(adminSession))
			.andExpect(status().isNotFound());

		this.mockMvc.perform(deleteJson(path, userCsrf).session(userSession))
			.andExpect(status().isNotFound());
		this.mockMvc.perform(deleteJson(path, adminCsrf).session(adminSession))
			.andExpect(status().isNotFound());
	}

	@Test
	void AT04_requires_a_session_for_the_timesheet_detail_api() throws Exception {
		this.mockMvc.perform(get("/api/timesheets/1")).andExpect(status().isUnauthorized());

		// With a CSRF token, the way the SPA sends it, so the request gets past the
		// CSRF filter and is answered by the authentication check: 401, not 403.
		String csrf = csrfToken();
		this.mockMvc
			.perform(put("/api/timesheets/1").contentType(MediaType.APPLICATION_JSON)
				.content(body("2031-03-05", projectId(APOLLO), "Anonymous", "30", null))
				.cookie(new Cookie(CSRF_COOKIE, csrf))
				.header(CSRF_HEADER, csrf))
			.andExpect(status().isUnauthorized());

		this.mockMvc
			.perform(delete("/api/timesheets/1").cookie(new Cookie(CSRF_COOKIE, csrf)).header(CSRF_HEADER, csrf))
			.andExpect(status().isUnauthorized());
	}

	/** Records an entry for the signed-in account and returns its id. */
	private long create(MockHttpSession session, String csrf, String date, String activity, String minutes)
			throws Exception {
		MvcResult created = this.mockMvc
			.perform(postJson("/api/timesheets", body(date, projectId(APOLLO), activity, minutes, null), csrf)
				.session(session))
			.andExpect(status().isCreated())
			.andReturn();
		Number id = JsonPath.parse(created.getResponse().getContentAsString(StandardCharsets.UTF_8)).read("$.id");
		return id.longValue();
	}

	/**
	 * A create/update body. {@code rawMinutes} and {@code rawNotes} are spliced
	 * in as raw JSON, so a test can send a value the DTO would not map.
	 */
	private static String body(String date, long projectId, String activity, String rawMinutes, String rawNotes) {
		return "{\"workDate\":\"%s\",\"projectId\":%d,\"activity\":\"%s\",\"durationMinutes\":%s,\"notes\":%s}"
			.formatted(date, projectId, activity, rawMinutes, rawNotes);
	}

	private long projectId(String code) {
		return this.projectRepository.findByActiveTrueOrderByCodeAsc()
			.stream()
			.filter((project) -> project.getCode().equals(code))
			.findFirst()
			.orElseThrow()
			.getId();
	}

	private long idOf(String email) {
		return this.userRepository.findByEmail(email).orElseThrow().getId();
	}

	/** Signs in and returns the resulting server-side session. */
	private MockHttpSession loginSession(String email, String password, String csrfToken) throws Exception {
		MvcResult login = this.mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))
				.cookie(new Cookie(CSRF_COOKIE, csrfToken))
				.header(CSRF_HEADER, csrfToken))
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

	private MockHttpServletRequestBuilder postJson(String path, String json, String csrfToken) {
		return post(path).contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private MockHttpServletRequestBuilder putJson(String path, String json, String csrfToken) {
		return put(path).contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

	private MockHttpServletRequestBuilder deleteJson(String path, String csrfToken) {
		return delete(path).cookie(new Cookie(CSRF_COOKIE, csrfToken)).header(CSRF_HEADER, csrfToken);
	}

}
