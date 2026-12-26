package com.fitmanager.academy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifica os limites operacionais do plano SaaS de uma academia adquirindo lock pessimista
 * diretamente no banco ({@code SELECT ... FOR UPDATE}) antes de ler o plano atual e contar recursos
 * ativos (SAAS-05). Isso evita tanto corridas {@code count-before-lock} quanto leituras obsoletas
 * do cache L1 do Hibernate.
 */
@Service
public class AcademyPlanLimitService {

    private final JdbcTemplate jdbcTemplate;

    public AcademyPlanLimitService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate =
                Objects.requireNonNull(jdbcTemplate, "jdbcTemplate não pode ser nulo.");
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void checkCanActivateMember(
            UUID academyId, MembershipRole role, LongSupplier currentActiveSupplier) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(role, "role não pode ser nulo.");
        Objects.requireNonNull(currentActiveSupplier, "currentActiveSupplier não pode ser nulo.");

        PlanLimitSnapshot plan = lockAcademyAndLoadFreshPlan(academyId);
        if (plan == null) {
            return;
        }
        if (role == MembershipRole.STUDENT) {
            enforceLimit(plan, plan.maxActiveStudents(), currentActiveSupplier, "alunos ativos");
        } else if (role == MembershipRole.PROFESSIONAL) {
            enforceLimit(
                    plan,
                    plan.maxActiveProfessionals(),
                    currentActiveSupplier,
                    "profissionais ativos");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void checkCanActivateCustomExercise(
            UUID academyId, LongSupplier currentActiveCustomSupplier) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(
                currentActiveCustomSupplier, "currentActiveCustomSupplier não pode ser nulo.");

        PlanLimitSnapshot plan = lockAcademyAndLoadFreshPlan(academyId);
        if (plan == null) {
            return;
        }
        enforceLimit(
                plan,
                plan.maxCustomExercises(),
                currentActiveCustomSupplier,
                "exercícios personalizados ativos");
    }

    private PlanLimitSnapshot lockAcademyAndLoadFreshPlan(UUID academyId) {
        List<UUID> lockedPlanIds =
                jdbcTemplate.query(
                        "SELECT plan_id FROM academies WHERE id = ? FOR UPDATE",
                        (rs, rowNum) -> rs.getObject("plan_id", UUID.class),
                        academyId);
        if (lockedPlanIds.isEmpty() || lockedPlanIds.getFirst() == null) {
            return null;
        }
        UUID planId = lockedPlanIds.getFirst();
        List<PlanLimitSnapshot> plans =
                jdbcTemplate.query(
                        "SELECT name, max_active_students, max_active_professionals,"
                                + " max_custom_exercises FROM plans WHERE id = ?",
                        (rs, rowNum) ->
                                new PlanLimitSnapshot(
                                        rs.getString("name"),
                                        rs.getObject("max_active_students", Integer.class),
                                        rs.getObject("max_active_professionals", Integer.class),
                                        rs.getObject("max_custom_exercises", Integer.class)),
                        planId);
        return plans.isEmpty() ? null : plans.getFirst();
    }

    private static void enforceLimit(
            PlanLimitSnapshot plan,
            Integer limit,
            LongSupplier currentActiveSupplier,
            String label) {
        if (limit == null) {
            return;
        }
        long currentActive = currentActiveSupplier.getAsLong();
        if (currentActive >= limit) {
            throw new BusinessRuleException(
                    "Limite do plano \""
                            + plan.name()
                            + "\" atingido: máximo de "
                            + limit
                            + " "
                            + label
                            + ". Faça upgrade do plano para adicionar ou reativar.");
        }
    }

    record PlanLimitSnapshot(
            String name,
            Integer maxActiveStudents,
            Integer maxActiveProfessionals,
            Integer maxCustomExercises) {}
}
