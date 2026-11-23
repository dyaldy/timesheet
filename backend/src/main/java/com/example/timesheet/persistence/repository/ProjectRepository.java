package com.example.timesheet.persistence.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.timesheet.persistence.entity.ProjectEntity;

public interface ProjectRepository extends JpaRepository<ProjectEntity, Long> {

	/**
	 * The projects a timesheet may reference — active only (PRD section 4:
	 * "User memilih project aktif saat mengisi timesheet"), in a stable order so
	 * the select does not reshuffle between loads.
	 */
	List<ProjectEntity> findByActiveTrueOrderByCodeAsc();

}
