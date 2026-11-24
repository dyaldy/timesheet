package com.example.timesheet.api.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.request.TimesheetCreateRequest;
import com.example.timesheet.api.dto.response.PageResponse;
import com.example.timesheet.api.dto.response.TimesheetResponse;
import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.service.TimesheetService;

import jakarta.validation.Valid;

/**
 * Timesheet capture and listing (FR-TIME-01/02).
 *
 * <p>Nothing here decides who may do what: the filter chain requires a session
 * for anything under {@code /api/timesheets}, and {@link TimesheetService}
 * re-checks the caller and derives the owner from the session on top of that.
 * This class only binds the request, delegates, and picks the status — 200 for
 * the list, 201 for a recorded entry.
 */
@RestController
@RequestMapping("/api/timesheets")
public class TimesheetController {

	private final TimesheetService timesheetService;

	public TimesheetController(TimesheetService timesheetService) {
		this.timesheetService = timesheetService;
	}

	/**
	 * The caller's own entries, newest first.
	 *
	 * <p>{@code dateFrom} / {@code dateTo} are inclusive bounds and either may
	 * be omitted; {@code projectId} narrows to one project; {@code page} is
	 * zero-based. A reversed range or an out-of-range page or size is a 400
	 * (FR-TIME-02, PRD section 4).
	 */
	@GetMapping
	PageResponse<TimesheetResponse> list(@RequestParam(required = false) LocalDate dateFrom,
			@RequestParam(required = false) LocalDate dateTo, @RequestParam(required = false) Long projectId,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		Page<TimesheetEntity> found = this.timesheetService.list(dateFrom, dateTo, projectId, page, size);
		return PageResponse.of(found, TimesheetResponse::of);
	}

	/**
	 * Records an entry for the logged-in account. 201, or 400 for an invalid
	 * duration, an unknown or inactive project, or a malformed work date.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TimesheetResponse create(@Valid @RequestBody TimesheetCreateRequest request) {
		TimesheetEntity created = this.timesheetService.create(request.workDate(), request.projectId(),
				request.activity(), request.durationMinutes(), request.notes());
		return TimesheetResponse.of(created);
	}

}
