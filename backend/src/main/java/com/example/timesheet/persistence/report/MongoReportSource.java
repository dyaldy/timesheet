package com.example.timesheet.persistence.report;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

import com.example.timesheet.persistence.entity.ProjectEntity;
import com.example.timesheet.persistence.entity.UserEntity;
import com.example.timesheet.persistence.repository.ProjectRepository;
import com.example.timesheet.persistence.repository.ReportGroup;
import com.example.timesheet.persistence.repository.UserRepository;
import com.mongodb.MongoException;

/**
 * The report read from the CDC projection in MongoDB (PRD section 8, FR-CDC-04:
 * "endpoint rekap dapat membaca MongoDB dengan response schema dan aturan akses
 * yang sama").
 *
 * <p>Selected when {@code app.report.source=mongo}; the PostgreSQL source is the
 * default and every other endpoint keeps reading PostgreSQL either way. The two
 * sources answer with the same {@link ReportGroup} list in the same order, so
 * {@code ReportResponse} — and therefore the JSON — is identical for the same
 * data. That is what AT-09 compares.
 *
 * <p>What the mirror holds, and what it deliberately does not
 * ----------------------------------------------------------------------
 * The worker copies the timesheet's own columns and nothing else: {@code _id} is
 * the source {@code timesheets.id}, plus {@code user_id}, {@code project_id},
 * {@code work_date}, {@code activity}, {@code duration_minutes} and {@code notes}.
 * It does <b>not</b> copy user or project names, which PRD section 8 explicitly
 * allows to be read from PostgreSQL ("nama user dan project dapat dibaca dari
 * PostgreSQL"). So this class runs the aggregation in MongoDB over the ids and
 * then resolves the names through {@link UserRepository} and
 * {@link ProjectRepository}, exactly as the {@code TimesheetRepository} JPQL joins
 * them. Consequence: a rename in PostgreSQL shows up in a MongoDB report
 * immediately, without waiting for a timesheet to change.
 *
 * <p>The filters, and how they match the JPQL
 * ---------------------------------------------------------
 * <ul>
 * <li>the user scope, the project and both date bounds are the same optional
 * predicates as {@link com.example.timesheet.persistence.repository.TimesheetRepository#summarize};
 * none of them is decided here — {@code ReportService} passes the scope in;
 * <li>dates compare as strings, which is exact rather than sloppy: the worker
 * writes {@code work_date::text}, so every value is {@code YYYY-MM-DD} and
 * lexicographic order is calendar order;
 * <li>ordering is applied after the names are known, because the analogue of
 * {@code order by u.name, p.code} is over PostgreSQL data. It is a plain
 * {@code Comparator} on UTF-16 code units, where the JPQL uses the database
 * collation: the two agree for the seed's ASCII names, and a non-ASCII name
 * could sort differently between the two sources. AT-09 pins the agreement for
 * the seed data.
 * </ul>
 *
 * <p>When it answers 503 instead
 * ----------------------------------
 * The PRD maps 503 to "report data source tidak tersedia atau belum siap", and
 * {@code docs/decisions.md} (2026-11-24) reserves that status for this source.
 * Two reachable conditions produce it:
 *
 * <ol>
 * <li><b>MongoDB cannot be read</b> — the driver's failure is translated to
 * {@link ReportSourceUnavailableException}. The response message is generic, so
 * no URI or credential is ever echoed back;
 * <li><b>MongoDB answers but the projection is not ready</b> — the
 * {@code snapshot_done} flag the worker records in the {@code cdc_checkpoint}
 * document is absent or false, meaning the initial load (FR-CDC-01) has not
 * finished and the mirror is still incomplete. Serving it would report totals
 * that are lower than the truth, so a partial projection is refused rather than
 * trusted.
 * </ol>
 *
 * <p>An empty projection, by contrast, is <b>not</b> an error: once the initial
 * load has finished, "the filters matched nothing" is totals of 0 and an empty
 * list (FR-REPORT-01), which is exactly the shape the PostgreSQL source returns.
 */
@Component
@ConditionalOnProperty(name = "app.report.source", havingValue = "mongo")
public class MongoReportSource implements ReportSource {

	/** MongoDB is reachable but the mirror is still being filled (FR-CDC-01). */
	public static final String NOT_READY_MESSAGE = "The report source is not ready: the CDC initial load has not finished";

