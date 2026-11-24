package com.example.timesheet;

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

import com.example.timesheet.persistence.report.MongoReportSource;

import jakarta.servlet.http.Cookie;

/**
 * The "unavailable" half of the PRD's 503 mapping (section 5), the state the
 * {@code docs/decisions.md} entry of 2026-11-24 said would only become reachable
 * once a second report source existed.
 *
 * <p>The report source is {@code mongo} and the URI points at a port nothing
 * listens on, so MongoDB is unreachable while PostgreSQL — which the session, the
 * users and the projects still need — is fine. That is the point of the test: the
 * failure must be a 503 that names nothing about the connection, not a 500 and
 * not a leaked URI.
 *
 * <p>No MongoDB container here on purpose; {@code AT09MongoReportTest} covers the
 * source when MongoDB is up.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.report.source=mongo",
		// `spring.mongodb.uri`, not `spring.data.mongodb.uri`: Spring Boot 4 moved
		// the property, and the old prefix is ignored at runtime (see
		// application.yml). With the old name this override silently did nothing
		// and the client went to the developer's local MongoDB instead.
		"spring.mongodb.uri=mongodb://localhost:1/?serverSelectionTimeoutMS=500" })
@AutoConfigureMockMvc
class AT09MongoReportUnavailableTest {

	private static final String USER = "budi@example.com";

	private static final String PASSWORD = "Password123!";

	private static final String CSRF_COOKIE = "XSRF-TOKEN";

	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	@Autowired
	private MockMvc mockMvc;

	/**
	 * MongoDB cannot be reached: 503 with the source's generic message — no URI, no
	 * driver stack, nothing a caller could use to probe the infrastructure.
	 */
	@Test
	void AT09_reports_503_when_mongodb_cannot_be_reached() throws Exception {
		String csrf = csrfToken();
		MockHttpSession session = loginSession(USER, PASSWORD, csrf);

		this.mockMvc.perform(get("/api/reports/timesheets").session(session))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.message").value(MongoReportSource.UNAVAILABLE_MESSAGE));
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

	/** The CSRF token the way the SPA obtains it. */
	private String csrfToken() throws Exception {
		MvcResult result = this.mockMvc.perform(get("/api/me")).andReturn();
		Cookie cookie = result.getResponse().getCookie(CSRF_COOKIE);
		assertNotNull(cookie, "the " + CSRF_COOKIE + " cookie must be issued on the first response");
		return cookie.getValue();
	}

}
