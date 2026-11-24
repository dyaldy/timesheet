package com.example.timesheet.api.dto.response;

import java.time.LocalDate;

import com.example.timesheet.persistence.entity.TimesheetEntity;

/**
 * A timesheet entry as the API exposes it (FR-TIME-01/02).
 *
 * <p>Only the fields the list and the form need. The project is flattened to
 * its id, code and name so the list does not have to fetch the projects
 * separately; the owner is not part of the response, because the list returns
 * the caller's own entries only.
 */
public record TimesheetResponse(Long id, LocalDate workDate, Long projectId, String projectCode, String projectName,
		String activity, int durationMinutes, String notes) {

	public static TimesheetResponse of(TimesheetEntity entry) {
		return new TimesheetResponse(entry.getId(), entry.getWorkDate(), entry.getProject().getId(),
				entry.getProject().getCode(), entry.getProject().getName(), entry.getActivity(),
				entry.getDurationMinutes(), entry.getNotes());
	}

}
