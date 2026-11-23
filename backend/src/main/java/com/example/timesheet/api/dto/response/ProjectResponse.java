package com.example.timesheet.api.dto.response;

import com.example.timesheet.persistence.entity.ProjectEntity;

/**
 * A project as the API exposes it (PRD section 4).
 *
 * <p>Only the fields the timesheet form needs: the {@code id} it sends back, and
 * the {@code code} / {@code name} it shows. {@code active} is omitted because the
 * endpoint returns active projects only (FR-TIME-01), so the field would be
 * constant.
 */
public record ProjectResponse(Long id, String code, String name) {

	public static ProjectResponse of(ProjectEntity project) {
		return new ProjectResponse(project.getId(), project.getCode(), project.getName());
	}

}
