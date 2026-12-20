package com.fitmanager.execution;

import com.fitmanager.common.tenancy.AcademyScope;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Identificação paginada de alunos ativos sem registros recentes de treino concluído dentro do
 * escopo autenticado da academia (EVO-07, ADR-0001).
 */
@Service
@Transactional(readOnly = true)
public class InactiveStudentsService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final Clock clock;

    public InactiveStudentsService(WorkoutSessionRepository workoutSessionRepository, Clock clock) {
        this.workoutSessionRepository =
                Objects.requireNonNull(
                        workoutSessionRepository, "workoutSessionRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public InactiveStudentsPageResponse list(AcademyScope scope, InactiveStudentsQuery query) {
        ExecutionAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Instant now = Instant.now(clock);
        Instant cutoffAt = query.cutoffAt(now);
        Page<InactiveStudentProjection> pageResult =
                workoutSessionRepository.findInactiveStudents(scope.academyId(), cutoffAt, query);
        List<InactiveStudentItemResponse> items =
                pageResult.getContent().stream()
                        .map(projection -> InactiveStudentItemResponse.from(projection, now))
                        .toList();
        return InactiveStudentsPageResponse.from(query.days(), cutoffAt, pageResult, items);
    }
}
