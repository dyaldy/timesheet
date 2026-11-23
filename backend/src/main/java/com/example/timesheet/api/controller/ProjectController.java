package com.example.timesheet.api.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.timesheet.api.dto.response.ProjectResponse;
import com.example.timesheet.service.ProjectService;

/**
 * Project lookup (PRD section 4; endpoint table in section 5).
 *
 * <p>{@code GET /api/projects} lists the active projects for an authenticated
 * account. The filter chain already requires a session for anything outside the
 * public paths, and {@link ProjectService} re-checks the caller before reading,
 * so this class only maps entities to DTOs and returns 200.
 */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

	private final ProjectService projectService;

	public ProjectController(ProjectService projectService) {
		this.projectService = projectService;
	}

	/** The active projects, for the timesheet form. 200; 401 without a session. */
	@GetMapping
	List<ProjectResponse> list() {
		return this.projectService.listActive().stream().map(ProjectResponse::of).toList();
	}

}
