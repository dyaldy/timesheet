package com.example.timesheet.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.persistence.entity.ProjectEntity;
import com.example.timesheet.persistence.repository.ProjectRepository;

/**
 * Project lookups (PRD section 4).
 *
 * <p>Only active projects are exposed, because a timesheet may reference an
 * active project only (FR-TIME-01). The caller's identity is re-checked here on
 * top of the route rule, the way every other service does — the authorization
 * decision never lives only in the filter chain (project rules). Deactivated
 * projects are left out rather than hidden: an entry that already points at one
 * stays valid, which is why the rule lives here and not in a foreign key.
 */
@Service
public class ProjectService {

	private final ProjectRepository projectRepository;

	private final CurrentUserProvider currentUserProvider;

	public ProjectService(ProjectRepository projectRepository, CurrentUserProvider currentUserProvider) {
		this.projectRepository = projectRepository;
		this.currentUserProvider = currentUserProvider;
	}

	/** The active projects, for the timesheet form's project select. */
	@Transactional(readOnly = true)
	public List<ProjectEntity> listActive() {
		this.currentUserProvider.requireCurrent();
		return this.projectRepository.findByActiveTrueOrderByCodeAsc();
	}

}
