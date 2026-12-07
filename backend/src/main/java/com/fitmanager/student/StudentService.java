package com.fitmanager.student;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.AccessProvisioningService;
import com.fitmanager.identity.ProvisionAcademyAccessCommand;
import com.fitmanager.identity.ProvisionAccessResult;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Caso de uso para cadastro de alunos dentro do escopo autenticado de uma academia (ALU-01). */
@Service
@Transactional
public class StudentService {

    private final AccessProvisioningService accessProvisioningService;
    private final StudentRepository studentRepository;
    private final Clock clock;

    public StudentService(
            AccessProvisioningService accessProvisioningService,
            StudentRepository studentRepository,
            Clock clock) {
        this.accessProvisioningService = accessProvisioningService;
        this.studentRepository = studentRepository;
        this.clock = clock;
    }

    public StudentRegistrationResponse register(
            AcademyScope scope, UUID actorUserId, RegisterStudentCommand command) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(actorUserId, "actorUserId não pode ser nulo.");
        Objects.requireNonNull(command, "command não pode ser nulo.");
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem cadastrar alunos.");
        }

        ProvisionAccessResult provisioning =
                accessProvisioningService.provisionInAcademy(
                        scope,
                        actorUserId,
                        new ProvisionAcademyAccessCommand(
                                command.name(), command.email(), MembershipRole.STUDENT));

        Instant now = Instant.now(clock);
        Student student =
                studentRepository
                        .findByMembershipIdAndAcademyId(
                                provisioning.membershipId(), provisioning.academyId())
                        .map(
                                existing -> {
                                    existing.updateContactDetails(
                                            command.name(), command.email(), command.phone(), now);
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        Student.register(
                                                provisioning.academyId(),
                                                provisioning.membershipId(),
                                                provisioning.userId(),
                                                command.name(),
                                                command.email(),
                                                command.phone(),
                                                now));

        return StudentRegistrationResponse.from(studentRepository.save(student), provisioning);
    }
}
