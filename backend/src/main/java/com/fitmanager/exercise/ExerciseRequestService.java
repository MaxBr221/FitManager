package com.fitmanager.exercise;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.notification.NotificationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquestra criação pelo aluno e análise (aprovação/recusa) pelo profissional de solicitações de
 * inclusão ou substituição de exercício, sem alterar fichas automaticamente (EXE-09).
 */
@Service
@Transactional
public class ExerciseRequestService {

    public static final int MAX_PENDING_PER_STUDENT = 20;
    public static final int MAX_LIST_SIZE = 100;

    private final ExerciseRequestRepository requestRepository;
    private final ExerciseRepository exerciseRepository;
    private final StudentRepository studentRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public ExerciseRequestService(
            ExerciseRequestRepository requestRepository,
            ExerciseRepository exerciseRepository,
            StudentRepository studentRepository,
            NotificationService notificationService,
            Clock clock) {
        this.requestRepository =
                Objects.requireNonNull(requestRepository, "requestRepository não pode ser nulo.");
        this.exerciseRepository =
                Objects.requireNonNull(exerciseRepository, "exerciseRepository não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.notificationService =
                Objects.requireNonNull(
                        notificationService, "notificationService não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public ExerciseRequestResponse createOwn(
            UUID userId, AcademyScope scope, CreateExerciseRequestBody body) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(body, "body não pode ser nulo.");
        requireRole(scope, MembershipRole.STUDENT, "Apenas alunos podem enviar solicitações.");

        Student student = resolveOwnStudentForUpdate(userId, scope.academyId());
        long pendingCount =
                requestRepository.countByAcademyIdAndStudentIdAndStatus(
                        scope.academyId(), student.getId(), ExerciseRequestStatus.PENDING);
        if (pendingCount >= MAX_PENDING_PER_STUDENT) {
            throw new BusinessRuleException(
                    "Limite de "
                            + MAX_PENDING_PER_STUDENT
                            + " solicitações pendentes atingido. Aguarde a análise do"
                            + " profissional.");
        }

        if (body.currentExerciseId() != null) {
            exerciseRepository
                    .findReadableById(body.currentExerciseId(), scope.academyId())
                    .orElseThrow(
                            () ->
                                    new ResourceNotFoundException(
                                            "Exercício de referência não encontrado."));
        }

        ExerciseRequest request =
                ExerciseRequest.create(
                        scope.academyId(),
                        student.getId(),
                        body.currentExerciseId(),
                        body.requestType(),
                        body.requestedExerciseName(),
                        body.reason(),
                        Instant.now(clock));
        return ExerciseRequestResponse.from(requestRepository.saveAndFlush(request));
    }

    @Transactional(readOnly = true)
    public List<ExerciseRequestResponse> listOwn(
            UUID userId, AcademyScope scope, ExerciseRequestStatus status) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireRole(
                scope, MembershipRole.STUDENT, "Apenas alunos podem listar suas solicitações.");

        Student student = resolveOwnStudent(userId, scope.academyId());
        Pageable limit = PageRequest.of(0, MAX_LIST_SIZE);
        List<ExerciseRequest> items =
                status == null
                        ? requestRepository.findAllByAcademyIdAndStudentIdOrderByCreatedAtDescIdDesc(
                                scope.academyId(), student.getId(), limit)
                        : requestRepository
                                .findAllByAcademyIdAndStudentIdAndStatusOrderByCreatedAtDescIdDesc(
                                        scope.academyId(), student.getId(), status, limit);
        return items.stream().map(ExerciseRequestResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ExerciseRequestResponse> listForAcademy(
            AcademyScope scope, ExerciseRequestStatus status) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        requireRole(
                scope,
                MembershipRole.PROFESSIONAL,
                "Apenas profissionais da academia podem consultar solicitações.");

        Pageable limit = PageRequest.of(0, MAX_LIST_SIZE);
        List<ExerciseRequest> items =
                status == null
                        ? requestRepository.findAllByAcademyIdOrderByCreatedAtDescIdDesc(
                                scope.academyId(), limit)
                        : requestRepository.findAllByAcademyIdAndStatusOrderByCreatedAtDescIdDesc(
                                scope.academyId(), status, limit);
        return items.stream().map(ExerciseRequestResponse::from).toList();
    }

    public ExerciseRequestResponse review(
            AcademyScope scope,
            UUID reviewerUserId,
            UUID requestId,
            ReviewExerciseRequestBody body) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(reviewerUserId, "reviewerUserId não pode ser nulo.");
        Objects.requireNonNull(requestId, "requestId não pode ser nulo.");
        Objects.requireNonNull(body, "body não pode ser nulo.");
        requireRole(
                scope,
                MembershipRole.PROFESSIONAL,
                "Apenas profissionais da academia podem analisar solicitações.");

        ExerciseRequest request =
                requestRepository
                        .findByIdAndAcademyIdForUpdate(requestId, scope.academyId())
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Solicitação não encontrada."));
        Instant now = Instant.now(clock);
        request.review(body.decision(), reviewerUserId, body.note(), now);
        ExerciseRequest saved = requestRepository.saveAndFlush(request);

        Student student =
                studentRepository
                        .findByIdAndAcademyId(saved.getStudentId(), scope.academyId())
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Aluno vinculado à solicitação não encontrado."));
        notificationService.notifyExerciseRequestReviewed(
                scope.academyId(),
                student.getUserId(),
                saved.getId(),
                saved.getRequestedExerciseName(),
                saved.getStatus() == ExerciseRequestStatus.APPROVED,
                now);
        return ExerciseRequestResponse.from(saved);
    }

    private Student resolveOwnStudent(UUID userId, UUID academyId) {
        return studentRepository
                .findByUserIdAndAcademyId(userId, academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    private Student resolveOwnStudentForUpdate(UUID userId, UUID academyId) {
        Student student = resolveOwnStudent(userId, academyId);
        return studentRepository
                .findByIdAndAcademyIdForUpdate(student.getId(), academyId)
                .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
    }

    private static void requireRole(
            AcademyScope scope, MembershipRole role, String forbiddenMessage) {
        if (!scope.hasRole(role)) {
            throw new ForbiddenException(forbiddenMessage);
        }
    }
}