	/** MongoDB could not be read at all. Deliberately says nothing about the URI. */
	public static final String UNAVAILABLE_MESSAGE = "The report data source is unavailable";

	/** The projection refers to a user or project PostgreSQL does not have. */
	static final String INCONSISTENT_MESSAGE = "The report source is not ready: the projection does not match PostgreSQL";

	/** The timesheet columns the worker copies (see {@code cdc/cdc_worker/projection.py}). */
	private static final String USER_ID_FIELD = "user_id";

	private static final String PROJECT_ID_FIELD = "project_id";

	private static final String WORK_DATE_FIELD = "work_date";

	private static final String DURATION_FIELD = "duration_minutes";

	private static final String ENTRY_COUNT_FIELD = "entry_count";

	private static final String TOTAL_MINUTES_FIELD = "total_minutes";

	/** The one checkpoint document the worker writes (see {@code cdc_worker/checkpoint.py}). */
	private static final String CHECKPOINT_ID = "timesheet_projection";

	private static final String SNAPSHOT_DONE_FIELD = "snapshot_done";

	private final MongoTemplate mongoTemplate;

	private final UserRepository userRepository;

	private final ProjectRepository projectRepository;

	private final String projectionCollection;

	private final String checkpointCollection;

	public MongoReportSource(MongoTemplate mongoTemplate, UserRepository userRepository,
			ProjectRepository projectRepository,
			@Value("${app.report.projection-collection}") String projectionCollection,
			@Value("${app.report.checkpoint-collection}") String checkpointCollection) {
		this.mongoTemplate = mongoTemplate;
		this.userRepository = userRepository;
		this.projectRepository = projectRepository;
		this.projectionCollection = projectionCollection;
		this.checkpointCollection = checkpointCollection;
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>The collection is named in configuration rather than through Spring Data
	 * mapping annotations, because the {@code cdc_worker} process owns those names
	 * and writes them without knowing anything about this application; the shared
	 * variable names in {@code .env.example} are what keeps the two in step.
	 *
	 * @throws ReportSourceUnavailableException (503) when MongoDB cannot be read,
	 * or when it can but the initial load has not finished
	 */
	@Override
	public List<ReportGroup> summarize(Long scopedUserId, LocalDate dateFrom, LocalDate dateTo, Long projectId) {
		try {
			requireInitialLoadFinished();
			List<Document> groups = this.mongoTemplate
				.aggregate(aggregation(scopedUserId, dateFrom, dateTo, projectId), this.projectionCollection,
						Document.class)
				.getMappedResults();
			return toReportGroups(groups);
		}
		catch (DataAccessException | MongoException exception) {
			throw new ReportSourceUnavailableException(UNAVAILABLE_MESSAGE, exception);
		}
	}

	/**
	 * Refuses to answer from a mirror whose initial load has not finished.
	 *
	 * <p>This is the readiness probe {@code docs/decisions.md} (2026-11-24) said
	 * would be added with the 503 path. The flag it reads is already written by the
	 * worker for FR-CDC-04 ("status initial load"), so the two processes agree on
	 * readiness without a new signal.
	 */
	private void requireInitialLoadFinished() {
		Document checkpoint = this.mongoTemplate.getCollection(this.checkpointCollection)
			.find(new Document("_id", CHECKPOINT_ID))
			.first();
		if (checkpoint == null || !Boolean.TRUE.equals(checkpoint.get(SNAPSHOT_DONE_FIELD))) {
			throw new ReportSourceUnavailableException(NOT_READY_MESSAGE);
		}
	}

	/**
	 * The mirror of the JPQL report query: the same optional predicates, then
	 * {@code group by user_id, project_id} with {@code count} and
	 * {@code sum(duration_minutes)}.
	 *
	 * <p>The match stage is omitted when no filter is set, so an unfiltered Admin
	 * report is a plain group over the whole collection rather than a match against
	 * an empty criteria object.
	 */
	private static Aggregation aggregation(Long scopedUserId, LocalDate dateFrom, LocalDate dateTo, Long projectId) {
		List<AggregationOperation> stages = new ArrayList<>();
		if (scopedUserId != null || projectId != null || dateFrom != null || dateTo != null) {
			stages.add(Aggregation.match(criteria(scopedUserId, dateFrom, dateTo, projectId)));
		}
		stages.add(Aggregation.group(USER_ID_FIELD, PROJECT_ID_FIELD)
			.count()
			.as(ENTRY_COUNT_FIELD)
			.sum(DURATION_FIELD)
			.as(TOTAL_MINUTES_FIELD));
		return Aggregation.newAggregation(stages);
	}

	/**
	 * One predicate per filter that is present; an absent filter adds none.
	 *
	 * <p>The two date bounds are chained onto the same {@code work_date}
	 * expression rather than added as two separate {@code and(...)} calls:
	 * {@code Criteria} refuses a second expression for a key it already holds
	 * ("you can't add a second 'work_date' expression"), which is exactly the
	 * mistake this shape avoids.
	 */
	private static Criteria criteria(Long scopedUserId, LocalDate dateFrom, LocalDate dateTo, Long projectId) {
		Criteria criteria = new Criteria();
		if (scopedUserId != null) {
			criteria.and(USER_ID_FIELD).is(scopedUserId);
		}
		if (projectId != null) {
			criteria.and(PROJECT_ID_FIELD).is(projectId);
		}
		if (dateFrom != null || dateTo != null) {
			Criteria workDate = criteria.and(WORK_DATE_FIELD);
			if (dateFrom != null) {
				workDate = workDate.gte(dateFrom.toString());
			}
			if (dateTo != null) {
				workDate = workDate.lte(dateTo.toString());
			}
		}
		return criteria;
	}

	/**
	 * Turns the {@code $group} results into the report's read model, resolving the
	 * names PostgreSQL owns and applying the JPQL's ordering.
	 */
	private List<ReportGroup> toReportGroups(List<Document> groups) {
		List<Totals> totals = groups.stream().map(MongoReportSource::toTotals).toList();
		Map<Long, String> userNames = userNames(totals.stream().map(Totals::userId).toList());
		Map<Long, ProjectEntity> projects = projectsById(totals.stream().map(Totals::projectId).toList());
		return totals.stream()
			.map(total -> toReportGroup(total, userNames, projects))
			.sorted(Comparator.comparing(ReportGroup::userName).thenComparing(ReportGroup::projectCode))
			.toList();
	}

	/** One {@code $group} result: the two keys and the two aggregates. */
	private static Totals toTotals(Document group) {
		Document key = (Document) group.get("_id");
		return new Totals(number(key.get(USER_ID_FIELD)), number(key.get(PROJECT_ID_FIELD)),
				number(group.get(ENTRY_COUNT_FIELD)), number(group.get(TOTAL_MINUTES_FIELD)));
	}

	/**
	 * A BSON integer as a {@code long}. The worker writes plain ints, and
	 * {@code $count} / {@code $sum} may return either width, so the value is read
	 * through {@link Number} rather than cast to one of them.
	 */
	private static long number(Object value) {
		if (value instanceof Number number) {
			return number.longValue();
		}
		throw new ReportSourceUnavailableException(INCONSISTENT_MESSAGE);
	}

	/** The names of the users the groups mention, in one query. */
	private Map<Long, String> userNames(List<Long> userIds) {
		return this.userRepository.findAllById(userIds)
			.stream()
			.collect(Collectors.toMap(UserEntity::getId, UserEntity::getName));
	}

	/** The code and name of the projects the groups mention, in one query. */
	private Map<Long, ProjectEntity> projectsById(List<Long> projectIds) {
		return this.projectRepository.findAllById(projectIds)
			.stream()
			.collect(Collectors.toMap(ProjectEntity::getId, Function.identity()));
	}

	private static ReportGroup toReportGroup(Totals total, Map<Long, String> userNames,
			Map<Long, ProjectEntity> projects) {
		String userName = userNames.get(total.userId());
		ProjectEntity project = projects.get(total.projectId());
		if (userName == null || project == null) {
			// Users and projects are deactivated rather than deleted (FR-AUTH-02, PRD
			// section 4), so a mirrored row pointing at one PostgreSQL does not have
			// means the mirror is not in a state a report can be built from: not ready
			// rather than a 500 or a row whose name is null.
			throw new ReportSourceUnavailableException(INCONSISTENT_MESSAGE);
		}
		return new ReportGroup(total.userId(), userName, total.projectId(), project.getCode(), project.getName(),
				total.entryCount(), total.totalMinutes());
	}

	/** One {@code $group} result, before the names are resolved from PostgreSQL. */
	private record Totals(long userId, long projectId, long entryCount, long totalMinutes) {
	}

}
