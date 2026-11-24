package com.example.timesheet.persistence.report;

/**
 * The report's chosen data source cannot answer right now (PRD section 5: 503
 * "report data source tidak tersedia atau belum siap").
 *
 * <p>Only the {@code mongo} source raises it, in two situations: MongoDB cannot
 * be reached at all, or it answers but the CDC initial load has not finished, so
 * the projection is still incomplete (FR-CDC-01). The default PostgreSQL source
 * never raises it — the table it reads is the one every other endpoint writes.
 *
 * <p>It lives beside the sources rather than in the service layer because the
 * condition is a property of the store, not of a business rule: the service
 * decides <i>whose</i> rows a report may cover, and this exception says the store
 * could not be read. The status code itself is still chosen in the API layer
 * ({@code api/error/GlobalExceptionHandler}), as it is for every other
 * exception, so the three-layer rule holds. The message never carries a
 * connection string or a credential.
 */
public class ReportSourceUnavailableException extends RuntimeException {

	/** A source that cannot be read, with the driver's own failure as the cause. */
	public ReportSourceUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

	/** A source that is reachable but not usable yet. */
	public ReportSourceUnavailableException(String message) {
		super(message);
	}

}
