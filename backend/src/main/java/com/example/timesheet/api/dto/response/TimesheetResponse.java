package com.example.timesheet.api.dto.response;

import java.time.LocalDate;

import com.example.timesheet.persistence.entity.TimesheetEntity;

/**
 * A timesheet entry as the API exposes it (FR-TIME-01..04).
 *
 * <p>Only the fields the list, the detail view and the form need. The project
 * is flattened to its id, code and name so the list does not have to fetch the
 * projects separately; the owner is not part of the response, because the list
 * and the create/update responses are always the caller's own entries.
 *
 * <p>{@code editable} says whether the caller may change or delete this entry.
 * It is {@code true} everywhere except on the detail of an entry an Admin is
 * reading but does not own, which is the one case where the UI must not offer
 * the controls. The caller passes it in rather than this record deriving it, so
 * the ownership rule stays in {@code TimesheetService} — a DTO never decides
 * authorization.
 */
public record TimesheetResponse(Long id, LocalDate workDate, Long projectId, String projectCode, String projectName,
		String activity, int durationMinutes, String notes, boolean editable) {

	public static TimesheetResponse of(TimesheetEntity entry, boolean editable) {
		return new TimesheetResponse(entry.getId(), entry.getWorkDate(), entry.getProject().getId(),
				entry.getProject().getCode(), entry.getProject().getName(), entry.getActivity(),
				entry.getDurationMinutes(), entry.getNotes(), editable);
	}

}
