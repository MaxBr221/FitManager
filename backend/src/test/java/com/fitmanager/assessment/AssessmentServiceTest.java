package com.fitmanager.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.TestPasswordHashes;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssessmentServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-23T22:00:00Z");
    private static final Instant UPDATED_NOW = Instant.parse("2026-12-23T23:00:00Z");

    private AssessmentRepository assessmentRepository;
    private StudentRepository studentRepository;
    private UserAcademyMembershipRepository membershipRepository;
    private Clock clock;
    private AssessmentService assessmentService;

    private Academy academy;
    private AcademyScope professionalScope;
    private User authorUser;
    private User studentUser;
    private UserAcademyMembership studentMembership;
    private Student student;

    @BeforeEach
    void setUp() {
        assessmentRepository = mock(AssessmentRepository.class);
        studentRepository = mock(StudentRepository.class);
        membershipRepository = mock(UserAcademyMembershipRepository.class);
        clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        assessmentService =
                new AssessmentService(
                        assessmentRepository, studentRepository, membershipRepository, clock);

        academy = Academy.create("Academia Alfa");
        professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        authorUser =
                User.createActive(
                        "Prof", "prof@fitmanager.com", TestPasswordHashes.VALID_BCRYPT_HASH, false);
        studentUser =
                User.createActive(
                        "Aluno",
                        "aluno@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        studentMembership =
                UserAcademyMembership.grant(studentUser, academy, MembershipRole.STUDENT);
        student =
                Student.register(
                        academy.getId(),
                        studentMembership.getId(),
                        studentUser.getId(),
                        "Aluno",
                        "aluno@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(3600));

        when(assessmentRepository.saveAndFlush(any(Assessment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createUsesCurrentUtcDateWhenAssessedOnIsOmittedAndPersistsOptionalBiometrics() {
        when(studentRepository.findByIdAndAcademyId(student.getId(), academy.getId()))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        student.getMembershipId(), academy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));

        AssessmentResponse created =
                assessmentService.create(
                        professionalScope,
                        authorUser.getId(),
                        student.getId(),
                        new CreateAssessmentCommand(
                                null,
                                new BigDecimal("78.5"),
                                new BigDecimal("176"),
                                new BigDecimal("15.2")));

        assertThat(created.id()).isNotNull();
        assertThat(created.studentId()).isEqualTo(student.getId());
        assertThat(created.authorUserId()).isEqualTo(authorUser.getId());
        assertThat(created.assessedOn()).isEqualTo(LocalDate.of(2026, 12, 23));
        assertThat(created.weightKg()).isEqualByComparingTo("78.50");
        assertThat(created.heightCm()).isEqualByComparingTo("176.00");
        assertThat(created.bodyFatPercent()).isEqualByComparingTo("15.20");
        assertThat(created.measurements()).isEqualTo(BodyMeasurementsResponse.from(BodyMeasurements.empty()));
        assertThat(created.observations()).isNull();
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void createAllowsMinimalAssessmentWithNoWeightOrHeightAndRespectsExplicitAssessedOn() {
        when(studentRepository.findByIdAndAcademyId(student.getId(), academy.getId()))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        student.getMembershipId(), academy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));

        LocalDate explicitDate = LocalDate.of(2026, 12, 10);
        AssessmentResponse created =
                assessmentService.create(
                        professionalScope,
                        authorUser.getId(),
                        student.getId(),
                        new CreateAssessmentCommand(explicitDate, null, null, null));

        assertThat(created.assessedOn()).isEqualTo(explicitDate);
        assertThat(created.weightKg()).isNull();
        assertThat(created.heightCm()).isNull();
        assertThat(created.bodyFatPercent()).isNull();
    }

    @Test
    void rejectsNonProfessionalScopeAndCrossAcademyResourcesWith404() {
        AcademyScope studentScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.STUDENT));
        assertThatThrownBy(
                        () ->
                                assessmentService.create(
                                        studentScope,
                                        authorUser.getId(),
                                        student.getId(),
                                        new CreateAssessmentCommand(null, null, null, null)))
                .isInstanceOf(ForbiddenException.class);

        UUID unknownStudentId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(unknownStudentId, academy.getId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                assessmentService.create(
                                        professionalScope,
                                        authorUser.getId(),
                                        unknownStudentId,
                                        new CreateAssessmentCommand(null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        UUID unknownAssessmentId = UUID.randomUUID();
        when(assessmentRepository.findByIdAndAcademyId(unknownAssessmentId, academy.getId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> assessmentService.getById(professionalScope, unknownAssessmentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Avaliação física não encontrada.");
    }

    @Test
    void blocksCreateAndUpdateForInactiveMembershipInactiveUserAndInactiveAcademy() {
        when(studentRepository.findByIdAndAcademyId(student.getId(), academy.getId()))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        student.getMembershipId(), academy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));

        studentMembership.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                assessmentService.create(
                                        professionalScope,
                                        authorUser.getId(),
                                        student.getId(),
                                        new CreateAssessmentCommand(
                                                null, new BigDecimal("70"), null, null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(assessmentRepository, never()).saveAndFlush(any());

        studentMembership.reactivate(FIXED_NOW);
        studentUser.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                assessmentService.create(
                                        professionalScope,
                                        authorUser.getId(),
                                        student.getId(),
                                        new CreateAssessmentCommand(
                                                null, new BigDecimal("70"), null, null)))
                .isInstanceOf(BusinessRuleException.class);

        studentUser.reactivate(FIXED_NOW);
        academy.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                assessmentService.create(
                                        professionalScope,
                                        authorUser.getId(),
                                        student.getId(),
                                        new CreateAssessmentCommand(
                                                null, new BigDecimal("70"), null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateBiometricsUpdatesAndClearsFieldsWhileGetByIdPreservesHistoricalRead() {
        Assessment existing =
                Assessment.create(
                        academy.getId(),
                        student.getId(),
                        authorUser.getId(),
                        LocalDate.of(2026, 12, 23),
                        new BigDecimal("80.00"),
                        new BigDecimal("180.00"),
                        new BigDecimal("16.00"),
                        BodyMeasurements.empty(),
                        null,
                        FIXED_NOW);

        when(assessmentRepository.findByIdAndAcademyIdForUpdate(existing.getId(), academy.getId()))
                .thenReturn(Optional.of(existing));
        when(assessmentRepository.findByIdAndAcademyId(existing.getId(), academy.getId()))
                .thenReturn(Optional.of(existing));
        when(studentRepository.findByIdAndAcademyId(student.getId(), academy.getId()))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        student.getMembershipId(), academy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(studentMembership));

        AssessmentService laterService =
                new AssessmentService(
                        assessmentRepository,
                        studentRepository,
                        membershipRepository,
                        Clock.fixed(UPDATED_NOW, ZoneOffset.UTC));

        AssessmentResponse updated =
                laterService.updateBiometrics(
                        professionalScope,
                        existing.getId(),
                        new UpdateAssessmentBiometricsCommand(
                                new BigDecimal("79.2"), null, new BigDecimal("14.5")));

        assertThat(updated.weightKg()).isEqualByComparingTo("79.20");
        assertThat(updated.heightCm()).isNull();
        assertThat(updated.bodyFatPercent()).isEqualByComparingTo("14.50");
        assertThat(updated.updatedAt()).isEqualTo(UPDATED_NOW);

        // Leitura histórica continua permitida mesmo após desativação do vínculo do aluno
        studentMembership.deactivate(UPDATED_NOW);
        AssessmentResponse readAfterDeactivation =
                laterService.getById(professionalScope, existing.getId());
        assertThat(readAfterDeactivation.id()).isEqualTo(existing.getId());

        // Atualização biométrica é bloqueada com vínculo inativo, usuário inativo e academia inativa
        UpdateAssessmentBiometricsCommand patchCommand =
                new UpdateAssessmentBiometricsCommand(new BigDecimal("78.00"), null, null);
        assertThatThrownBy(
                        () ->
                                laterService.updateBiometrics(
                                        professionalScope, existing.getId(), patchCommand))
                .isInstanceOf(BusinessRuleException.class);

        studentMembership.reactivate(UPDATED_NOW);
        studentUser.deactivate(UPDATED_NOW);
        assertThatThrownBy(
                        () ->
                                laterService.updateBiometrics(
                                        professionalScope, existing.getId(), patchCommand))
                .isInstanceOf(BusinessRuleException.class);

        studentUser.reactivate(UPDATED_NOW);
        academy.deactivate(UPDATED_NOW);
        assertThatThrownBy(
                        () ->
                                laterService.updateBiometrics(
                                        professionalScope, existing.getId(), patchCommand))
                .isInstanceOf(BusinessRuleException.class);

        UUID foreignId = UUID.randomUUID();
        when(assessmentRepository.findByIdAndAcademyIdForUpdate(foreignId, academy.getId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                laterService.updateBiometrics(
                                        professionalScope, foreignId, patchCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Avaliação física não encontrada.");
    }

    @Test
    void dtosMaskSensitiveBiometricsInToString() {
        CreateAssessmentRequest createReq =
                new CreateAssessmentRequest(
                        LocalDate.of(2026, 12, 23),
                        new BigDecimal("77.25"),
                        new BigDecimal("175.50"),
                        new BigDecimal("18.90"));
        UpdateAssessmentBiometricsRequest updateReq =
                new UpdateAssessmentBiometricsRequest(
                        new BigDecimal("76.00"),
                        new BigDecimal("175.50"),
                        new BigDecimal("17.40"));
        Assessment assessment =
                Assessment.create(
                        academy.getId(),
                        student.getId(),
                        authorUser.getId(),
                        LocalDate.of(2026, 12, 23),
                        new BigDecimal("77.25"),
                        new BigDecimal("175.50"),
                        new BigDecimal("18.90"),
                        BodyMeasurements.builder().waistCm(new BigDecimal("84.00")).build(),
                        "Nota sensível",
                        FIXED_NOW);
        AssessmentResponse response = AssessmentResponse.from(assessment);

        assertThat(createReq.toString())
                .doesNotContain("77.25")
                .doesNotContain("175.50")
                .doesNotContain("18.90");
        assertThat(createReq.toCommand().toString())
                .doesNotContain("77.25")
                .doesNotContain("175.50")
                .doesNotContain("18.90");
        assertThat(updateReq.toString())
                .doesNotContain("76.00")
                .doesNotContain("175.50")
                .doesNotContain("17.40");
        assertThat(updateReq.toCommand().toString())
                .doesNotContain("76.00")
                .doesNotContain("175.50")
                .doesNotContain("17.40");
        assertThat(response.toString())
                .doesNotContain("77.25")
                .doesNotContain("175.50")
                .doesNotContain("18.90")
                .doesNotContain("84.00")
                .doesNotContain("Nota sensível")
                .doesNotContain(authorUser.getId().toString());
        assertThat(response.measurements().toString()).doesNotContain("84.00");
    }
}
