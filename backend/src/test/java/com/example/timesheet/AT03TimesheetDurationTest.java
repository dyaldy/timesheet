package com.example.timesheet;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.example.timesheet.persistence.entity.ProjectEntity;
import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.TimesheetRepository;
import com.example.timesheet.persistence.repository.UserRepository;
import com.example.timesheet.service.TimesheetService;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * AT-03 (PRD section 6), the create and read half: {@code POST /api/timesheets}
 * and {@code GET /api/timesheets}. Covers FR-TIME-01 (record an activity, with
 * the owner taken from the session) and FR-TIME-02 (the list with pagination
 * plus period and project filters, scoped to the caller).
 *
 * <p>The update and delete half of AT-03 lands with P6 in this same class.
 *
 * <p>Requests go through the real filter chain over HTTP, session and CSRF
 * included, the way the SPA drives it — no test-only bypass. Each test signs in
 * for itself and works on its own {@code 2031-01-*} work date, so tests are
 * independent of each other and of the data other suites leave behind (the
 * container and its database are shared for the whole run).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AT03TimesheetDurationTest {

	private static final String ADMIN = "admin@example.com";

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private static final String APOLLO = "APOLLO";

	private static final String INTERNAL = "INTERNAL";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TimesheetRepository timesheetRepository;

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private UserRepository userRepository;

	@Test
	void AT03_accepts_90_minutes_and_returns_201_with_the_owner_from_the_session() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		String date = "2031-01-05";

		MvcResult created = this.mockMvc
			.perform(postJson("/api/timesheets",
					body(date, activeProjectId(APOLLO), "Design review", "90", "\"notes\""), csrf)
				.session(session))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.workDate").value(date))
			.andExpect(jsonPath("$.projectCode").value(APOLLO))
			.andExpect(jsonPath("$.activity").value("Design review"))
			.andExpect(jsonPath("$.durationMinutes").value(90))
			.andExpect(jsonPath("$.notes").value("notes"))
			.andReturn();

		// FR-TIME-01 / project rules: the owner is the session user.
		TimesheetEntity stored = this.timesheetRepository.findById(createdId(created)).orElseThrow();
		assertEquals(idOf(USER), stored.getUser().getId());
		assertEquals(90, stored.getDurationMinutes());
	}

	@Test
	void AT03_rejects_a_missing_duration_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		// `durationMinutes` is left out entirely (PRD section 4: integer positif).
		this.mockMvc
			.perform(postJson("/api/timesheets",
					body("2031-01-06", activeProjectId(APOLLO), "No duration", null, null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT03_rejects_zero_duration_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc
			.perform(postJson("/api/timesheets",
					body("2031-01-06", activeProjectId(APOLLO), "Zero", "0", null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT03_rejects_a_negative_duration_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc
			.perform(postJson("/api/timesheets",
					body("2031-01-06", activeProjectId(APOLLO), "Negative", "-5", null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT03_rejects_a_fractional_duration_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		// 90.5 minutes is not a whole number of minutes; it must not be rounded
		// to 90 and accepted.
		this.mockMvc
			.perform(postJson("/api/timesheets",
					body("2031-01-06", activeProjectId(APOLLO), "Fraction", "90.5", null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void AT03_rejects_an_inactive_project_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		// FR-TIME-01 / PRD section 4: a timesheet may reference an active project only.
		this.mockMvc
			.perform(postJson("/api/timesheets",
					body("2031-01-07", inactiveProjectId(), "On a retired project", "30", null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(TimesheetService.PROJECT_MESSAGE));
	}

	@Test
	void AT03_rejects_an_unknown_project_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc
			.perform(postJson("/api/timesheets", body("2031-01-07", 999999L, "Nowhere", "30", null), csrf)
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(TimesheetService.PROJECT_MESSAGE));
	}

	@Test
	void AT03_ignores_a_user_id_in_the_body_and_uses_the_session_owner() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		String date = "2031-01-08";

		// A `userId` naming the admin is deliberately included: it is not a field
		// of the request DTO, so it is ignored and the entry stays budi's
		// (project rules: never read user_id from the request body).
		String body = "{\"workDate\":\"%s\",\"projectId\":%d,\"activity\":\"Not the admin's\",\"durationMinutes\":45,\"userId\":%d}"
			.formatted(date, activeProjectId(APOLLO), idOf(ADMIN));

		MvcResult created = this.mockMvc.perform(postJson("/api/timesheets", body, csrf).session(session))
			.andExpect(status().isCreated())
			.andReturn();

		TimesheetEntity stored = this.timesheetRepository.findById(createdId(created)).orElseThrow();
		assertEquals(idOf(USER), stored.getUser().getId());
	}

	@Test
	void AT03_lists_only_the_callers_own_entries() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String date = "2031-01-09";
		create(userSession, csrf, date, activeProjectId(APOLLO), "Mine", "60");

		// The owner sees the entry...
		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", date).param("dateTo", date).session(userSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].activity").value("Mine"))
			.andExpect(jsonPath("$.totalElements").value(1));

		// ...and the admin, who is a different account, does not get it through
		// the list (PRD section 2: a User's data is never reached via the list).
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", date).param("dateTo", date).session(adminSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.totalElements").value(0))
			.andExpect(jsonPath("$.totalPages").value(0));
	}

	@Test
	void AT03_filters_the_list_by_period_and_project_newest_first() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		long apollo = activeProjectId(APOLLO);
		long internal = activeProjectId(INTERNAL);
		// The period is inclusive on both ends (PRD section 4), so an entry on
		// each boundary has to be inside the filtered range.
		create(session, csrf, "2031-01-10", apollo, "Apollo old", "30");
		create(session, csrf, "2031-01-11", internal, "Internal new", "45");

		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-01-10").param("dateTo", "2031-01-11")
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(2)))
			// Newest first: 2031-01-11 before 2031-01-10.
			.andExpect(jsonPath("$.items[0].workDate").value("2031-01-11"))
			.andExpect(jsonPath("$.items[1].workDate").value("2031-01-10"));

		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-01-10").param("dateTo", "2031-01-11")
				.param("projectId", String.valueOf(apollo))
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].projectCode").value(APOLLO))
			.andExpect(jsonPath("$.items[0].activity").value("Apollo old"));

		// A period that ends before the entries start is an empty page, not an error.
		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-01-01").param("dateTo", "2031-01-02")
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void AT03_paginates_the_list() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		long apollo = activeProjectId(APOLLO);
		create(session, csrf, "2031-01-12", apollo, "P1", "10");
		create(session, csrf, "2031-01-13", apollo, "P2", "20");
		create(session, csrf, "2031-01-14", apollo, "P3", "30");

		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-01-12").param("dateTo", "2031-01-14")
				.param("page", "0")
				.param("size", "2")
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.page").value(0))
			.andExpect(jsonPath("$.size").value(2))
			.andExpect(jsonPath("$.totalElements").value(3))
			.andExpect(jsonPath("$.totalPages").value(2));

		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-01-12").param("dateTo", "2031-01-14")
				.param("page", "1")
				.param("size", "2")
				.session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].activity").value("P1"));
	}

	@Test
	void AT03_rejects_a_reversed_date_range_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		// PRD section 4: reject when the start date is after the end date.
		this.mockMvc
			.perform(get("/api/timesheets").param("dateFrom", "2031-02-01").param("dateTo", "2031-01-01")
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(TimesheetService.DATE_RANGE_MESSAGE));
	}

	@Test
	void AT03_rejects_an_out_of_range_page_size_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc.perform(get("/api/timesheets").param("size", "0").session(session))
			.andExpect(status().isBadRequest());
		this.mockMvc
			.perform(get("/api/timesheets").param("size", String.valueOf(TimesheetService.MAX_PAGE_SIZE + 1))
				.session(session))
			.andExpect(status().isBadRequest());
	}

	@Test
	void AT03_requires_a_session_for_the_timesheet_api() throws Exception {
		this.mockMvc.perform(get("/api/timesheets")).andExpect(status().isUnauthorized());

		// The write carries a CSRF token, the way the SPA does, so the request
		// passes the CSRF filter and reaches the authentication check: 401, not
		// the 403 an unsafe request without a token would get.
		String csrf = csrfToken();
		this.mockMvc
			.perform(post("/api/timesheets").contentType(MediaType.APPLICATION_JSON)
				.content(body("2031-01-15", 1L, "Anonymous", "30", null))
				.cookie(new Cookie(CSRF_COOKIE, csrf))
				.header(CSRF_HEADER, csrf))
			.andExpect(status().isUnauthorized());
	}

	/** Records an entry through the API and asserts it was created. */
	private void create(MockHttpSession session, String csrf, String date, long projectId, String activity,
			String minutes) throws Exception {
		this.mockMvc
			.perform(postJson("/api/timesheets", body(date, projectId, activity, minutes, null), csrf)
				.session(session))
			.andExpect(status().isCreated());
	}

	/**
	 * A create body. {@code rawMinutes} and {@code rawNotes} are spliced in as
	 * raw JSON so a test can send a value the DTO would not map (a fraction) or
	 * omit the field entirely (both {@code null}).
	 */
	private static String body(String date, long projectId, String activity, String rawMinutes, String rawNotes) {
		return "{\"workDate\":\"%s\",\"projectId\":%d,\"activity\":\"%s\",\"durationMinutes\":%s,\"notes\":%s}"
			.formatted(date, projectId, activity, rawMinutes, rawNotes);
	}

	private long createdId(MvcResult result) throws Exception {
		Number id = JsonPath.parse(result.getResponse().getContentAsString(StandardCharsets.UTF_8)).read("$.id");
		return id.longValue();
	}

	private long activeProjectId(String code) {
		return this.projectRepository.findByActiveTrueOrderByCodeAsc()
			.stream()
			.filter((project) -> project.getCode().equals(code))
			.findFirst()
			.orElseThrow()
			.getId();
	}

	private long inactiveProjectId() {
		return this.projectRepository.findAll()
			.stream()
			.filter((project) -> !project.isActive())
			.map(ProjectEntity::getId)
			.findFirst()
			.orElseThrow();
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

}
