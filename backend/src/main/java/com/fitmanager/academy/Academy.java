package com.fitmanager.academy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Entidade organizacional da academia no FitManager (identidade, contato e estado ativo). */
@Entity
@Table(name = "academies")
public class Academy {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_EMAIL_LENGTH = 254;
    public static final int MAX_PHONE_LENGTH = 30;
    public static final int MAX_ADDRESS_LENGTH = 255;

    public static final String EMAIL_REGEX = "^[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+$";

    private static final Pattern SIMPLE_EMAIL_PATTERN = Pattern.compile(EMAIL_REGEX);

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Column(name = "email", length = MAX_EMAIL_LENGTH)
    private String email;

    @Column(name = "phone", length = MAX_PHONE_LENGTH)
    private String phone;

    @Column(name = "address", length = MAX_ADDRESS_LENGTH)
    private String address;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Academy() {}

    private Academy(
            UUID id,
            String name,
            String email,
            String phone,
            String address,
            boolean active,
            Instant now) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.active = active;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Academy create(String name) {
        return create(name, null, null, null, Instant.now());
    }

    public static Academy create(
            String name, String email, String phone, String address, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new Academy(
                UUID.randomUUID(),
                normalizeName(name),
                normalizeEmail(email),
                normalizePhone(phone),
                normalizeAddress(address),
                true,
                now);
    }

    public void updateDetails(
            String name, String email, String phone, String address, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.name = normalizeName(name);
        this.email = normalizeEmail(email);
        this.phone = normalizePhone(phone);
        this.address = normalizeAddress(address);
        this.updatedAt = now;
    }

    public void deactivate() {
        deactivate(Instant.now());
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

    private static String normalizeName(String rawName) {
        return DomainText.requireNonBlankWithMaxLength(
                rawName,
                MAX_NAME_LENGTH,
                "Nome da academia é obrigatório.",
                "Nome da academia deve ter no máximo 120 caracteres.");
    }

    private static String normalizeEmail(String rawEmail) {
        String normalized =
                DomainText.normalizeOptionalWithMaxLength(
                        rawEmail,
                        MAX_EMAIL_LENGTH,
                        "E-mail da academia deve ter no máximo 254 caracteres.");
        if (normalized == null) {
            return null;
        }
        String lowerCased = normalized.toLowerCase(Locale.ROOT);
        if (!SIMPLE_EMAIL_PATTERN.matcher(lowerCased).matches()) {
            throw new BusinessRuleException("E-mail da academia deve ser válido.");
        }
        return lowerCased;
    }

    private static String normalizePhone(String rawPhone) {
        return DomainText.normalizeOptionalWithMaxLength(
                rawPhone,
                MAX_PHONE_LENGTH,
                "Telefone da academia deve ter no máximo 30 caracteres.");
    }

    private static String normalizeAddress(String rawAddress) {
        return DomainText.normalizeOptionalWithMaxLength(
                rawAddress,
                MAX_ADDRESS_LENGTH,
                "Endereço da academia deve ter no máximo 255 caracteres.");
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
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
        if (!(o instanceof Academy other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
