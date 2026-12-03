package com.fitmanager.academy;

import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Representação mínima da academia para integridade referencial de vínculos e isolamento.
 *
 * <p>O cadastro completo e os campos operacionais pertencem ao item ACA-01.
 */
@Entity
@Table(name = "academies")
public class Academy {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Academy() {}

    private Academy(UUID id, String name, boolean active, Instant now) {
        this.id = id;
        this.name = name;
        this.active = active;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Academy create(String name) {
        String normalizedName =
                DomainText.requireNonBlankWithMaxLength(
                        name,
                        120,
                        "Nome da academia é obrigatório.",
                        "Nome da academia deve ter no máximo 120 caracteres.");
        return new Academy(UUID.randomUUID(), normalizedName, true, Instant.now());
    }

    public void deactivate() {
        if (this.active) {
            this.active = false;
            this.updatedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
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
