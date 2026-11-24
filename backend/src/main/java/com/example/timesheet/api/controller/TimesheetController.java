package com.example.timesheet.api.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.request.TimesheetRequest;
import com.example.timesheet.api.dto.response.PageResponse;
import com.example.timesheet.api.dto.response.TimesheetResponse;
import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.service.TimesheetService;

import jakarta.validation.Valid;

/**
 * Timesheet capture, listing, detail, update and delete (FR-TIME-01..04).
 *
 * <p>Nothing here decides who may do what: the filter chain requires a session
 * for anything under {@code /api/timesheets}, and {@link TimesheetService}
 * re-checks the caller and derives the owner from the session on top of that.
 * This class only binds the request, delegates, and picks the status — 200 for
 * a read or an update, 201 for a recorded entry, 204 for a delete.
 *
 * <p>The one authorization-derived value that does cross this boundary is
 * {@code editable} on the detail response, which the service computes and the
 * controller merely carries into the DTO. It tells the UI whether to draw the
 * edit and delete controls; the write endpoints check the rule again whatever
 * the UI shows.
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
		// The list is owner-scoped, so every row in it is the caller's and editable.
		return PageResponse.of(found, entry -> TimesheetResponse.of(entry, true));
	}

	/**
	 * Records an entry for the logged-in account. 201, or 400 for an invalid
	 * duration, an unknown or inactive project, or a malformed work date.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TimesheetResponse create(@Valid @RequestBody TimesheetRequest request) {
		TimesheetEntity created = this.timesheetService.create(request.workDate(), request.projectId(),
				request.activity(), request.durationMinutes(), request.notes());
		return TimesheetResponse.of(created, true);
	}

	/**
	 * One entry (FR-TIME-02). The owner reads their own; an Admin reads anyone's
	 * (PRD section 2). Anything else is a 404, not a 403, so a User cannot probe
	 * ids for entries that exist ({@code docs/decisions.md}, 2026-11-24).
	 */
	@GetMapping("/{id}")
	TimesheetResponse get(@PathVariable Long id) {
		TimesheetService.TimesheetDetail detail = this.timesheetService.get(id);
		return TimesheetResponse.of(detail.entry(), detail.editable());
	}

	/**
	 * Replaces an entry the caller owns (FR-TIME-03). 200 with the stored row;
	 * 400 for the same input problems as create (a duration that is not a
	 * positive whole number, an unknown or inactive project); 404 when the entry
	 * is not visible to the caller; 403 when it is visible but not theirs — an
	 * Admin editing another user's entry.
	 */
	@PutMapping("/{id}")
	TimesheetResponse update(@PathVariable Long id, @Valid @RequestBody TimesheetRequest request) {
		TimesheetEntity updated = this.timesheetService.update(id, request.workDate(), request.projectId(),
				request.activity(), request.durationMinutes(), request.notes());
		return TimesheetResponse.of(updated, true);
	}

	/**
	 * Removes an entry the caller owns (FR-TIME-04). 204 on success, or the same
	 * 404/403 as {@code PUT}.
	 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable Long id) {
		this.timesheetService.delete(id);
	}

}
