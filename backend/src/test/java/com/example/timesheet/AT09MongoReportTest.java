package com.example.timesheet;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.example.timesheet.api.dto.response.ReportResponse;
import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.persistence.report.MongoReportSource;
import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.TimesheetRepository;
import com.example.timesheet.persistence.repository.UserRepository;
import com.example.timesheet.service.ReportService;
import com.jayway.jsonpath.JsonPath;
import com.mongodb.client.model.ReplaceOptions;

import jakarta.servlet.http.Cookie;

/**
 * AT-09 (PRD section 6) with FR-CDC-04: after the CDC sync, the report endpoint
 * reads MongoDB with <b>the same response schema and the same access rules</b>,
 * and the result is comparable with the PostgreSQL report.
 *
 * <p>The whole class runs with {@code app.report.source=mongo}, so every request
 * below is answered by {@link MongoReportSource}. PostgreSQL is still the source
 * of the users and projects (and of the timesheets the tests write through the
 * API); only the report's aggregation moves.
 *
 * <p><b>Who plays the worker here.</b> The {@code cdc_worker} is a separate
 * Python process, so this suite cannot run it. Instead each test mirrors the rows
 * it created into the projection using {@link #mirror}, writing the very
 * document the worker writes — {@code cdc/cdc_worker/projection.py} is the source
 * of the field list ({@code _id} = the source timesheet id, then {@code user_id},
 * {@code project_id}, {@code work_date} as {@code YYYY-MM-DD}, {@code activity},
 * {@code duration_minutes}, {@code notes}, {@code event_lsn}, {@code synced_at}).
 * What is under test is the reader: the aggregation, the name lookup, the
 * ordering and the readiness check. The worker's own half — that it mirrors
 * committed changes and resumes after a crash — is covered by the scripted
 * AT-06..AT-08 runs and by the end-to-end AT-09 comparison in the README, where
 * the real worker feeds the real endpoint.
 *
 * <p>Dates are {@code 2034-*}, which no other suite uses (they take 2031/2032/
 * 2033), and MongoDB is a fresh container per context, so the tests do not
 * interfere with the PostgreSQL-only suites.
 */
@Import({ TestcontainersConfiguration.class, MongoTestcontainersConfiguration.class })
@SpringBootTest(properties = "app.report.source=mongo")
@AutoConfigureMockMvc
class AT09MongoReportTest {

	private static final String ADMIN = "admin@example.com";

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private static final String APOLLO = "APOLLO";

	/** The collection cdc_worker mirrors the timesheets into (FR-CDC-01). */
	private static final String PROJECTION = "timesheet_projection";

	/** The collection cdc_worker records its progress in (FR-CDC-04). */
	private static final String CHECKPOINT = "cdc_checkpoint";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MongoTemplate mongoTemplate;

	@Autowired
	private TimesheetRepository timesheetRepository;

	@Autowired
	private ProjectRepository projectRepository;

	@Autowired
	private UserRepository userRepository;

	/**
	 * Starts every test from a mirror the worker would leave behind after a
	 * finished initial load: no documents, and a checkpoint whose
	 * {@code snapshot_done} is true. The 503 test turns that flag back off.
	 */
	@BeforeEach
	void resetTheMirror() {
		this.mongoTemplate.getCollection(PROJECTION).deleteMany(new Document());
		setInitialLoadFinished(true);
	}

	/**
	 * The acceptance criterion itself: the same filters against both sources
	 * return the same totals, the same groups and the same order.
	 *
	 * <p>The PostgreSQL side is built through {@link TimesheetRepository#summarize},
	 * which is exactly what the default source calls, and then compared field by
	 * field with what MongoDB answered over HTTP.
	 */
	@Test
	void AT09_the_mongo_report_matches_the_postgres_report() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String date = "2034-01-15";
		long apollo = activeProjectId(APOLLO);

		// Two accounts on one project and day, so the report has to group per
		// (user, project) and total both: 90 + 30 for Budi, 45 for the admin.
		create(userSession, csrf, date, apollo, "Budi's first entry", "90");
		create(userSession, csrf, date, apollo, "Budi's second entry", "30");
		create(adminSession, adminCsrf, date, apollo, "Admin's entry", "45");
		mirror(date, date);

		ReportResponse expected = ReportResponse.of(
				this.timesheetRepository.summarize(null, LocalDate.parse(date), LocalDate.parse(date), apollo));
		assertEquals(3, expected.totalEntries(), "the PostgreSQL report should hold all three entries");
		assertEquals(165, expected.totalMinutes());
		assertEquals(2, expected.items().size());

		ResultActions response = getReport(adminSession, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(expected.totalEntries()))
			.andExpect(jsonPath("$.totalMinutes").value(expected.totalMinutes()))
			.andExpect(jsonPath("$.totalHoursMinutes").value(expected.totalHoursMinutes()))
			.andExpect(jsonPath("$.items", hasSize(expected.items().size())));

