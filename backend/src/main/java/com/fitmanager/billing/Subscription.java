package com.fitmanager.billing;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Assinatura SaaS de uma academia vinculada a um plano e a um gateway externo (SAAS-06, SAAS-07). */
@Entity
@Table(name = "subscriptions")
public class Subscription {

    public static final int MAX_CANCELLATION_REASON_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "plan_id", nullable = false)
    private UUID planId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SubscriptionStatus status;

    @Column(name = "gateway_provider", nullable = false, length = 40)
    private String gatewayProvider;

    @Column(name = "external_subscription_id", length = 120)
    private String externalSubscriptionId;

    @Column(name = "checkout_url", length = 500)
    private String checkoutUrl;

    @Column(name = "amount_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountBrl;

    @Column(name = "current_period_start")
    private Instant currentPeriodStart;

    @Column(name = "current_period_end")
    private Instant currentPeriodEnd;

    @Column(name = "past_due_since")
    private Instant pastDueSince;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = MAX_CANCELLATION_REASON_LENGTH)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Subscription() {}

    private Subscription(
            UUID id,
            UUID academyId,
            UUID planId,
            String gatewayProvider,
            String externalSubscriptionId,
            String checkoutUrl,
            BigDecimal amountBrl,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.planId = planId;
        this.status = SubscriptionStatus.PENDING_PAYMENT;
        this.gatewayProvider = gatewayProvider;
        this.externalSubscriptionId = externalSubscriptionId;
        this.checkoutUrl = checkoutUrl;
        this.amountBrl = amountBrl;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Subscription createPending(
            UUID id,
            UUID academyId,
            UUID planId,
            String gatewayProvider,
            String externalSubscriptionId,
            String checkoutUrl,
            BigDecimal amountBrl,
            Instant now) {
        Objects.requireNonNull(id, "id não pode ser nulo.");
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(planId, "planId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (gatewayProvider == null || gatewayProvider.isBlank()) {
            throw new BusinessRuleException("Provedor de pagamento é obrigatório.");
        }
        BigDecimal scaled =
                Objects.requireNonNull(amountBrl, "amountBrl não pode ser nulo.")
                        .setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0) {
            throw new BusinessRuleException("Valor da assinatura não pode ser negativo.");
        }
        return new Subscription(
                id,
                academyId,
                planId,
                gatewayProvider.trim(),
                externalSubscriptionId,
                checkoutUrl,
                scaled,
                now);
    }

    public void activate(Instant periodStart, Instant periodEnd, Instant now) {
        Objects.requireNonNull(periodStart, "periodStart não pode ser nulo.");
        Objects.requireNonNull(periodEnd, "periodEnd não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (periodEnd.isBefore(periodStart)) {
            throw new BusinessRuleException("Fim do período não pode ser anterior ao início.");
        }
        if (this.status == SubscriptionStatus.CANCELLED
                || this.status == SubscriptionStatus.EXPIRED) {
            throw new BusinessRuleException(
                    "Assinatura encerrada não pode ser ativada diretamente.");
        }
        this.status = SubscriptionStatus.ACTIVE;
        this.currentPeriodStart = periodStart;
        this.currentPeriodEnd = periodEnd;
        this.pastDueSince = null;
        this.cancelledAt = null;
        this.cancellationReason = null;
        this.updatedAt = now;
    }

    /** Marca como inadimplente preservando {@code pastDueSince} original (idempotente para PAST_DUE). */
    public boolean markPastDue(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status == SubscriptionStatus.CANCELLED
                || this.status == SubscriptionStatus.EXPIRED) {
            throw new BusinessRuleException(
                    "Assinatura encerrada não pode ser marcada como inadimplente.");
        }
        if (this.status == SubscriptionStatus.PAST_DUE) {
            return false;
        }
        this.status = SubscriptionStatus.PAST_DUE;
        this.pastDueSince = now;
        this.updatedAt = now;
        return true;
    }

    public void cancel(Instant now) {
        cancel(now, null);
    }

    public boolean cancel(Instant now, String rawReason) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status == SubscriptionStatus.CANCELLED) {
            return false;
        }
        if (this.status == SubscriptionStatus.EXPIRED) {
            throw new BusinessRuleException("Assinatura expirada não pode ser cancelada.");
        }
        this.cancellationReason =
                DomainText.normalizeOptionalWithMaxLength(
                        rawReason,
                        MAX_CANCELLATION_REASON_LENGTH,
                        "Motivo do cancelamento deve ter no máximo 500 caracteres.");
        this.status = SubscriptionStatus.CANCELLED;
        this.pastDueSince = null;
        this.cancelledAt = now;
        this.updatedAt = now;
        return true;
    }

    public boolean expire(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.status == SubscriptionStatus.EXPIRED
                || this.status == SubscriptionStatus.CANCELLED) {
            return false;
        }
        this.status = SubscriptionStatus.EXPIRED;
        this.pastDueSince = null;
        this.cancelledAt = null;
        this.cancellationReason = null;
        this.updatedAt = now;
        return true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getPlanId() {
        return planId;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public String getGatewayProvider() {
        return gatewayProvider;
    }

    public String getExternalSubscriptionId() {
        return externalSubscriptionId;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public BigDecimal getAmountBrl() {
        return amountBrl;
    }

    public Instant getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public Instant getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public Instant getPastDueSince() {
        return pastDueSince;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Subscription other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "Subscription[id="
                + id
                + ", academyId="
                + academyId
                + ", planId="
                + planId
                + ", status="
                + status
                + "]";
    }
}
