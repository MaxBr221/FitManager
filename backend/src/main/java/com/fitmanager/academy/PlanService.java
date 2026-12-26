package com.fitmanager.academy;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.persistence.UniqueConstraintSupport;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Caso de uso global para curadoria e ciclo de vida de planos SaaS (SAAS-05). */
@Service
@Transactional
public class PlanService {

    private static final String CODE_INDEX = "uq_plans_code_upper";

    private final PlanRepository planRepository;
    private final AdministrativeAuditService auditService;
    private final Clock clock;

    public PlanService(
            PlanRepository planRepository,
            AdministrativeAuditService auditService,
            Clock clock) {
        this.planRepository =
                Objects.requireNonNull(planRepository, "planRepository não pode ser nulo.");
        this.auditService =
                Objects.requireNonNull(auditService, "auditService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public PlanResponse create(UUID actorUserId, SavePlanCommand command) {
        requireActor(actorUserId);
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Plan plan =
                Plan.create(
                        command.code(),
                        command.name(),
                        command.description(),
                        command.monthlyPriceBrl(),
                        command.maxActiveStudents(),
                        command.maxActiveProfessionals(),
                        command.maxCustomExercises(),
                        Instant.now(clock));
        if (planRepository.existsByNormalizedCode(plan.getCode())) {
            throw duplicateCodeConflict();
        }
        return saveAndRecord(actorUserId, plan, AdministrativeAction.PLAN_CREATED);
    }

    @Transactional(readOnly = true)
    public List<PlanResponse> list(Boolean active) {
        List<Plan> plans =
                active == null
                        ? planRepository.findAllByOrderByMonthlyPriceBrlAscNameAscIdAsc()
                        : planRepository.findAllByActiveOrderByMonthlyPriceBrlAscNameAscIdAsc(
                                active);
        return plans.stream().map(PlanResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PlanResponse getById(UUID planId) {
        return PlanResponse.from(findPlanOrThrow(planId));
    }

    public PlanResponse update(UUID actorUserId, UUID planId, SavePlanCommand command) {
        requireActor(actorUserId);
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Plan plan = findPlanOrThrow(planId);
        String normalizedCode = Plan.normalizeCode(command.code());
        if (planRepository.existsByNormalizedCodeAndIdNot(normalizedCode, planId)) {
            throw duplicateCodeConflict();
        }
        plan.updateDetails(
                normalizedCode,
                command.name(),
                command.description(),
                command.monthlyPriceBrl(),
                command.maxActiveStudents(),
                command.maxActiveProfessionals(),
                command.maxCustomExercises(),
                Instant.now(clock));
        return saveAndRecord(actorUserId, plan, AdministrativeAction.PLAN_UPDATED);
    }

    public PlanResponse deactivate(UUID actorUserId, UUID planId) {
        requireActor(actorUserId);
        Plan plan = findPlanOrThrow(planId);
        plan.deactivate(Instant.now(clock));
        return saveAndRecord(actorUserId, plan, AdministrativeAction.PLAN_DEACTIVATED);
    }

    public PlanResponse reactivate(UUID actorUserId, UUID planId) {
        requireActor(actorUserId);
        Plan plan = findPlanOrThrow(planId);
        plan.reactivate(Instant.now(clock));
        return saveAndRecord(actorUserId, plan, AdministrativeAction.PLAN_REACTIVATED);
    }

    private PlanResponse saveAndRecord(
            UUID actorUserId, Plan plan, AdministrativeAction action) {
        try {
            Plan saved = planRepository.saveAndFlush(plan);
            auditService.recordPlanAction(actorUserId, saved.getId(), action);
            return PlanResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (UniqueConstraintSupport.isUniqueViolation(ex, CODE_INDEX)) {
                throw duplicateCodeConflict();
            }
            throw ex;
        }
    }

    private Plan findPlanOrThrow(UUID planId) {
        Objects.requireNonNull(planId, "planId não pode ser nulo.");
        return planRepository
                .findById(planId)
                .orElseThrow(() -> new ResourceNotFoundException("Plano não encontrado."));
    }

    private static ConflictException duplicateCodeConflict() {
        return new ConflictException("Já existe um plano cadastrado com este código.");
    }

    private static void requireActor(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
    }
}
