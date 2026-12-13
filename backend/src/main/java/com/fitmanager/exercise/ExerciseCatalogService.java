package com.fitmanager.exercise;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyIsolationPolicy;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta e pesquisa paginada do catálogo de exercícios visíveis ao escopo da academia
 * (padrões globais compartilhados e personalizados da própria academia).
 */
@Service
@Transactional(readOnly = true)
public class ExerciseCatalogService {

    private final ExerciseRepository exerciseRepository;

    public ExerciseCatalogService(ExerciseRepository exerciseRepository) {
        this.exerciseRepository =
                Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
    }

    public ExercisePageResponse searchCatalog(AcademyScope scope, ExerciseCatalogQuery query) {
        requireMemberScope(scope);
        ExerciseCatalogQuery effectiveQuery =
                query == null ? ExerciseCatalogQuery.defaults() : query;
        return ExercisePageResponse.from(
                exerciseRepository.searchActiveCatalog(scope.academyId(), effectiveQuery));
    }

    public ExerciseResponse getById(AcademyScope scope, UUID exerciseId) {
        requireMemberScope(scope);
        Objects.requireNonNull(exerciseId, "exerciseId não pode ser nulo.");
        Exercise exercise =
                exerciseRepository
                        .findReadableById(exerciseId, scope.academyId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Exercício não encontrado."));
        AcademyIsolationPolicy.requireReadableSharedOrOwned(scope, exercise.getAcademyId());
        return ExerciseResponse.from(exercise);
    }

    private static void requireMemberScope(AcademyScope scope) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)
                && !scope.hasRole(MembershipRole.STUDENT)) {
            throw new ForbiddenException(
                    "Apenas membros ativos da academia podem consultar o catálogo de"
                            + " exercícios.");
        }
    }
}
