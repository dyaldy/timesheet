package com.example.timesheet.persistence.entity;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * A row of {@code timesheets} (PRD section 4).
 *
 * <p>{@code user} and {@code project} are the two foreign keys. The owner is
 * only ever read from the session ({@link com.example.timesheet.service.CurrentUserProvider}),
 * never from a request body (project rules), which is why there is no
 * {@code userId} on the request DTOs. Both associations are lazy: the list and
 * the create response need the project's code and name, so
 * {@code TimesheetRepository} fetches it deliberately for those queries; the
 * owner is never mapped into a response, so it stays lazy.
 *
 * <p>{@code duration_minutes} is a plain {@code int}: the column is an
 * {@code INTEGER} with the {@code ck_timesheets_duration_positive} CHECK
 * constraint, so the database itself is the last line of defence for the
 * AT-03 rule (positive whole minutes only).
 */
@Entity
@Table(name = "timesheets")
public class TimesheetEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private UserEntity user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "project_id", nullable = false)
	private ProjectEntity project;

	@Column(name = "work_date", nullable = false)
	private LocalDate workDate;

	@Column(name = "activity", nullable = false)
	private String activity;

	@Column(name = "duration_minutes", nullable = false)
	private int durationMinutes;

	/** Optional notes; {@code null} when the user left the field empty. */
	@Column(name = "notes")
	private String notes;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected TimesheetEntity() {
		// for JPA
	}

	/**
	 * A new entry. The caller has already resolved the owner (from the session)
	 * and verified the project is active, and has validated the duration.
	 */
	public TimesheetEntity(UserEntity user, ProjectEntity project, LocalDate workDate, String activity,
			int durationMinutes, String notes) {
		this.user = user;
		this.project = project;
		this.workDate = workDate;
		this.activity = activity;
		this.durationMinutes = durationMinutes;
		this.notes = notes;
	}

	/**
	 * Replaces the fields a user may change on their own entry (FR-TIME-03).
	 *
	 * <p>{@code id} and {@code user} are untouched, so an update can never move
	 * an entry to another owner or change which row it is. The caller has
	 * already checked that the entry belongs to the session user and has
	 * validated the duration and the project, exactly as for a new entry.
	 */
	public void update(ProjectEntity project, LocalDate workDate, String activity, int durationMinutes,
			String notes) {
		this.project = project;
		this.workDate = workDate;
		this.activity = activity;
		this.durationMinutes = durationMinutes;
		this.notes = notes;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public Long getId() {
		return this.id;
	}

	public UserEntity getUser() {
		return this.user;
	}

	public ProjectEntity getProject() {
		return this.project;
	}

	public LocalDate getWorkDate() {
		return this.workDate;
	}

	public String getActivity() {
		return this.activity;
	}

	public int getDurationMinutes() {
		return this.durationMinutes;
	}

	public String getNotes() {
		return this.notes;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

}
