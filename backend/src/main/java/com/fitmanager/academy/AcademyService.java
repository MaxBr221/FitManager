package com.fitmanager.academy;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Caso de uso administrativo para cadastro, consulta, atualização e estado de academias, com
 * registro das ações administrativas (ACA-06).
 */
@Service
@Transactional
public class AcademyService {

    private final AcademyRepository academyRepository;
    private final PlanRepository planRepository;
    private final AdministrativeAuditService auditService;
    private final Clock clock;

    public AcademyService(
            AcademyRepository academyRepository,
            PlanRepository planRepository,
            AdministrativeAuditService auditService,
            Clock clock) {
        this.academyRepository = academyRepository;
        this.planRepository = planRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    public AcademyResponse create(UUID actorUserId, SaveAcademyCommand command) {
        requireActor(actorUserId);
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Academy academy =
                Academy.create(
                        command.name(),
                        command.email(),
                        command.phone(),
                        command.address(),
                        Instant.now(clock));
        return saveAndRecord(actorUserId, academy, AdministrativeAction.ACADEMY_CREATED);
    }

    @Transactional(readOnly = true)
    public List<AcademyResponse> list(Boolean active) {
        List<Academy> academies =
                active == null
                        ? academyRepository.findAllByOrderByNameAscIdAsc()
                        : academyRepository.findAllByActiveOrderByNameAscIdAsc(active);
        return academies.stream().map(AcademyResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AcademyResponse getById(UUID academyId) {
        return AcademyResponse.from(findAcademyOrThrow(academyId));
    }

    public AcademyResponse update(
            UUID actorUserId, UUID academyId, SaveAcademyCommand command) {
        requireActor(actorUserId);
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Academy academy = findAcademyOrThrow(academyId);
        academy.updateDetails(
                command.name(),
                command.email(),
                command.phone(),
                command.address(),
                Instant.now(clock));
        return saveAndRecord(actorUserId, academy, AdministrativeAction.ACADEMY_UPDATED);
    }

    public AcademyResponse deactivate(UUID actorUserId, UUID academyId) {
        requireActor(actorUserId);
        Academy academy = findAcademyOrThrow(academyId);
        academy.deactivate(Instant.now(clock));
        return saveAndRecord(actorUserId, academy, AdministrativeAction.ACADEMY_DEACTIVATED);
    }

    public AcademyResponse reactivate(UUID actorUserId, UUID academyId) {
        requireActor(actorUserId);
        Academy academy = findAcademyOrThrow(academyId);
        academy.reactivate(Instant.now(clock));
        return saveAndRecord(actorUserId, academy, AdministrativeAction.ACADEMY_REACTIVATED);
    }

    public AcademyResponse assignPlan(UUID actorUserId, UUID academyId, UUID planId) {
        requireActor(actorUserId);
        Academy academy =
                academyRepository
                        .findByIdForUpdate(Objects.requireNonNull(academyId, "academyId não pode ser nulo."))
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        if (planId != null) {
            Plan plan =
                    planRepository
                            .findById(planId)
                            .orElseThrow(() -> new ResourceNotFoundException("Plano não encontrado."));
            if (!plan.isActive()) {
                throw new BusinessRuleException(
                        "Não é permitido atribuir um plano inativo à academia.");
            }
        }
        academy.assignPlan(planId, Instant.now(clock));
        return saveAndRecord(actorUserId, academy, AdministrativeAction.ACADEMY_PLAN_ASSIGNED);
    }

    private AcademyResponse saveAndRecord(
            UUID actorUserId, Academy academy, AdministrativeAction action) {
        Academy saved = academyRepository.save(academy);
        auditService.recordAcademyAction(actorUserId, saved.getId(), action);
        return AcademyResponse.from(saved);
    }

    private Academy findAcademyOrThrow(UUID academyId) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        return academyRepository
                .findById(academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
    }

    private static void requireActor(UUID actorUserId) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
    }
}
