package com.example.timesheet.api.controller;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.response.ReportResponse;
import com.example.timesheet.service.ReportService;

/**
 * The timesheet report (FR-REPORT-01/02; endpoint table in PRD section 5).
 *
 * <p>{@code GET /api/reports/timesheets} returns the caller's totals over the
 * entries matching the filters. As everywhere else, nothing here decides who
 * may see what: the filter chain requires a session, and
 * {@link ReportService} scopes the query to the caller's role on top of that —
 * a User's report covers only their own entries, an Admin's may cover everyone
 * or one chosen user. This class only binds the optional filters, delegates,
 * and returns 200 (an empty result is a 200 with totals of 0, not an error).
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	/**
	 * The report for the caller. {@code dateFrom} / {@code dateTo} are inclusive
	 * and either may be omitted; {@code projectId} narrows to one project;
	 * {@code userId} is the admin-only user filter. A reversed range is a 400,
	 * and a User asking to be filtered by another user is a 403
	 * (FR-REPORT-02, PRD section 4).
	 */
	@GetMapping("/timesheets")
	ReportResponse timesheets(@RequestParam(required = false) LocalDate dateFrom,
			@RequestParam(required = false) LocalDate dateTo, @RequestParam(required = false) Long projectId,
			@RequestParam(required = false) Long userId) {
		return this.reportService.summarize(dateFrom, dateTo, projectId, userId);
	}

}
