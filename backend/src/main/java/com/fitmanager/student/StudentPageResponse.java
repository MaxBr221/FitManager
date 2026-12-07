package com.fitmanager.student;

import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;

/** Página ordenada alfabeticamente de alunos vinculados à academia autenticada. */
public record StudentPageResponse(
        List<StudentResponse> items, int page, int size, long totalElements, int totalPages) {

    public StudentPageResponse {
        items = List.copyOf(items);
    }

    public static StudentPageResponse from(Page<StudentResponse> pageResult) {
        Objects.requireNonNull(pageResult, "pageResult não pode ser nulo.");
        return new StudentPageResponse(
                pageResult.getContent(),
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages());
    }
}
