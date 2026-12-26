package com.fitmanager.academy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Plano comercial global da plataforma SaaS com limites operacionais determinísticos (SAAS-05).
 * Valores {@code null} nos limites significam capacidade ilimitada.
 */
@Entity
@Table(name = "plans")
public class Plan {

    public static final int MAX_CODE_LENGTH = 40;
    public static final int MAX_NAME_LENGTH = DomainText.MAX_NAME_LENGTH;
    public static final int MAX_DESCRIPTION_LENGTH = 500;
    public static final BigDecimal MAX_MONTHLY_PRICE_BRL = new BigDecimal("99999999.99");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = MAX_CODE_LENGTH)
    private String code;

    @Column(name = "name", nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Column(name = "description", length = MAX_DESCRIPTION_LENGTH)
    private String description;

    @Column(name = "monthly_price_brl", nullable = false, precision = 10, scale = 2)
    private BigDecimal monthlyPriceBrl;

    @Column(name = "max_active_students")
    private Integer maxActiveStudents;

    @Column(name = "max_active_professionals")
    private Integer maxActiveProfessionals;

    @Column(name = "max_custom_exercises")
    private Integer maxCustomExercises;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Plan() {}

    private Plan(
            UUID id,
            String code,
            String name,
            String description,
            BigDecimal monthlyPriceBrl,
            Integer maxActiveStudents,
            Integer maxActiveProfessionals,
            Integer maxCustomExercises,
            boolean active,
            Instant now) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.monthlyPriceBrl = monthlyPriceBrl;
        this.maxActiveStudents = maxActiveStudents;
        this.maxActiveProfessionals = maxActiveProfessionals;
        this.maxCustomExercises = maxCustomExercises;
        this.active = active;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Plan create(
            String code,
            String name,
            String description,
            BigDecimal monthlyPriceBrl,
            Integer maxActiveStudents,
            Integer maxActiveProfessionals,
            Integer maxCustomExercises,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new Plan(
                UUID.randomUUID(),
                normalizeCode(code),
                normalizeName(name),
                normalizeDescription(description),
                normalizePrice(monthlyPriceBrl),
                normalizeOptionalLimit(maxActiveStudents, "Limite de alunos ativos"),
                normalizeOptionalLimit(maxActiveProfessionals, "Limite de profissionais ativos"),
                normalizeOptionalLimit(maxCustomExercises, "Limite de exercícios personalizados"),
                true,
                now);
    }

    public void updateDetails(
            String code,
            String name,
            String description,
            BigDecimal monthlyPriceBrl,
            Integer maxActiveStudents,
            Integer maxActiveProfessionals,
            Integer maxCustomExercises,
            Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalizedCode = normalizeCode(code);
        String normalizedName = normalizeName(name);
        String normalizedDescription = normalizeDescription(description);
        BigDecimal normalizedPrice = normalizePrice(monthlyPriceBrl);
        Integer normalizedStudents =
                normalizeOptionalLimit(maxActiveStudents, "Limite de alunos ativos");
        Integer normalizedProfessionals =
                normalizeOptionalLimit(maxActiveProfessionals, "Limite de profissionais ativos");
        Integer normalizedExercises =
                normalizeOptionalLimit(maxCustomExercises, "Limite de exercícios personalizados");

        this.code = normalizedCode;
        this.name = normalizedName;
        this.description = normalizedDescription;
        this.monthlyPriceBrl = normalizedPrice;
        this.maxActiveStudents = normalizedStudents;
        this.maxActiveProfessionals = normalizedProfessionals;
        this.maxCustomExercises = normalizedExercises;
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (this.active) {
            this.active = false;
            this.updatedAt = now;
        }
    }

    public void reactivate(Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        if (!this.active) {
            this.active = true;
            this.updatedAt = now;
        }
    }

    public static String normalizeCode(String rawCode) {
        String normalized =
                DomainText.requireNonBlankWithMaxLength(
                        rawCode,
                        MAX_CODE_LENGTH,
                        "Código do plano é obrigatório.",
                        "Código do plano deve ter no máximo 40 caracteres.");
        String upper = normalized.toUpperCase(Locale.ROOT);
        if (!upper.matches("^[A-Z0-9][A-Z0-9_-]*$")) {
            throw new BusinessRuleException(
                    "Código do plano deve conter apenas letras maiúsculas, números, '_' ou '-'.");
        }
        return upper;
    }

    private static String normalizeName(String rawName) {
        return DomainText.requireNonBlankWithMaxLength(
                rawName,
                MAX_NAME_LENGTH,
                "Nome do plano é obrigatório.",
                "Nome do plano deve ter no máximo 120 caracteres.");
    }

    private static String normalizeDescription(String rawDescription) {
        return DomainText.normalizeOptionalWithMaxLength(
                rawDescription,
                MAX_DESCRIPTION_LENGTH,
                "Descrição do plano deve ter no máximo 500 caracteres.");
    }

    public static BigDecimal normalizePrice(BigDecimal rawPrice) {
        if (rawPrice == null) {
            throw new BusinessRuleException("Valor mensal do plano é obrigatório.");
        }
        BigDecimal scaled = rawPrice.setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0) {
            throw new BusinessRuleException("Valor mensal do plano não pode ser negativo.");
        }
        if (scaled.compareTo(MAX_MONTHLY_PRICE_BRL) > 0) {
            throw new BusinessRuleException("Valor mensal do plano excede o máximo permitido.");
        }
        return scaled;
    }

    private static Integer normalizeOptionalLimit(Integer value, String label) {
        if (value == null) {
            return null;
        }
        if (value < 0) {
            throw new BusinessRuleException(label + " não pode ser negativo.");
        }
        return value;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getMonthlyPriceBrl() {
        return monthlyPriceBrl;
    }

    public Integer getMaxActiveStudents() {
        return maxActiveStudents;
    }

    public Integer getMaxActiveProfessionals() {
        return maxActiveProfessionals;
    }

    public Integer getMaxCustomExercises() {
        return maxCustomExercises;
    }

    public boolean isActive() {
        return active;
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
        if (!(o instanceof Plan other)) {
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
        return "Plan[id=" + id + ", code=" + code + ", active=" + active + "]";
    }
}
