package com.example.timesheet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.timesheet.persistence.entity.ProjectEntity;
import com.example.timesheet.persistence.entity.TimesheetEntity;
import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.TimesheetRepository;
import com.example.timesheet.persistence.repository.UserRepository;

/**
 * Timesheet capture and listing (FR-TIME-01/02).
 *
 * <p>Two rules from the project rules live here and nowhere else:
 *
 * <ul>
 * <li><b>The owner is the session user.</b> {@link CurrentUserProvider} is the
 * only source of the owner id; a {@code user_id} in the request body is never
 * bound and therefore cannot be used to write on someone else's behalf.
 * <li><b>Duration and project are validated again here</b>, on top of the DTO
 * annotations and the database CHECK constraint, because a service method can
 * be reached from somewhere other than the controller (project rules: validate
 * in the backend, and keep business rules in the service layer).
 * </ul>
 *
 * <p>Both list and create are scoped to the caller. The cross-user reads an
 * Admin is allowed (PRD section 2) belong to the detail endpoint and the report
 * — a later phase — not to this list.
 */
@Service
public class TimesheetService {

	public static final String DURATION_MESSAGE = "Duration must be a positive whole number of minutes";

	public static final String PROJECT_MESSAGE = "The project does not exist or is not active";

	public static final String DATE_RANGE_MESSAGE = "dateFrom must not be after dateTo";

	/** Upper bound for {@code size}, so one request cannot ask for the whole table. */
	public static final int MAX_PAGE_SIZE = 100;

	private final TimesheetRepository timesheetRepository;

	private final ProjectRepository projectRepository;

	private final UserRepository userRepository;

	private final CurrentUserProvider currentUserProvider;

	public TimesheetService(TimesheetRepository timesheetRepository, ProjectRepository projectRepository,
			UserRepository userRepository, CurrentUserProvider currentUserProvider) {
		this.timesheetRepository = timesheetRepository;
		this.projectRepository = projectRepository;
		this.userRepository = userRepository;
		this.currentUserProvider = currentUserProvider;
	}

	/**
	 * Records an entry owned by the logged-in account.
	 * @param durationMinutes minutes of work; must be a positive whole number
	 * @throws InvalidRequestException (400) for a bad duration, an unknown or
	 * inactive project, or a missing work date
	 */
	@Transactional
	public TimesheetEntity create(LocalDate workDate, Long projectId, String activity, BigDecimal durationMinutes,
			String notes) {
		AuthenticatedUser caller = this.currentUserProvider.requireCurrent();
		Objects.requireNonNull(workDate, "workDate");
		int minutes = requireValidDuration(durationMinutes);
		ProjectEntity project = requireActiveProject(projectId);

		UserEntity owner = this.userRepository.getReferenceById(caller.id());
		TimesheetEntity entry = new TimesheetEntity(owner, project, workDate, activity.trim(), minutes,
				normalizeNotes(notes));
		return this.timesheetRepository.saveAndFlush(entry);
	}

	/**
	 * One page of the caller's own entries, newest first, optionally narrowed by
	 * an inclusive period and a project.
	 * @param dateFrom / {@code dateTo} inclusive bounds, either may be {@code null}
	 * @throws InvalidRequestException (400) for a reversed range or a page/size
	 * outside the allowed values
	 */
	@Transactional(readOnly = true)
	public Page<TimesheetEntity> list(LocalDate dateFrom, LocalDate dateTo, Long projectId, int page, int size) {
		AuthenticatedUser caller = this.currentUserProvider.requireCurrent();
		requireOrderedRange(dateFrom, dateTo);
		requireUsablePage(page, size);

		Pageable pageable = PageRequest.of(page, size,
				Sort.by(Sort.Order.desc("workDate"), Sort.Order.desc("id")));
		return this.timesheetRepository.findAllForUser(caller.id(), dateFrom, dateTo, projectId, pageable);
	}

	/**
	 * A positive whole number of minutes. The DTO already rejects empty, 0,
	 * negative and fractional values, and the column's CHECK constraint rejects
	 * them again; this is the copy the service owns, so the rule also holds for
	 * a caller that does not go through the DTO.
	 */
	private static int requireValidDuration(BigDecimal durationMinutes) {
		if (durationMinutes == null || durationMinutes.signum() <= 0
				|| durationMinutes.stripTrailingZeros().scale() > 0) {
			throw new InvalidRequestException(DURATION_MESSAGE);
		}
		return durationMinutes.intValue();
	}

	/** A timesheet may reference an active project only (FR-TIME-01). */
	private ProjectEntity requireActiveProject(Long projectId) {
		if (projectId == null) {
			throw new InvalidRequestException(PROJECT_MESSAGE);
		}
		return this.projectRepository.findById(projectId)
			.filter(ProjectEntity::isActive)
			.orElseThrow(() -> new InvalidRequestException(PROJECT_MESSAGE));
	}

	/** {@code dateFrom} / {@code dateTo} are inclusive, and must be in order (PRD section 4). */
	private static void requireOrderedRange(LocalDate dateFrom, LocalDate dateTo) {
		if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
			throw new InvalidRequestException(DATE_RANGE_MESSAGE);
		}
	}

	private static void requireUsablePage(int page, int size) {
		if (page < 0) {
			throw new InvalidRequestException("page must not be negative");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new InvalidRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
		}
	}

	private static String normalizeNotes(String notes) {
		if (notes == null || notes.isBlank()) {
			return null;
		}
		return notes.trim();
	}

}
