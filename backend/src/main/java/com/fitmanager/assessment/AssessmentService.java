package com.fitmanager.assessment;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de registro biométrico inicial, consulta individual e atualização de peso/altura/%
 * de gordura de Avaliações Físicas no escopo privado da academia (AVA-02, ADR-0001).
 */
@Service
@Transactional
public class AssessmentService {

    private final AssessmentRepository assessmentRepository;
    private final StudentRepository studentRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public AssessmentService(
            AssessmentRepository assessmentRepository,
            StudentRepository studentRepository,
            UserAcademyMembershipRepository membershipRepository,
            Clock clock) {
        this.assessmentRepository =
                Objects.requireNonNull(
                        assessmentRepository, "assessmentRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.membershipRepository =
                Objects.requireNonNull(
                        membershipRepository, "membershipRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public AssessmentResponse create(
            AcademyScope scope,
            UUID actorUserId,
            UUID studentId,
            CreateAssessmentCommand command) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        AssessmentAccessSupport.validateEligibleStudentMembership(
                studentRepository, membershipRepository, scope.academyId(), studentId, "registrar");

        Instant now = clock.instant();
        LocalDate assessedOn =
                command.assessedOn() != null
                        ? command.assessedOn()
                        : LocalDate.ofInstant(now, ZoneOffset.UTC);

        Assessment assessment =
                Assessment.create(
                        scope.academyId(),
                        studentId,
                        actorUserId,
                        assessedOn,
                        command.weightKg(),
                        command.heightCm(),
                        command.bodyFatPercent(),
                        BodyMeasurements.empty(),
                        null,
                        now);
        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }

    @Transactional(readOnly = true)
    public AssessmentResponse getById(AcademyScope scope, UUID assessmentId) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(assessmentId, "assessmentId não pode ser nulo.");
        return AssessmentResponse.from(
                AssessmentAccessSupport.findAssessmentInAcademy(
                        assessmentRepository, assessmentId, scope.academyId()));
    }

    public AssessmentResponse updateBiometrics(
            AcademyScope scope, UUID assessmentId, UpdateAssessmentBiometricsCommand command) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(assessmentId, "assessmentId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");

        Assessment assessment =
                assessmentRepository
                        .findByIdAndAcademyIdForUpdate(assessmentId, scope.academyId())
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                AssessmentAccessSupport
                                                        .ASSESSMENT_NOT_FOUND_MESSAGE));
        AssessmentAccessSupport.validateEligibleStudentMembership(
                studentRepository,
                membershipRepository,
                scope.academyId(),
                assessment.getStudentId(),
                "alterar");

        assessment.updateBiometrics(
                command.weightKg(), command.heightCm(), command.bodyFatPercent(), clock.instant());
        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }
}
