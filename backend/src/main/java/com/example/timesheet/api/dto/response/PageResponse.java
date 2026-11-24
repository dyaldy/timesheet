package com.example.timesheet.api.dto.response;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/**
 * One page of a list endpoint (FR-TIME-02), so a caller can walk pages without
 * guessing: the items, the page it got, and how many there are in total.
 *
 * <p>{@code totalPages} is 0 when nothing matched, which is the honest answer
 * for an empty result — the frontend then shows an empty list, not an error.
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {

	public static <S, T> PageResponse<T> of(Page<S> source, Function<S, T> mapper) {
		return new PageResponse<>(source.getContent().stream().map(mapper).toList(), source.getNumber(),
				source.getSize(), source.getTotalElements(), source.getTotalPages());
	}

}
