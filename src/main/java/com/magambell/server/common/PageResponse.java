package com.magambell.server.common;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** 페이지 번호는 1부터 시작한다. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages,
                              boolean hasNext) {

    public static <S, T> PageResponse<T> from(final Page<S> page, final Function<S, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber() + 1, page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }
}
