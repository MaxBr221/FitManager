package com.fitmanager.academy;

import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta somente leitura do consumo agregado atual frente aos limites do plano de uma academia
 * (SAAS-05, sem PII e sem criar ciclos entre pacotes).
 */
@Service
@Transactional(readOnly = true)
public class AcademyPlanUsageService {

    private final AcademyRepository academyRepository;
    private final PlanRepository planRepository;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public AcademyPlanUsageService(
            AcademyRepository academyRepository,
            PlanRepository planRepository,
            JdbcTemplate jdbcTemplate,
            Clock clock) {
        this.academyRepository =
                Objects.requireNonNull(academyRepository, "academyRepository não pode ser nulo.");
        this.planRepository =
                Objects.requireNonNull(planRepository, "planRepository não pode ser nulo.");
        this.jdbcTemplate =
                Objects.requireNonNull(jdbcTemplate, "jdbcTemplate não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public AcademyPlanUsageResponse getUsage(UUID academyId) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Academy academy =
                academyRepository
                        .findById(academyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        PlanResponse planResponse =
                academy.getPlanId() == null
                        ? null
                        : planRepository
                                .findById(academy.getPlanId())
                                .map(PlanResponse::from)
                                .orElse(null);

        long activeStudents = countActiveMembers(academyId, "STUDENT");
        long activeProfessionals = countActiveMembers(academyId, "PROFESSIONAL");
        long activeCustomExercises = countActiveCustomExercises(academyId);

        return new AcademyPlanUsageResponse(
                academy.getId(),
                planResponse,
                activeStudents,
                activeProfessionals,
                activeCustomExercises,
                Instant.now(clock));
    }

    private long countActiveMembers(UUID academyId, String role) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM academy_memberships"
                                + " WHERE academy_id = ? AND role = ? AND active = TRUE",
                        Long.class,
                        academyId,
                        role);
        return count != null ? count : 0L;
    }

    private long countActiveCustomExercises(UUID academyId) {
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM exercises"
                                + " WHERE academy_id = ? AND active = TRUE",
                        Long.class,
                        academyId);
        return count != null ? count : 0L;
    }
}
