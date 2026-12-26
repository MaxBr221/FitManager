package com.fitmanager.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.academy.Plan;
import com.fitmanager.academy.PlanRepository;
import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.persistence.UniqueConstraintSupport;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra ciclo de vida de assinaturas SaaS, integração com {@link PaymentGateway} e
 * processamento idempotente de webhooks assinados via HMAC-SHA256 (SAAS-06).
 */
@Service
@Transactional
public class SubscriptionService {

    public static final int MAX_PAGE_SIZE = 100;
    private static final String OPEN_ACADEMY_INDEX = "uq_subscriptions_open_academy";
    private static final Sort NEWEST_FIRST =
            Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final SubscriptionRepository subscriptionRepository;
    private final BillingWebhookEventRepository webhookEventRepository;
    private final AcademyRepository academyRepository;
    private final PlanRepository planRepository;
    private final PaymentGateway paymentGateway;
    private final WebhookSignatureVerifier signatureVerifier;
    private final AdministrativeAuditService auditService;
    private final BillingProperties billingProperties;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final Clock clock;

    public SubscriptionService(
            SubscriptionRepository subscriptionRepository,
            BillingWebhookEventRepository webhookEventRepository,
            AcademyRepository academyRepository,
            PlanRepository planRepository,
            PaymentGateway paymentGateway,
            WebhookSignatureVerifier signatureVerifier,
            AdministrativeAuditService auditService,
            BillingProperties billingProperties,
            ObjectMapper objectMapper,
            Validator validator,
            Clock clock) {
        this.subscriptionRepository = subscriptionRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.academyRepository = academyRepository;
        this.planRepository = planRepository;
        this.paymentGateway = paymentGateway;
        this.signatureVerifier = signatureVerifier;
        this.auditService = auditService;
        this.billingProperties = billingProperties;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.clock = clock;
    }

    public SubscriptionResponse createSubscription(
            UUID actorUserId, UUID academyId, UUID planId) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(planId, "planId não pode ser nulo.");
        if (!billingProperties.enabled()) {
            throw new BusinessRuleException(
                    "Integração de cobrança está desabilitada neste ambiente (BILLING_ENABLED=false).");
        }

