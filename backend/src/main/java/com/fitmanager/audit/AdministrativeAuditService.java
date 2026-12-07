package com.fitmanager.audit;

import com.fitmanager.common.exception.BadRequestException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra ações administrativas na mesma transação do caso de uso que as executou: se o registro
 * falhar, a ação é revertida.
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

    @Transactional(readOnly = true)
    public AdministrativeAuditEventPageResponse listByAcademy(UUID academyId, int page, int size) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        if (page < 0) {
            throw new BadRequestException("A página deve ser maior ou igual a zero.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "O tamanho da página deve estar entre 1 e " + MAX_PAGE_SIZE + ".");
        }
        Page<AdministrativeAuditEvent> result =
                repository.findByAcademyId(academyId, PageRequest.of(page, size, NEWEST_FIRST));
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
