package com.example.timesheet;

import static org.hamcrest.Matchers.hasSize;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.UserRepository;
import com.example.timesheet.service.ReportService;
import com.example.timesheet.service.TimesheetService;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * AT-05 (PRD section 6) with FR-REPORT-01 and FR-REPORT-02: the timesheet report
 * at {@code GET /api/reports/timesheets}.
 *
 * <p>The PRD's own walkthrough is the first test — add 90 and 30 minutes, change
 * the first to 60, delete the second, and read the running total 120 → 90 → 60 —
 * so the endpoint is exercised exactly the way section 6.1 describes. The rest
 * cover the rules around it: the inclusive date bounds, a reversed range (400),
 * an empty result (totals 0 and an empty list, not an error), and who may filter
 * by whom (FR-REPORT-02: a User sees only their own totals and may not filter by
 * another user; an Admin may).
 *
 * <p>Requests go through the real filter chain over HTTP, session and CSRF
 * included, no test-only bypass. Every test works on its own {@code 2032-*} work
 * dates (or {@code 2033-*} for the empty case), so it is independent of the other
 * suites sharing the container — they all use {@code 2031-*}, and the seed ships
 * no timesheets at all.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AT05ReportTest {

	private static final String ADMIN = "admin@example.com";

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private static final String APOLLO = "APOLLO";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private UserRepository userRepository;

	/**
	 * The PRD's report walkthrough (section 6.1): with one user, one project and
	 * one date, two entries of 90 and 30 minutes total 120; changing the first to
	 * 60 makes it 90; deleting the second leaves 60.
	 */
	@Test
	void AT05_totals_follow_the_prd_walkthrough_120_90_60() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		String date = "2032-01-05";
		long apollo = activeProjectId(APOLLO);

		long first = create(session, csrf, date, apollo, "First", "90");
		long second = create(session, csrf, date, apollo, "Second", "30");

		// 90 + 30 = 120 minutes → 2:00.
		getReport(session, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(2))
			.andExpect(jsonPath("$.totalMinutes").value(120))
			.andExpect(jsonPath("$.totalHoursMinutes").value("2:00"))
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].entryCount").value(2))
			.andExpect(jsonPath("$.items[0].totalMinutes").value(120))
			.andExpect(jsonPath("$.items[0].totalHoursMinutes").value("2:00"))
			.andExpect(jsonPath("$.items[0].projectCode").value(APOLLO))
			.andExpect(jsonPath("$.items[0].userName").value("Budi Santoso"));

		// FR-TIME-03 / FR-REPORT-01: the report reflects the new duration at once.
		this.mockMvc
			.perform(putJson("/api/timesheets/" + first, body(date, apollo, "First", "60", null), csrf)
				.session(session))
			.andExpect(status().isOk());
		getReport(session, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(2))
			.andExpect(jsonPath("$.totalMinutes").value(90))
			.andExpect(jsonPath("$.totalHoursMinutes").value("1:30"));

		// FR-TIME-04 / FR-REPORT-01: a delete drops the minutes immediately.
		this.mockMvc.perform(deleteJson("/api/timesheets/" + second, csrf).session(session))
			.andExpect(status().isNoContent());
		getReport(session, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(1))
			.andExpect(jsonPath("$.totalMinutes").value(60))
			.andExpect(jsonPath("$.totalHoursMinutes").value("1:00"));
	}

	/** Both date bounds are inclusive (PRD section 4): an entry on each edge is counted. */
	@Test
	void AT05_date_bounds_are_inclusive() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);
		long apollo = activeProjectId(APOLLO);
		create(session, csrf, "2032-02-10", apollo, "On the lower bound", "15");
		create(session, csrf, "2032-02-12", apollo, "On the upper bound", "45");

		getReport(session, "2032-02-10", "2032-02-12", apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(2))
			.andExpect(jsonPath("$.totalMinutes").value(60))
			.andExpect(jsonPath("$.totalHoursMinutes").value("1:00"));

		// A range that stops before the first entry counts nothing.
		getReport(session, "2032-02-01", "2032-02-09", apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(0));
	}

	/** PRD section 4: a range whose start is after its end is rejected with 400. */
	@Test
	void AT05_rejects_a_reversed_date_range_with_400() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		getReport(session, "2032-03-31", "2032-03-01", null).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(TimesheetService.DATE_RANGE_MESSAGE));
	}

	/**
	 * FR-REPORT-01: nothing matched is a normal 200 — totals of 0 and an empty
	 * list — not a 404 and not an error.
	 */
	@Test
	void AT05_empty_result_is_zero_totals_and_an_empty_list() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		// 2033 is used by no other test, so this range is genuinely empty.
		getReport(session, "2033-01-01", "2033-01-31", null).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(0))
			.andExpect(jsonPath("$.totalMinutes").value(0))
			.andExpect(jsonPath("$.totalHoursMinutes").value("0:00"))
			.andExpect(jsonPath("$.items", hasSize(0)));
	}

	/**
	 * FR-REPORT-02 / PRD section 2: a User's report covers their own entries
	 * only, even when another user logged time on the same day and project.
	 */
	@Test
	void AT05_a_user_sees_only_their_own_entries() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String date = "2032-04-05";
		long apollo = activeProjectId(APOLLO);

		create(userSession, csrf, date, apollo, "User work", "30");
		create(adminSession, adminCsrf, date, apollo, "Admin work", "60");

		// Only Budi's 30 minutes, not the admin's 60 on the same date and project.
		getReport(userSession, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(1))
			.andExpect(jsonPath("$.totalMinutes").value(30))
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].userId").value(idOf(USER)))
			.andExpect(jsonPath("$.items[0].userName").value("Budi Santoso"));
	}

	/**
	 * FR-REPORT-02: the user filter is an Admin capability. A User naming someone
	 * else is refused with 403, not silently scoped back to themselves.
	 */
	@Test
	void AT05_a_user_cannot_filter_the_report_by_another_user() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc
			.perform(get("/api/reports/timesheets").param("userId", String.valueOf(idOf(ADMIN))).session(session))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(ReportService.USER_FILTER_MESSAGE));
	}

	/** PRD section 2: an Admin may filter the report down to a single user. */
	@Test
	void AT05_an_admin_may_filter_the_report_by_user() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String date = "2032-05-05";
		long apollo = activeProjectId(APOLLO);

		create(userSession, csrf, date, apollo, "User work", "90");
		create(adminSession, adminCsrf, date, apollo, "Admin work", "30");

		// Filtered to Budi: only Budi's 90 minutes appear.
		this.mockMvc
			.perform(get("/api/reports/timesheets").param("dateFrom", date)
				.param("dateTo", date)
				.param("projectId", String.valueOf(apollo))
				.param("userId", String.valueOf(idOf(USER)))
				.session(adminSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(1))
			.andExpect(jsonPath("$.totalMinutes").value(90))
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].userId").value(idOf(USER)))
			.andExpect(jsonPath("$.items[0].userName").value("Budi Santoso"));

		// Unfiltered, the same day and project shows both accounts, grouped per user.
		this.mockMvc
			.perform(get("/api/reports/timesheets").param("dateFrom", date)
				.param("dateTo", date)
				.param("projectId", String.valueOf(apollo))
				.session(adminSession))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(2))
			.andExpect(jsonPath("$.totalMinutes").value(120))
			.andExpect(jsonPath("$.items", hasSize(2)));
	}

	/** The report is behind the session, like every other API. */
	@Test
	void AT05_requires_a_session() throws Exception {
		this.mockMvc.perform(get("/api/reports/timesheets")).andExpect(status().isUnauthorized());
	}

	/** The report over one day and project, as the SPA calls it. */
	private ResultActions getReport(MockHttpSession session, String dateFrom, String dateTo, Long projectId)
			throws Exception {
		MockHttpServletRequestBuilder request = get("/api/reports/timesheets").param("dateFrom", dateFrom)
			.param("dateTo", dateTo);
		if (projectId != null) {
			request = request.param("projectId", String.valueOf(projectId));
		}
		return this.mockMvc.perform(request.session(session));
	}

	/** Records an entry through the API and returns its id. */
	private long create(MockHttpSession session, String csrf, String date, long projectId, String activity,
			String minutes) throws Exception {
		MvcResult created = this.mockMvc
			.perform(postJson("/api/timesheets", body(date, projectId, activity, minutes, null), csrf)
				.session(session))
			.andExpect(status().isCreated())
			.andReturn();
		Number id = JsonPath.parse(created.getResponse().getContentAsString(StandardCharsets.UTF_8)).read("$.id");
		return id.longValue();
	}

	/** A create/update body; {@code rawMinutes} is spliced in as raw JSON. */
	private static String body(String date, long projectId, String activity, String rawMinutes, String rawNotes) {
		return "{\"workDate\":\"%s\",\"projectId\":%d,\"activity\":\"%s\",\"durationMinutes\":%s,\"notes\":%s}"
			.formatted(date, projectId, activity, rawMinutes, rawNotes);
	}

	private long activeProjectId(String code) {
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