		for (int index = 0; index < expected.items().size(); index++) {
			ReportResponse.ReportRow row = expected.items().get(index);
			response.andExpect(jsonPath("$.items[%d].userId".formatted(index)).value(row.userId()))
				.andExpect(jsonPath("$.items[%d].userName".formatted(index)).value(row.userName()))
				.andExpect(jsonPath("$.items[%d].projectId".formatted(index)).value(row.projectId()))
				.andExpect(jsonPath("$.items[%d].projectCode".formatted(index)).value(row.projectCode()))
				.andExpect(jsonPath("$.items[%d].projectName".formatted(index)).value(row.projectName()))
				.andExpect(jsonPath("$.items[%d].entryCount".formatted(index)).value(row.entryCount()))
				.andExpect(jsonPath("$.items[%d].totalMinutes".formatted(index)).value(row.totalMinutes()))
				.andExpect(jsonPath("$.items[%d].totalHoursMinutes".formatted(index)).value(row.totalHoursMinutes()));
		}
	}

	/**
	 * FR-REPORT-02 on the MongoDB source: the projection holds every user's rows,
	 * and a User's report still covers only their own.
	 */
	@Test
	void AT09_a_user_sees_only_their_own_rows_through_mongo() throws Exception {
		String csrf = csrfToken();
		MockHttpSession userSession = loginSession(USER, PASSWORD, csrf);
		String adminCsrf = csrfToken();
		MockHttpSession adminSession = loginSession(ADMIN, PASSWORD, adminCsrf);
		String date = "2034-02-10";
		long apollo = activeProjectId(APOLLO);

		create(userSession, csrf, date, apollo, "Budi's work", "30");
		create(adminSession, adminCsrf, date, apollo, "Admin's work", "60");
		mirror(date, date);

		// Both rows are in the projection; only Budi's 30 minutes may be reported.
		getReport(userSession, date, date, apollo).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(1))
			.andExpect(jsonPath("$.totalMinutes").value(30))
			.andExpect(jsonPath("$.items", hasSize(1)))
			.andExpect(jsonPath("$.items[0].userId").value(idOf(USER)))
			.andExpect(jsonPath("$.items[0].userName").value("Budi Santoso"));
	}

	/**
	 * FR-REPORT-02: the user filter stays admin-only on the MongoDB source, and it
	 * is refused by the service before any store is touched.
	 */
	@Test
	void AT09_a_user_cannot_filter_the_report_by_another_user_through_mongo() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc
			.perform(get("/api/reports/timesheets").param("userId", String.valueOf(idOf(ADMIN))).session(session))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.message").value(ReportService.USER_FILTER_MESSAGE));
	}

	/**
	 * FR-REPORT-01: once the initial load has finished, "nothing matched" is a
	 * normal 200 with totals of 0 and an empty list — an empty mirror is not a
	 * "not ready" 503.
	 */
	@Test
	void AT09_an_empty_projection_is_zero_totals_and_an_empty_list() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		getReport(session, "2034-03-01", "2034-03-31", null).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalEntries").value(0))
			.andExpect(jsonPath("$.totalMinutes").value(0))
			.andExpect(jsonPath("$.totalHoursMinutes").value("0:00"))
			.andExpect(jsonPath("$.items", hasSize(0)));
	}

	/**
	 * The "not ready" half of the PRD's 503 mapping (section 5), which
	 * {@code docs/decisions.md} (2026-11-24) reserved for this phase: while the
	 * initial load runs the mirror is incomplete, so a report read from it would
	 * show totals that are still growing. Both ways of saying "not ready" are
	 * checked: the flag the worker sets during the snapshot, and a checkpoint that
	 * does not exist at all, which is what a machine that has never run the worker
	 * looks like.
	 */
	@Test
	void AT09_reports_503_while_the_initial_load_has_not_finished() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		setInitialLoadFinished(false);
		getReport(session, "2034-04-01", "2034-04-30", null).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.message").value(MongoReportSource.NOT_READY_MESSAGE));

		// No checkpoint document at all: the worker has never completed a load.
		this.mongoTemplate.getCollection(CHECKPOINT).deleteMany(new Document());
		getReport(session, "2034-04-01", "2034-04-30", null).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.message").value(MongoReportSource.NOT_READY_MESSAGE));
	}

	/** The report stays behind the session, whichever store answers it. */
	@Test
	void AT09_requires_a_session() throws Exception {
		this.mockMvc.perform(get("/api/reports/timesheets")).andExpect(status().isUnauthorized());
	}

	/**
	 * Mirrors the rows PostgreSQL already holds for the given period into the
	 * projection, as {@code cdc_worker} does.
	 *
	 * <p>The rows are read through {@link TimesheetRepository#findAllForUser},
	 * whose {@code @EntityGraph} fetches the project, so the document is built from
	 * real columns rather than from what the test thinks it posted. The owner is
	 * the id the query was scoped to — the association stays lazy and is never
	 * mapped into a response (see {@code TimesheetEntity}).
	 */
	private void mirror(String dateFrom, String dateTo) {
		for (String email : List.of(ADMIN, USER)) {
			long userId = idOf(email);
			Page<TimesheetEntity> rows = this.timesheetRepository.findAllForUser(userId, LocalDate.parse(dateFrom),
					LocalDate.parse(dateTo), null, PageRequest.of(0, 1000));
			for (TimesheetEntity row : rows) {
				this.mongoTemplate.getCollection(PROJECTION)
					.insertOne(new Document("_id", row.getId()).append("user_id", userId)
						.append("project_id", row.getProject().getId())
						.append("work_date", row.getWorkDate().toString())
						.append("activity", row.getActivity())
						.append("duration_minutes", row.getDurationMinutes())
						.append("notes", row.getNotes())
						.append("event_lsn", "0/0")
						.append("synced_at", Date.from(Instant.now())));
			}
		}
	}

	/** Writes the checkpoint document the worker keeps, with the flag under test. */
	private void setInitialLoadFinished(boolean finished) {
		Document checkpoint = new Document("_id", "timesheet_projection").append("phase", "streaming")
			.append("snapshot_done", finished);
		this.mongoTemplate.getCollection(CHECKPOINT)
			.replaceOne(new Document("_id", "timesheet_projection"), checkpoint, new ReplaceOptions().upsert(true));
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

	/** A create body; {@code rawMinutes} is spliced in as raw JSON. */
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
		return MockMvcRequestBuilders.post(path)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json)
			.cookie(new Cookie(CSRF_COOKIE, csrfToken))
			.header(CSRF_HEADER, csrfToken);
	}

}
