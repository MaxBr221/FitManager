package com.fitmanager.exercise;

import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.validation.DomainText;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Parâmetros normalizados e validados para busca paginada no catálogo ativo de exercícios. */
public record ExerciseCatalogQuery(
        String q,
        MuscleGroup muscleGroup,
        Equipment equipment,
        ExerciseOriginFilter origin,
        int page,
        int size) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_QUERY_LENGTH = DomainText.MAX_NAME_LENGTH;

    public ExerciseCatalogQuery {
        q = normalizeSearchQuery(q);
        origin = origin == null ? ExerciseOriginFilter.ALL : origin;
        if (page < 0) {
            throw new BadRequestException("Parâmetro 'page' não pode ser negativo.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "Parâmetro 'size' deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
        }
    }

    public static ExerciseCatalogQuery defaults() {
        return new ExerciseCatalogQuery(
                null, null, null, ExerciseOriginFilter.ALL, DEFAULT_PAGE, DEFAULT_SIZE);
    }

    public static ExerciseCatalogQuery of(
            String q,
            MuscleGroup muscleGroup,
            Equipment equipment,
            ExerciseOriginFilter origin,
            Integer page,
            Integer size) {
        int resolvedPage = page == null ? DEFAULT_PAGE : page;
        int resolvedSize = size == null ? DEFAULT_SIZE : size;
        return new ExerciseCatalogQuery(
                q, muscleGroup, equipment, origin, resolvedPage, resolvedSize);
    }

    public Pageable toPageable() {
        return PageRequest.of(page, size);
    }

    private static String normalizeSearchQuery(String value) {
        String trimmed = DomainText.stripOptional(value);
        if (trimmed == null) {
            return null;
        }
        if (trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw new BadRequestException("Parâmetro de busca 'q' contém caracteres inválidos.");
        }
        if (trimmed.length() > MAX_QUERY_LENGTH) {
            throw new BadRequestException(
                    "Parâmetro de busca 'q' deve ter no máximo "
                            + MAX_QUERY_LENGTH
                            + " caracteres.");
        }
        return trimmed;
    }
}
