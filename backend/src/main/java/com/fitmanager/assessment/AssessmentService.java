package com.fitmanager.assessment;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de criação, consulta individual, histórico paginado, comparação determinística e
 * atualização de biometria, medidas e observações de Avaliações Físicas (AVA-02 a AVA-05,
 * ADR-0001).
 */
@Service
@Transactional
public class AssessmentService {

    static final int MAX_COMPARISON_SERIES_POINTS = 100;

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
                        command.measurements(),
                        command.observations(),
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

    @Transactional(readOnly = true)
    public AssessmentPageResponse listByStudent(
            AcademyScope scope, UUID studentId, AssessmentHistoryQuery query) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");
        // Permite leitura histórica mesmo após desativação do vínculo do aluno.
        AssessmentAccessSupport.findStudentInAcademy(
                studentRepository, studentId, scope.academyId());
        return AssessmentPageResponse.from(
                assessmentRepository
                        .findPageByStudentAndAcademy(studentId, scope.academyId(), query)
                        .map(AssessmentResponse::from));
    }

    @Transactional(readOnly = true)
    public StudentAssessmentPageResponse listOwn(
            AcademyScope scope, UUID actorUserId, AssessmentHistoryQuery query) {
        AssessmentAccessSupport.requireStudentScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(query, "query não pode ser nulo.");
        Student student =
                AssessmentAccessSupport.validateOwnStudentEligibility(
                        studentRepository, membershipRepository, scope.academyId(), actorUserId);
        return StudentAssessmentPageResponse.from(
                assessmentRepository
                        .findPageByStudentAndAcademy(student.getId(), scope.academyId(), query)
                        .map(StudentAssessmentResponse::from));
    }

    @Transactional(readOnly = true)
    public AssessmentComparisonResponse compareByStudent(
            AcademyScope scope,
            UUID studentId,
            LocalDate from,
            LocalDate to,
            UUID baseId,
            UUID targetId) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssessmentAccessSupport.findStudentInAcademy(
                studentRepository, studentId, scope.academyId());
        return compareInternal(studentId, scope.academyId(), from, to, baseId, targetId);
    }

    @Transactional(readOnly = true)
    public AssessmentComparisonResponse compareOwn(
            AcademyScope scope,
            UUID actorUserId,
            LocalDate from,
            LocalDate to,
            UUID baseId,
            UUID targetId) {
        AssessmentAccessSupport.requireStudentScope(scope);
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Student student =
                AssessmentAccessSupport.validateOwnStudentEligibility(
                        studentRepository, membershipRepository, scope.academyId(), actorUserId);
        return compareInternal(student.getId(), scope.academyId(), from, to, baseId, targetId);
    }

    private AssessmentComparisonResponse compareInternal(
            UUID studentId,
            UUID academyId,
            LocalDate from,
            LocalDate to,
            UUID baseId,
            UUID targetId) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException(
                    "A data inicial não pode ser posterior à data final.");
        }
        if ((baseId == null) != (targetId == null)) {
            throw new BusinessRuleException(
                    "Informe ambos os identificadores 'baseId' e 'targetId' ou nenhum deles.");
        }

        List<Assessment> series =
                assessmentRepository.findRecentChronologicalByStudentAndAcademy(
                        studentId, academyId, from, to, MAX_COMPARISON_SERIES_POINTS);

        Assessment base;
        Assessment target;
        if (baseId != null) {
            base = findAssessmentForStudent(baseId, studentId, academyId);
            target = findAssessmentForStudent(targetId, studentId, academyId);
        } else if (series.size() >= 2) {
            base = series.getFirst();
            target = series.getLast();
        } else {
            base = null;
            target = series.isEmpty() ? null : series.getLast();
        }
        return AssessmentComparisonCalculator.compare(series, base, target);
    }

    private Assessment findAssessmentForStudent(UUID assessmentId, UUID studentId, UUID academyId) {
        return assessmentRepository
                .findByIdAndStudentIdAndAcademyId(assessmentId, studentId, academyId)
                .orElseThrow(
                        () ->
                                new ResourceNotFoundException(
                                        AssessmentAccessSupport.ASSESSMENT_NOT_FOUND_MESSAGE));
    }

    public AssessmentResponse updateBiometrics(
            AcademyScope scope, UUID assessmentId, UpdateAssessmentBiometricsCommand command) {
        Objects.requireNonNull(command, "command não pode ser nulo.");
        Assessment assessment = findEditableAssessmentForUpdate(scope, assessmentId);
        assessment.updateBiometrics(
                command.weightKg(), command.heightCm(), command.bodyFatPercent(), clock.instant());
        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }

    public AssessmentResponse updateMeasurements(
            AcademyScope scope, UUID assessmentId, BodyMeasurements measurements) {
        Assessment assessment = findEditableAssessmentForUpdate(scope, assessmentId);
        assessment.updateMeasurements(measurements, clock.instant());
        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }

    public AssessmentResponse updateObservations(
            AcademyScope scope, UUID assessmentId, String observations) {
        Assessment assessment = findEditableAssessmentForUpdate(scope, assessmentId);
        assessment.updateObservations(observations, clock.instant());
        return AssessmentResponse.from(assessmentRepository.saveAndFlush(assessment));
    }

    private Assessment findEditableAssessmentForUpdate(AcademyScope scope, UUID assessmentId) {
        AssessmentAccessSupport.requireProfessionalScope(scope);
        Objects.requireNonNull(assessmentId, "assessmentId não pode ser nulo.");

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
        return assessment;
    }
}
