package com.fitmanager.student;

import com.fitmanager.common.validation.DomainText;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Perfil cadastral privado de um aluno dentro de uma academia específica (ADR-0001). */
@Entity
@Table(name = "students")
public class Student {

    public static final int MAX_NAME_LENGTH = DomainText.MAX_NAME_LENGTH;
    public static final int MAX_EMAIL_LENGTH = DomainText.MAX_EMAIL_LENGTH;
    public static final int MAX_PHONE_LENGTH = DomainText.MAX_PHONE_LENGTH;
    public static final int MAX_TRAINING_GOAL_LENGTH = 200;
    public static final String EMAIL_REGEX = DomainText.EMAIL_REGEX;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "academy_id", nullable = false, updatable = false)
    private UUID academyId;

    @Column(name = "membership_id", nullable = false, updatable = false)
    private UUID membershipId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "name", nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    @Column(name = "email", nullable = false, length = MAX_EMAIL_LENGTH)
    private String email;

    @Column(name = "phone", length = MAX_PHONE_LENGTH)
    private String phone;

    @Column(name = "training_goal", length = MAX_TRAINING_GOAL_LENGTH)
    private String trainingGoal;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Student() {}

    private Student(
            UUID id,
            UUID academyId,
            UUID membershipId,
            UUID userId,
            String name,
            String email,
            String phone,
            Instant now) {
        this.id = id;
        this.academyId = academyId;
        this.membershipId = membershipId;
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Student register(
            UUID academyId,
            UUID membershipId,
            UUID userId,
            String name,
            String email,
            String phone,
            Instant now) {
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        Objects.requireNonNull(membershipId, "membershipId não pode ser nulo.");
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(now, "now não pode ser nulo.");
        return new Student(
                UUID.randomUUID(),
                academyId,
                membershipId,
                userId,
                normalizeName(name),
                normalizeEmail(email),
                normalizePhone(phone),
                now);
    }

    public void updateContactDetails(String name, String email, String phone, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalizedName = normalizeName(name);
        String normalizedEmail = normalizeEmail(email);
        String normalizedPhone = normalizePhone(phone);
        this.name = normalizedName;
        this.email = normalizedEmail;
        this.phone = normalizedPhone;
        this.updatedAt = now;
    }

    public void updateRegistrationDetails(String name, String phone, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        String normalizedName = normalizeName(name);
        String normalizedPhone = normalizePhone(phone);
        this.name = normalizedName;
        this.phone = normalizedPhone;
        this.updatedAt = now;
    }

    public void updateTrainingGoal(String trainingGoal, Instant now) {
        Objects.requireNonNull(now, "now não pode ser nulo.");
        this.trainingGoal = normalizeTrainingGoal(trainingGoal);
        this.updatedAt = now;
    }

    public static String normalizeName(String rawName) {
        return DomainText.requireNonBlankWithMaxLength(
                rawName,
                MAX_NAME_LENGTH,
                "Nome do aluno é obrigatório.",
                "Nome do aluno deve ter no máximo 120 caracteres.");
    }

    public static String normalizeEmail(String rawEmail) {
        return DomainText.normalizeRequiredEmail(
                rawEmail,
                "E-mail do aluno é obrigatório.",
                "E-mail do aluno deve ter no máximo 254 caracteres.",
                "E-mail do aluno deve ser válido.");
    }

    public static String normalizePhone(String rawPhone) {
        return DomainText.normalizeOptionalWithMaxLength(
                rawPhone, MAX_PHONE_LENGTH, "Telefone do aluno deve ter no máximo 30 caracteres.");
    }

    public static String normalizeTrainingGoal(String rawTrainingGoal) {
        return DomainText.normalizeOptionalWithMaxLength(
                rawTrainingGoal,
                MAX_TRAINING_GOAL_LENGTH,
                "Objetivo de treino deve ter no máximo 200 caracteres.");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAcademyId() {
        return academyId;
    }

    public UUID getMembershipId() {
        return membershipId;
    }

    public UUID getUserId() {
        return userId;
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

    public String getTrainingGoal() {
        return trainingGoal;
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
        if (!(o instanceof Student other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.getId());
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