        Academy academy =
                academyRepository
                        .findByIdForUpdate(academyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        if (!academy.isActive()) {
            throw new BusinessRuleException("Academia inativa não pode abrir nova assinatura.");
        }
        Plan plan =
                planRepository
                        .findById(planId)
                        .orElseThrow(() -> new ResourceNotFoundException("Plano não encontrado."));
        if (!plan.isActive()) {
            throw new BusinessRuleException("Plano inativo não pode ser contratado.");
        }
        if (subscriptionRepository.existsOpenByAcademyId(academyId)) {
            throw new ConflictException(
                    "Esta academia já possui uma assinatura em aberto.");
        }

        UUID subscriptionId = UUID.randomUUID();
        PaymentGateway.GatewaySubscriptionResult gatewayResult =
                paymentGateway.createSubscription(
                        new PaymentGateway.CreateGatewaySubscriptionCommand(
                                subscriptionId,
                                academy.getId(),
                                plan.getId(),
                                plan.getCode(),
                                plan.getMonthlyPriceBrl()));

        Subscription subscription =
                Subscription.createPending(
                        subscriptionId,
                        academy.getId(),
                        plan.getId(),
                        gatewayResult.provider(),
                        gatewayResult.externalSubscriptionId(),
                        gatewayResult.checkoutUrl(),
                        plan.getMonthlyPriceBrl(),
                        Instant.now(clock));

        Subscription saved;
        try {
            saved = subscriptionRepository.saveAndFlush(subscription);
        } catch (DataIntegrityViolationException ex) {
            if (UniqueConstraintSupport.isUniqueViolation(ex, OPEN_ACADEMY_INDEX)) {
                throw new ConflictException("Esta academia já possui uma assinatura em aberto.");
            }
            throw ex;
        }
        auditService.recordSubscriptionAction(
                actorUserId, academy.getId(), saved.getId(), AdministrativeAction.SUBSCRIPTION_CREATED);
        return SubscriptionResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public SubscriptionPageResponse list(
            UUID academyId, SubscriptionStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Parâmetros de paginação inválidos.");
        }
        Specification<Subscription> spec =
                (root, query, cb) -> {
                    List<Predicate> predicates = new ArrayList<>();
                    if (academyId != null) {
                        predicates.add(cb.equal(root.get("academyId"), academyId));
                    }
                    if (status != null) {
                        predicates.add(cb.equal(root.get("status"), status));
                    }
                    return cb.and(predicates.toArray(Predicate[]::new));
                };
        Page<Subscription> result =
                subscriptionRepository.findAll(spec, PageRequest.of(page, size, NEWEST_FIRST));
        return SubscriptionPageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public SubscriptionResponse getById(UUID subscriptionId) {
        Objects.requireNonNull(subscriptionId, "subscriptionId não pode ser nulo.");
        return subscriptionRepository
                .findById(subscriptionId)
                .map(SubscriptionResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Assinatura não encontrada."));
    }

    public SubscriptionResponse cancel(UUID actorUserId, UUID subscriptionId) {
        return cancel(actorUserId, subscriptionId, null);
    }

    public SubscriptionResponse cancel(UUID actorUserId, UUID subscriptionId, String reason) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(subscriptionId, "subscriptionId não pode ser nulo.");
        Subscription subscription =
                subscriptionRepository
                        .findByIdForUpdate(subscriptionId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Assinatura não encontrada."));
        boolean transitioned = subscription.cancel(Instant.now(clock), reason);
        Subscription saved = subscriptionRepository.saveAndFlush(subscription);
        if (transitioned) {
            auditService.recordSubscriptionAction(
                    actorUserId,
                    saved.getAcademyId(),
                    saved.getId(),
                    AdministrativeAction.SUBSCRIPTION_CANCELLED);
        }
        return SubscriptionResponse.from(saved);
    }

    public SubscriptionResponse markPastDue(UUID actorUserId, UUID subscriptionId) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(subscriptionId, "subscriptionId não pode ser nulo.");
        Subscription subscription =
                subscriptionRepository
                        .findByIdForUpdate(subscriptionId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Assinatura não encontrada."));
        boolean transitioned = subscription.markPastDue(Instant.now(clock));
        Subscription saved = subscriptionRepository.saveAndFlush(subscription);
        if (transitioned) {
            auditService.recordSubscriptionAction(
                    actorUserId,
                    saved.getAcademyId(),
                    saved.getId(),
                    AdministrativeAction.SUBSCRIPTION_MARKED_PAST_DUE);
        }
        return SubscriptionResponse.from(saved);
    }

    public SubscriptionResponse confirmPaymentManual(UUID actorUserId, UUID subscriptionId) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(subscriptionId, "subscriptionId não pode ser nulo.");
        Subscription subscription =
                subscriptionRepository
                        .findByIdForUpdate(subscriptionId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Assinatura não encontrada."));
        if (subscription.getStatus() == SubscriptionStatus.ACTIVE) {
            throw new BusinessRuleException("Assinatura já está ativa.");
        }
        Instant now = Instant.now(clock);
        Instant end = now.plus(Duration.ofDays(billingProperties.billingCycleDays()));
        subscription.activate(now, end, now);
        Subscription saved = subscriptionRepository.saveAndFlush(subscription);

        Academy academy =
                academyRepository
                        .findByIdForUpdate(saved.getAcademyId())
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        academy.assignPlan(saved.getPlanId(), now);
        academyRepository.saveAndFlush(academy);

        auditService.recordSubscriptionAction(
                actorUserId,
                saved.getAcademyId(),
                saved.getId(),
                AdministrativeAction.SUBSCRIPTION_ACTIVATED);
        return SubscriptionResponse.from(saved);
    }

    public ExpireOverdueSubscriptionsResponse expireOverduePastDue(
            UUID actorUserId, int graceDays) {
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        if (graceDays < 1 || graceDays > 90) {
            throw new BadRequestException("O prazo de tolerância deve estar entre 1 e 90 dias.");
        }
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(Duration.ofDays(graceDays));
        List<Subscription> overdue = subscriptionRepository.findOverduePastDueForUpdate(cutoff);
        int expiredCount = 0;
        for (Subscription subscription : overdue) {
            if (subscription.expire(now)) {
                subscriptionRepository.saveAndFlush(subscription);
                auditService.recordSubscriptionAction(
                        actorUserId,
                        subscription.getAcademyId(),
                        subscription.getId(),
                        AdministrativeAction.SUBSCRIPTION_EXPIRED);
                expiredCount++;
            }
        }
        return new ExpireOverdueSubscriptionsResponse(expiredCount, graceDays);
    }

    public BillingWebhookResult processWebhook(byte[] rawPayload, String signatureHeader) {
        signatureVerifier.verifyOrThrow(rawPayload, signatureHeader);

        BillingWebhookPayload payload = parseAndValidateWebhook(rawPayload);
        String provider = payload.provider().trim();
        if (!provider.equals(paymentGateway.providerName())) {
            throw new BadRequestException("Provedor do webhook não corresponde ao configurado.");
        }
        String externalEventId = payload.eventId().trim();

        Subscription subscription =
                subscriptionRepository
                        .findByProviderAndExternalIdForUpdate(
                                provider, payload.externalSubscriptionId().trim())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Assinatura não encontrada."));

        Instant now = Instant.now(clock);
        int inserted =
                webhookEventRepository.insertIfAbsent(
                        UUID.randomUUID(),
                        provider,
                        externalEventId,
                        payload.eventType().name(),
                        subscription.getId(),
                        now);
        if (inserted == 0) {
            return new BillingWebhookResult("IGNORED_DUPLICATE", subscription.getStatus());
        }

        switch (payload.eventType()) {
            case PAYMENT_CONFIRMED -> {
                if (subscription.getStatus() == SubscriptionStatus.CANCELLED
                        || subscription.getStatus() == SubscriptionStatus.EXPIRED) {
                    return new BillingWebhookResult(
                            "IGNORED_TERMINAL_STATE", subscription.getStatus());
                }
                Instant start = payload.periodStart() != null ? payload.periodStart() : now;
                Instant end =
                        payload.periodEnd() != null
                                ? payload.periodEnd()
                                : start.plus(Duration.ofDays(billingProperties.billingCycleDays()));
                subscription.activate(start, end, now);
                subscriptionRepository.saveAndFlush(subscription);
                Academy academy =
                        academyRepository
                                .findByIdForUpdate(subscription.getAcademyId())
                                .orElseThrow(
                                        () ->
                                                new ResourceNotFoundException(
                                                        "Academia não encontrada."));
                academy.assignPlan(subscription.getPlanId(), now);
                academyRepository.saveAndFlush(academy);
            }
            case PAYMENT_FAILED -> {
                subscription.markPastDue(now);
                subscriptionRepository.saveAndFlush(subscription);
            }
            case SUBSCRIPTION_CANCELLED -> {
                subscription.cancel(now);
                subscriptionRepository.saveAndFlush(subscription);
            }
            case SUBSCRIPTION_EXPIRED -> {
                subscription.expire(now);
                subscriptionRepository.saveAndFlush(subscription);
            }
        }

        return new BillingWebhookResult("PROCESSED", subscription.getStatus());
    }

    private BillingWebhookPayload parseAndValidateWebhook(byte[] rawPayload) {
        BillingWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawPayload, BillingWebhookPayload.class);
        } catch (IOException ex) {
            throw new BadRequestException("Payload do webhook inválido.");
        }
        Set<ConstraintViolation<BillingWebhookPayload>> violations = validator.validate(payload);
        if (!violations.isEmpty()) {
            throw new BadRequestException(violations.iterator().next().getMessage());
        }
        return payload;
    }
}
