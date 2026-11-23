package com.example.timesheet.persistence.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A row of {@code projects} (PRD section 4).
 *
 * <p>Read-only: PRD section 4 says projects are prepared through the seed, and
 * the only endpoint in scope lists the active ones for the timesheet form (P4).
 * Nothing in the application writes this table, so there are no setters and no
 * JPA lifecycle callbacks — {@code created_at} is only used for a stable seed
 * order and is set by the migration's DEFAULT.
 */
@Entity
@Table(name = "projects")
public class ProjectEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "code", nullable = false, unique = true)
	private String code;

	@Column(name = "name", nullable = false)
	private String name;

	@Column(name = "active", nullable = false)
	private boolean active;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected ProjectEntity() {
		// for JPA
	}

	public Long getId() {
		return this.id;
	}

	public String getCode() {
		return this.code;
	}

	public String getName() {
		return this.name;
	}

	public boolean isActive() {
		return this.active;
	}

}
