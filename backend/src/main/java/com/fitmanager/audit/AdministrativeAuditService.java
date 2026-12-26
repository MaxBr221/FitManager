package com.fitmanager.audit;

import com.fitmanager.common.exception.BadRequestException;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra ações administrativas, alterações relevantes em fichas e mudanças em contas/permissões na
 * mesma transação do caso de uso que as executou: se o registro falhar, a ação é revertida.
 */
@Service
public class AdministrativeAuditService {

    public static final int MAX_PAGE_SIZE = 100;

    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

    private final AdministrativeAuditEventRepository repository;
    private final Clock clock;

    public AdministrativeAuditService(AdministrativeAuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Ações sobre a própria academia são exclusivas do Administrador da Plataforma. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAcademyAction(
            UUID actorUserId, UUID academyId, AdministrativeAction action) {
        record(
                actorUserId,
                AuditOrigin.PLATFORM_ADMIN,
                academyId,
                action,
                AuditTargetType.ACADEMY,
                academyId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordMembershipAction(
            UUID actorUserId,
            AuditOrigin origin,
            UUID academyId,
            UUID membershipId,
            AdministrativeAction action) {
        record(actorUserId, origin, academyId, action, AuditTargetType.MEMBERSHIP, membershipId);
    }

    /** Registra alterações relevantes no ciclo de vida de uma Ficha de Treino (SEG-10). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordWorkoutPlanAction(
            UUID actorUserId,
            UUID academyId,
            UUID workoutPlanId,
            AdministrativeAction action) {
        record(
                actorUserId,
                AuditOrigin.ACADEMY_SCOPE,
                academyId,
                action,
                AuditTargetType.WORKOUT_PLAN,
                workoutPlanId);
    }

    /** Registra desativação ou reativação global de conta de usuário (SEG-10). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordUserAccountAction(
            UUID actorUserId, UUID targetUserId, AdministrativeAction action) {
        record(
                actorUserId,
                AuditOrigin.PLATFORM_ADMIN,
                null,
                action,
                AuditTargetType.USER,
                targetUserId);
    }

    /** Registra cadastro, edição ou ciclo de vida de plano SaaS global (SAAS-05). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordPlanAction(
            UUID actorUserId, UUID planId, AdministrativeAction action) {
        record(
                actorUserId,
                AuditOrigin.PLATFORM_ADMIN,
                null,
                action,
                AuditTargetType.PLAN,
                planId);
    }

    /** Registra criação ou mudança de status de assinatura SaaS de uma academia (SAAS-06). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSubscriptionAction(
            UUID actorUserId,
            UUID academyId,
            UUID subscriptionId,
            AdministrativeAction action) {
        record(
                actorUserId,
                AuditOrigin.PLATFORM_ADMIN,
                academyId,
                action,
                AuditTargetType.SUBSCRIPTION,
                subscriptionId);
    }

    @Transactional(readOnly = true)
    public AdministrativeAuditEventPageResponse listByAcademy(UUID academyId, int page, int size) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        validatePagination(page, size);
        Page<AdministrativeAuditEvent> result =
                repository.findByAcademyId(academyId, PageRequest.of(page, size, NEWEST_FIRST));
        return toPageResponse(result);
    }

    @Transactional(readOnly = true)
    public AdministrativeAuditEventPageResponse search(
            UUID academyId,
            AuditTargetType targetType,
            AdministrativeAction action,
            int page,
            int size) {
        validatePagination(page, size);
        Specification<AdministrativeAuditEvent> spec =
                (root, query, cb) -> {
                    List<Predicate> predicates = new ArrayList<>();
                    if (academyId != null) {
                        predicates.add(cb.equal(root.get("academyId"), academyId));
                    }
                    if (targetType != null) {
                        predicates.add(cb.equal(root.get("targetType"), targetType));
                    }
                    if (action != null) {
                        predicates.add(cb.equal(root.get("action"), action));
                    }
                    return cb.and(predicates.toArray(Predicate[]::new));
                };
        Page<AdministrativeAuditEvent> result =
                repository.findAll(spec, PageRequest.of(page, size, NEWEST_FIRST));
        return toPageResponse(result);
    }

    private static void validatePagination(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("A página deve ser maior ou igual a zero.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "O tamanho da página deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Deslocamento da paginação excede o limite suportado.");
        }
    }

    private static AdministrativeAuditEventPageResponse toPageResponse(
            Page<AdministrativeAuditEvent> result) {
        return new AdministrativeAuditEventPageResponse(
                result.getContent().stream().map(AdministrativeAuditEventResponse::from).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    private void record(
            UUID actorUserId,
            AuditOrigin origin,
            UUID academyId,
            AdministrativeAction action,
            AuditTargetType targetType,
            UUID targetId) {
        repository.saveAndFlush(
                AdministrativeAuditEvent.record(
                        actorUserId,
                        origin,
                        academyId,
                        action,
                        targetType,
                        targetId,
                        Instant.now(clock)));
    }
}
