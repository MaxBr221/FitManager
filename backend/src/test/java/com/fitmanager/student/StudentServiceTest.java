package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyPlanLimitService;
import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.audit.AuditOrigin;
import com.fitmanager.common.exception.BadRequestException;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.common.validation.DomainText;
import com.fitmanager.identity.AccessProvisioningService;
import com.fitmanager.identity.ProvisionAcademyAccessCommand;
import com.fitmanager.identity.ProvisionAccessResult;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserStatus;
import com.fitmanager.support.TestPasswordHashes;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@Tag("unit")
class StudentServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-06T22:00:00Z");
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000010");

    private final AccessProvisioningService accessProvisioningService =
            mock(AccessProvisioningService.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final UserAcademyMembershipRepository membershipRepository =
            mock(UserAcademyMembershipRepository.class);
    private final AdministrativeAuditService auditService = mock(AdministrativeAuditService.class);
    private final AcademyPlanLimitService planLimitService = mock(AcademyPlanLimitService.class);
    private final StudentService service =
            new StudentService(
                    accessProvisioningService,
                    studentRepository,
                    membershipRepository,
                    auditService,
                    planLimitService,
                    Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

    @Test
    void registersNewPendingStudentAndLinksExistingActiveUser() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        UUID membershipId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Instant expiresAt = FIXED_NOW.plusSeconds(48 * 3600L);
        String secretToken = "tok-alu01-secret-token";

        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Lucas Pereira",
                                "lucas@fitmanager.com",
                                MembershipRole.STUDENT)))
                .thenReturn(
                        new ProvisionAccessResult(
                                membershipId,
                                userId,
                                academyId,
                                MembershipRole.STUDENT,
                                UserStatus.PENDING_ACTIVATION,
                                true,
                                secretToken,
                                expiresAt));
        when(studentRepository.findByMembershipIdAndAcademyId(membershipId, academyId))
                .thenReturn(Optional.empty());
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        RegisterStudentCommand newCommand =
                new RegisterStudentCommand(
                        "  Lucas Pereira  ", "  LUCAS@FitManager.com ", " +55 11 98888-7777 ");
        assertThat(newCommand.toString())
                .doesNotContain("Lucas Pereira")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("98888-7777");

        StudentRegistrationResponse registered =
                service.register(professionalScope, ACTOR_ID, newCommand);

        assertThat(registered.studentId()).isNotNull();
        assertThat(registered.membershipId()).isEqualTo(membershipId);
        assertThat(registered.userId()).isEqualTo(userId);
        assertThat(registered.academyId()).isEqualTo(academyId);
        assertThat(registered.name()).isEqualTo("Lucas Pereira");
        assertThat(registered.email()).isEqualTo("lucas@fitmanager.com");
        assertThat(registered.phone()).isEqualTo("+55 11 98888-7777");
        assertThat(registered.active()).isTrue();
        assertThat(registered.userStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(registered.activationRequired()).isTrue();
        assertThat(registered.activationToken()).isEqualTo(secretToken);
        assertThat(registered.expiresAt()).isEqualTo(expiresAt);
        assertThat(registered.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(registered.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(registered.toString())
                .contains(registered.studentId().toString())
                .doesNotContain(secretToken)
                .doesNotContain("lucas@fitmanager.com");

        ArgumentCaptor<Student> savedCaptor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getAcademyId()).isEqualTo(academyId);
        assertThat(savedCaptor.getValue().getMembershipId()).isEqualTo(membershipId);
        assertThat(savedCaptor.getValue().getUserId()).isEqualTo(userId);

        UUID activeMembershipId = UUID.randomUUID();
        UUID activeUserId = UUID.randomUUID();
        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Carla Dias", "carla@fitmanager.com", MembershipRole.STUDENT)))
                .thenReturn(
                        new ProvisionAccessResult(
                                activeMembershipId,
                                activeUserId,
                                academyId,
                                MembershipRole.STUDENT,
                                UserStatus.ACTIVE,
                                false,
                                null,
                                null));
        when(studentRepository.findByMembershipIdAndAcademyId(activeMembershipId, academyId))
                .thenReturn(Optional.empty());

        StudentRegistrationResponse activeRegistered =
                service.register(
                        professionalScope,
                        ACTOR_ID,
                        new RegisterStudentCommand("Carla Dias", "carla@fitmanager.com", "   "));

        assertThat(activeRegistered.phone()).isNull();
        assertThat(activeRegistered.userStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(activeRegistered.activationRequired()).isFalse();
        assertThat(activeRegistered.activationToken()).isNull();
        assertThat(activeRegistered.expiresAt()).isNull();
    }

    @Test
    void updatesLocalProfileWhenReenrollingPreviouslyDeactivatedMembership() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        UUID membershipId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        Student previousProfile =
                Student.register(
                        academyId,
                        membershipId,
                        userId,
                        "Nome Antigo",
                        "antigo@fitmanager.com",
                        "1111",
                        FIXED_NOW.minusSeconds(3600));
        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Nome Atualizado",
                                "novo@fitmanager.com",
                                MembershipRole.STUDENT)))
                .thenReturn(
                        new ProvisionAccessResult(
                                membershipId,
                                userId,
                                academyId,
                                MembershipRole.STUDENT,
                                UserStatus.ACTIVE,
                                false,
                                null,
                                null));
        when(studentRepository.findByMembershipIdAndAcademyId(membershipId, academyId))
                .thenReturn(Optional.of(previousProfile));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentRegistrationResponse reenrolled =
                service.register(
                        professionalScope,
                        ACTOR_ID,
                        new RegisterStudentCommand(
                                "Nome Atualizado", "novo@fitmanager.com", "2222"));

        assertThat(reenrolled.studentId()).isEqualTo(previousProfile.getId());
        assertThat(reenrolled.name()).isEqualTo("Nome Atualizado");
        assertThat(reenrolled.email()).isEqualTo("novo@fitmanager.com");
        assertThat(reenrolled.phone()).isEqualTo("2222");
        assertThat(reenrolled.createdAt()).isEqualTo(FIXED_NOW.minusSeconds(3600));
        assertThat(reenrolled.updatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void enforcesRoleProvisioningFailuresNullAndDomainInvariants() {
        UUID academyId = UUID.randomUUID();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        RegisterStudentCommand command =
                new RegisterStudentCommand("Aluno", "aluno@fitmanager.com", null);

        assertThatThrownBy(() -> service.register(null, ACTOR_ID, command))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.register(studentScope, null, command))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.register(studentScope, ACTOR_ID, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StudentRegistrationResponse.from(null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.register(studentScope, ACTOR_ID, command))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem cadastrar alunos.");
        verifyNoInteractions(accessProvisioningService, studentRepository);

        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Aluno", "aluno@fitmanager.com", MembershipRole.STUDENT)))
                .thenThrow(
                        new ConflictException(
                                "Vínculo ativo já existe para este usuário na academia."))
                .thenThrow(
                        new BusinessRuleException("Conta desativada não pode receber novos acessos."));

        assertThatThrownBy(() -> service.register(professionalScope, ACTOR_ID, command))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.register(professionalScope, ACTOR_ID, command))
                .isInstanceOf(BusinessRuleException.class);
        verify(studentRepository, never()).save(any());

        assertThatThrownBy(() -> new RegisterStudentCommand(" ", "a@b.com", null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new RegisterStudentCommand("A", "invalido", null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new RegisterStudentCommand("A", "a@b.com", "9".repeat(31)))
                .isInstanceOf(BusinessRuleException.class);

        UUID membershipId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                Student.register(
                                        academyId,
                                        membershipId,
                                        userId,
                                        "N".repeat(Student.MAX_NAME_LENGTH + 1),
                                        "a@b.com",
                                        null,
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                Student.register(
                                        academyId,
                                        membershipId,
                                        userId,
                                        "Nome",
                                        " ",
                                        null,
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                Student.register(
                                        academyId,
                                        membershipId,
                                        userId,
                                        "Nome",
                                        "a@localhost",
                                        null,
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                Student.register(
                                        academyId,
                                        membershipId,
                                        userId,
                                        "Nome",
                                        "a@b.com",
                                        "9".repeat(Student.MAX_PHONE_LENGTH + 1),
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        Student student =
                Student.register(
                        academyId, membershipId, userId, "Nome", "a@b.com", "11999", FIXED_NOW);
        Instant later = FIXED_NOW.plusSeconds(60);
        assertThatThrownBy(() -> student.updateContactDetails("Novo", "a@.com", "999", later))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(student.getName()).isEqualTo("Nome");
        assertThat(student.getPhone()).isEqualTo("11999");
        assertThat(student.getUpdatedAt()).isEqualTo(FIXED_NOW);
    }

    @Test
    void updatesStudentNameAndPhoneAndClearsPhoneIndependentlyOfUserIdentity() {
        Academy academy =
                Academy.create(
                        "Academia Centro", null, null, null, FIXED_NOW.minusSeconds(7200));
        AcademyScope professionalScope =
                new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        User pendingUser =
                User.createPendingActivation(
                        "Nome Usuario Global",
                        "lucas@fitmanager.com",
                        false,
                        FIXED_NOW.minusSeconds(3600));
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        pendingUser,
                        academy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(3600));
        Student student =
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        pendingUser.getId(),
                        "Lucas Antigo",
                        "lucas@fitmanager.com",
                        "+55 11 99999-0000",
                        FIXED_NOW.minusSeconds(3600));

        when(studentRepository.findByIdAndAcademyId(student.getId(), academy.getId()))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateStudentCommand updateCommand =
                new UpdateStudentCommand("  Lucas Atualizado  ", "  +55 11 98888-1111  ");
        assertThat(updateCommand.toString())
                .doesNotContain("Lucas Atualizado")
                .doesNotContain("98888-1111");

        StudentResponse updated =
                service.update(professionalScope, student.getId(), updateCommand);

        assertThat(updated.studentId()).isEqualTo(student.getId());
        assertThat(updated.membershipId()).isEqualTo(membership.getId());
        assertThat(updated.userId()).isEqualTo(pendingUser.getId());
        assertThat(updated.academyId()).isEqualTo(academy.getId());
        assertThat(updated.name()).isEqualTo("Lucas Atualizado");
        assertThat(updated.email()).isEqualTo("lucas@fitmanager.com");
        assertThat(updated.phone()).isEqualTo("+55 11 98888-1111");
        assertThat(updated.active()).isTrue();
        assertThat(updated.userStatus()).isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(updated.createdAt()).isEqualTo(FIXED_NOW.minusSeconds(3600));
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(updated.deactivatedAt()).isNull();
        assertThat(updated.toString())
                .contains(student.getId().toString())
                .doesNotContain("Lucas Atualizado")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("98888-1111");
        assertThat(pendingUser.getName()).isEqualTo("Nome Usuario Global");

        StudentResponse clearedByBlank =
                service.update(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentCommand("Lucas Sem Fone", "   "));
        assertThat(clearedByBlank.name()).isEqualTo("Lucas Sem Fone");
        assertThat(clearedByBlank.phone()).isNull();

        student.updateRegistrationDetails("Com Fone", "1199", FIXED_NOW);
        StudentResponse clearedByNull =
                service.update(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentCommand("Lucas Null Fone", null));
        assertThat(clearedByNull.name()).isEqualTo("Lucas Null Fone");
        assertThat(clearedByNull.phone()).isNull();
    }

    @Test
    void enforcesUpdateNullRoleNotFoundStatusGuardsAndDirectBounds() {
        Academy activeAcademy =
                Academy.create(
                        "Academia Centro", null, null, null, FIXED_NOW.minusSeconds(7200));
        AcademyScope professionalScope =
                new AcademyScope(activeAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope =
                new AcademyScope(activeAcademy.getId(), Set.of(MembershipRole.STUDENT));
        UpdateStudentCommand command = new UpdateStudentCommand("Lucas Atualizado", null);

        assertThatThrownBy(() -> service.update(null, UUID.randomUUID(), command))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, null, command))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.update(professionalScope, UUID.randomUUID(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> StudentResponse.from(null, null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> service.update(studentScope, UUID.randomUUID(), command))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem editar alunos.");
        verifyNoInteractions(studentRepository, membershipRepository);

        UUID missingId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingId, activeAcademy.getId()))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(professionalScope, missingId, command))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        User orphanUser =
                User.createActive(
                        "Orfao",
                        "orfao@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UUID missingMembershipId = UUID.randomUUID();
        Student orphanStudent =
                Student.register(
                        activeAcademy.getId(),
                        missingMembershipId,
                        orphanUser.getId(),
                        "Orfao",
                        "orfao@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(60));
        when(studentRepository.findByIdAndAcademyId(orphanStudent.getId(), activeAcademy.getId()))
                .thenReturn(Optional.of(orphanStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        missingMembershipId, activeAcademy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(professionalScope, orphanStudent.getId(), command))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        // 1. Vínculo inativo (academia e usuário ativos) -> 422
        User activeUser1 =
                User.createActive(
                        "Ativo 1",
                        "ativo1@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership inactiveMembership =
                UserAcademyMembership.grant(activeUser1, activeAcademy, MembershipRole.STUDENT);
        inactiveMembership.deactivate(FIXED_NOW);
        Student student1 =
                Student.register(
                        activeAcademy.getId(),
                        inactiveMembership.getId(),
                        activeUser1.getId(),
                        "Ativo 1",
                        "ativo1@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(60));
        when(studentRepository.findByIdAndAcademyId(student1.getId(), activeAcademy.getId()))
                .thenReturn(Optional.of(student1));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveMembership.getId(), activeAcademy.getId(), MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveMembership));
        assertThatThrownBy(() -> service.update(professionalScope, student1.getId(), command))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não pode ser editado.");

        // 2. Conta User INACTIVE (academia e vínculo ativos) -> 422
        User inactiveUser =
                User.createActive(
                        "Desativado",
                        "desativado@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership membershipOfInactiveUser =
                UserAcademyMembership.grant(inactiveUser, activeAcademy, MembershipRole.STUDENT);
        Student student2 =
                Student.register(
                        activeAcademy.getId(),
                        membershipOfInactiveUser.getId(),
                        inactiveUser.getId(),
                        "Desativado",
                        "desativado@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(60));
        when(studentRepository.findByIdAndAcademyId(student2.getId(), activeAcademy.getId()))
                .thenReturn(Optional.of(student2));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipOfInactiveUser.getId(),
                        activeAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(membershipOfInactiveUser));
        assertThatThrownBy(() -> service.update(professionalScope, student2.getId(), command))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ser editada.");

        // 3. Academia inativa (vínculo e usuário ativos) -> 422
        Academy inactiveAcademy =
                Academy.create("Inativa", null, null, null, FIXED_NOW.minusSeconds(7200));
        inactiveAcademy.deactivate(FIXED_NOW);
        AcademyScope inactiveAcademyScope =
                new AcademyScope(inactiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        User activeUser3 =
                User.createActive(
                        "Ativo 3",
                        "ativo3@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membershipInInactiveAcademy =
                UserAcademyMembership.grant(
                        activeUser3, inactiveAcademy, MembershipRole.STUDENT);
        Student student3 =
                Student.register(
                        inactiveAcademy.getId(),
                        membershipInInactiveAcademy.getId(),
                        activeUser3.getId(),
                        "Ativo 3",
                        "ativo3@fitmanager.com",
                        null,
                        FIXED_NOW.minusSeconds(60));
        when(studentRepository.findByIdAndAcademyId(student3.getId(), inactiveAcademy.getId()))
                .thenReturn(Optional.of(student3));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membershipInInactiveAcademy.getId(),
                        inactiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(membershipInInactiveAcademy));
        assertThatThrownBy(() -> service.update(inactiveAcademyScope, student3.getId(), command))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar alunos.");
        verify(studentRepository, never()).save(any());

        assertThatThrownBy(() -> new UpdateStudentCommand(" ", null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new UpdateStudentCommand("N".repeat(121), null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new UpdateStudentCommand("Nome", "9".repeat(31)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> student1.updateRegistrationDetails("Nome", null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> student1.updateRegistrationDetails(" ", null, FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                student1.updateRegistrationDetails(
                                        "N".repeat(Student.MAX_NAME_LENGTH + 1), null, FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(
                        () ->
                                student1.updateRegistrationDetails(
                                        "Nome",
                                        "9".repeat(Student.MAX_PHONE_LENGTH + 1),
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void listsAndConsultsActivePendingAndInactiveStudentsWithinAcademy() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        StudentResponse first =
                new StudentResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "ana Beatriz",
                        "ana@fitmanager.com",
                        "+55 11 99999-0001",
                        null,
                        null,
                        null,
                        null,
                        true,
                        UserStatus.ACTIVE,
                        FIXED_NOW.minusSeconds(300),
                        FIXED_NOW.minusSeconds(100),
                        null);
        StudentResponse second =
                new StudentResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "Bruno Pendente",
                        "bruno@fitmanager.com",
                        null,
                        null,
                        null,
                        null,
                        null,
                        true,
                        UserStatus.PENDING_ACTIVATION,
                        FIXED_NOW.minusSeconds(200),
                        FIXED_NOW.minusSeconds(200),
                        null);
        StudentResponse thirdInactive =
                new StudentResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "Carlos Inativo",
                        "carlos@fitmanager.com",
                        null,
                        null,
                        null,
                        null,
                        null,
                        false,
                        UserStatus.INACTIVE,
                        FIXED_NOW.minusSeconds(400),
                        FIXED_NOW.minusSeconds(50),
                        FIXED_NOW.minusSeconds(50));

        when(studentRepository.searchResponses(
                        academyId, MembershipRole.STUDENT, StudentSearchQuery.defaults()))
                .thenReturn(
                        new PageImpl<>(
                                List.of(first, second, thirdInactive),
                                PageRequest.of(0, 20),
                                3))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(studentRepository.findResponseByIdAndAcademyIdAndRole(
                        first.studentId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(first));
        when(studentRepository.findResponseByIdAndAcademyIdAndRole(
                        thirdInactive.studentId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(thirdInactive));

        assertThat(service.list(professionalScope, StudentSearchQuery.defaults()).items())
                .containsExactly(first, second, thirdInactive);
        assertThat(service.list(professionalScope, StudentSearchQuery.defaults()).items())
                .isEmpty();
        assertThat(service.getById(professionalScope, first.studentId())).isEqualTo(first);
        assertThat(service.getById(professionalScope, thirdInactive.studentId()))
                .isEqualTo(thirdInactive);
    }

    @Test
    void enforcesReadAuthorizationNotFoundAndNullGuards() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        UUID anyStudentId = UUID.randomUUID();

        assertThatThrownBy(() -> service.getById(null, anyStudentId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getById(professionalScope, null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> service.getById(studentScope, anyStudentId))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem consultar alunos.");
        verifyNoInteractions(studentRepository);

        when(studentRepository.findResponseByIdAndAcademyIdAndRole(
                        anyStudentId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getById(professionalScope, anyStudentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
    }

    @Test
    void searchesStudentsWithFiltersPaginationAndSafeMasking() {
        UUID academyId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        StudentSearchQuery normalized =
                new StudentSearchQuery("  lucas@fit.com  ", true, UserStatus.ACTIVE, 1, 2);
        assertThat(normalized.searchTerm()).isEqualTo("lucas@fit.com");
        assertThat(normalized.toString()).doesNotContain("lucas@fit.com");
        assertThat(new StudentSearchQuery("   ", null, null, 0, 20).searchTerm()).isNull();

        String exactMaxTerm = "a".repeat(DomainText.MAX_EMAIL_LENGTH);
        StudentSearchQuery boundaryQuery = new StudentSearchQuery(exactMaxTerm, false, null, 0, 1);
        assertThat(boundaryQuery.searchTerm()).isEqualTo(exactMaxTerm);
        assertThat(boundaryQuery.size()).isEqualTo(1);
        assertThat(new StudentSearchQuery(null, null, null, 0, StudentSearchQuery.MAX_PAGE_SIZE).size())
                .isEqualTo(100);

        assertThatThrownBy(
                        () ->
                                new StudentSearchQuery(
                                        "a".repeat(DomainText.MAX_EMAIL_LENGTH + 1),
                                        null,
                                        null,
                                        0,
                                        20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new StudentSearchQuery(null, null, null, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new StudentSearchQuery(null, null, null, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new StudentSearchQuery(null, null, null, 0, 101))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.list(null, normalized))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.list(professionalScope, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.list(studentScope, normalized))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem consultar alunos.");
        verifyNoInteractions(studentRepository);

        StudentResponse lucas =
                new StudentResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "Lucas Silva",
                        "lucas@fit.com",
                        "+55 11 98888-1111",
                        null,
                        null,
                        null,
                        null,
                        true,
                        UserStatus.ACTIVE,
                        FIXED_NOW.minusSeconds(120),
                        FIXED_NOW.minusSeconds(60),
                        null);
        when(studentRepository.searchResponses(academyId, MembershipRole.STUDENT, normalized))
                .thenReturn(new PageImpl<>(List.of(lucas), PageRequest.of(1, 2), 3));

        StudentPageResponse page = service.list(professionalScope, normalized);

        assertThat(page.items()).containsExactly(lucas);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("98888-1111");
    }

    @Test
    void deactivatesAndReactivatesStudentsIdempotentlyWhileAuditingAndEnforcingGuards() {
        Academy activeAcademy =
                Academy.create(
                        "Academia Centro", null, null, null, FIXED_NOW.minusSeconds(3600));
        UUID academyId = activeAcademy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User studentUser =
                User.createActive(
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser,
                        activeAcademy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(1800));
        Instant createdAt = FIXED_NOW.minusSeconds(1800);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        "+55 11 98888-1111",
                        createdAt);

        assertThatThrownBy(() -> service.deactivate(null, ACTOR_ID, student.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.deactivate(professionalScope, null, student.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.deactivate(professionalScope, ACTOR_ID, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(null, ACTOR_ID, student.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(professionalScope, null, student.getId()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.reactivate(professionalScope, ACTOR_ID, null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> service.deactivate(studentScope, ACTOR_ID, student.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem desativar alunos.");
        assertThatThrownBy(() -> service.reactivate(studentScope, ACTOR_ID, student.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem reativar alunos.");
        verifyNoInteractions(studentRepository, membershipRepository, auditService);

        UUID missingId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deactivate(professionalScope, ACTOR_ID, missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
        assertThatThrownBy(() -> service.reactivate(professionalScope, ACTOR_ID, missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");
        verifyNoInteractions(auditService);

        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));

        // Permite desativar próprio vínculo STUDENT em usuário com duplo papel (actor == student.userId)
        StudentResponse deactivated =
                service.deactivate(professionalScope, studentUser.getId(), student.getId());
        assertThat(deactivated.active()).isFalse();
        assertThat(deactivated.deactivatedAt()).isEqualTo(FIXED_NOW);
        assertThat(deactivated.createdAt()).isEqualTo(createdAt);
        assertThat(deactivated.updatedAt()).isEqualTo(createdAt);
        assertThat(deactivated.name()).isEqualTo("Lucas Silva");
        verify(auditService)
                .recordMembershipAction(
                        studentUser.getId(),
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membership.getId(),
                        AdministrativeAction.STUDENT_DEACTIVATED);

        // Idempotência preserva deactivatedAt original
        StudentService laterService =
                new StudentService(
                        accessProvisioningService,
                        studentRepository,
                        membershipRepository,
                        auditService,
                        planLimitService,
                        Clock.fixed(FIXED_NOW.plusSeconds(600), ZoneOffset.UTC));
        StudentResponse deactivatedAgain =
                laterService.deactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(deactivatedAgain.active()).isFalse();
        assertThat(deactivatedAgain.deactivatedAt()).isEqualTo(FIXED_NOW);
        verify(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membership.getId(),
                        AdministrativeAction.STUDENT_DEACTIVATED);

        StudentResponse reactivated =
                laterService.reactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(reactivated.active()).isTrue();
        assertThat(reactivated.deactivatedAt()).isNull();
        assertThat(reactivated.createdAt()).isEqualTo(createdAt);
        assertThat(reactivated.updatedAt()).isEqualTo(createdAt);

        StudentResponse reactivatedAgain =
                laterService.reactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(reactivatedAgain.active()).isTrue();
        assertThat(reactivatedAgain.deactivatedAt()).isNull();
        verify(auditService, times(2))
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        membership.getId(),
                        AdministrativeAction.STUDENT_REACTIVATED);

        // Conta global INACTIVE bloqueia reativação (422) sem auditar nem ativar vínculo
        User inactiveUser =
                User.createActive(
                        "Conta Inativa",
                        "inativa@fitmanager.com",
                        TestPasswordHashes.ALTERNATE_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        UserAcademyMembership inactiveUserMembership =
                UserAcademyMembership.grant(
                        inactiveUser, activeAcademy, MembershipRole.STUDENT, createdAt);
        inactiveUserMembership.deactivate(FIXED_NOW);
        Student inactiveUserStudent =
                Student.register(
                        academyId,
                        inactiveUserMembership.getId(),
                        inactiveUser.getId(),
                        "Conta Inativa",
                        "inativa@fitmanager.com",
                        null,
                        createdAt);
        when(studentRepository.findByIdAndAcademyId(inactiveUserStudent.getId(), academyId))
                .thenReturn(Optional.of(inactiveUserStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        inactiveUserMembership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveUserMembership));

        assertThatThrownBy(
                        () ->
                                laterService.reactivate(
                                        professionalScope, ACTOR_ID, inactiveUserStudent.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ter vínculo de aluno reativado.");
        assertThat(inactiveUserMembership.isActive()).isFalse();
        verify(auditService, never())
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        academyId,
                        inactiveUserMembership.getId(),
                        AdministrativeAction.STUDENT_REACTIVATED);

        // Academia inativa bloqueia mutação (422) sem auditar e propagação de falha de auditoria
        activeAcademy.deactivate(FIXED_NOW);
        assertThatThrownBy(() -> laterService.deactivate(professionalScope, ACTOR_ID, student.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar alunos.");
        assertThat(membership.isActive()).isTrue();
        assertThatThrownBy(
                        () ->
                                laterService.reactivate(
                                        professionalScope, ACTOR_ID, inactiveUserStudent.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar alunos.");
        assertThat(inactiveUserMembership.isActive()).isFalse();
        verifyNoMoreInteractions(auditService);

        Academy otherActiveAcademy = Academy.create("Ativa");
        UserAcademyMembership rollbackMembership =
                UserAcademyMembership.grant(
                        studentUser, otherActiveAcademy, MembershipRole.STUDENT, createdAt);
        Student rollbackStudent =
                Student.register(
                        otherActiveAcademy.getId(),
                        rollbackMembership.getId(),
                        studentUser.getId(),
                        "Lucas",
                        "lucas@fitmanager.com",
                        null,
                        createdAt);
        AcademyScope otherScope =
                new AcademyScope(otherActiveAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));
        when(studentRepository.findByIdAndAcademyId(
                        rollbackStudent.getId(), otherActiveAcademy.getId()))
                .thenReturn(Optional.of(rollbackStudent));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        rollbackMembership.getId(),
                        otherActiveAcademy.getId(),
                        MembershipRole.STUDENT))
                .thenReturn(Optional.of(rollbackMembership));
        doThrow(new IllegalStateException("Falha auditoria"))
                .when(auditService)
                .recordMembershipAction(
                        ACTOR_ID,
                        AuditOrigin.ACADEMY_SCOPE,
                        otherActiveAcademy.getId(),
                        rollbackMembership.getId(),
                        AdministrativeAction.STUDENT_DEACTIVATED);
        assertThatThrownBy(
                        () ->
                                laterService.deactivate(
                                        otherScope, ACTOR_ID, rollbackStudent.getId()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void updatesClearsAndPreservesTrainingGoalEnforcingGuardsAndMasking() {
        Academy activeAcademy =
                Academy.create(
                        "Academia Centro", null, null, null, FIXED_NOW.minusSeconds(3600));
        UUID academyId = activeAcademy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User studentUser =
                User.createActive(
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser,
                        activeAcademy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(1800));
        Instant createdAt = FIXED_NOW.minusSeconds(1800);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        "+55 11 98888-1111",
                        createdAt);
        assertThat(student.getTrainingGoal()).isNull();

        UpdateStudentTrainingGoalCommand goalCommand =
                new UpdateStudentTrainingGoalCommand("  Hipertrofia e condicionamento  ");
        assertThat(goalCommand.trainingGoal()).isEqualTo("Hipertrofia e condicionamento");
        assertThat(goalCommand.toString()).doesNotContain("Hipertrofia e condicionamento");
        assertThat(new UpdateStudentTrainingGoalCommand("   ").trainingGoal()).isNull();
        assertThat(new UpdateStudentTrainingGoalCommand(null).trainingGoal()).isNull();

        String exactMaxGoal = "g".repeat(Student.MAX_TRAINING_GOAL_LENGTH);
        assertThat(new UpdateStudentTrainingGoalCommand(exactMaxGoal).trainingGoal())
                .isEqualTo(exactMaxGoal);
        assertThatThrownBy(
                        () ->
                                new UpdateStudentTrainingGoalCommand(
                                        "g".repeat(Student.MAX_TRAINING_GOAL_LENGTH + 1)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> student.updateTrainingGoal("Objetivo", null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                student.updateTrainingGoal(
                                        "g".repeat(Student.MAX_TRAINING_GOAL_LENGTH + 1),
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(() -> service.updateTrainingGoal(null, student.getId(), goalCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.updateTrainingGoal(professionalScope, null, goalCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> service.updateTrainingGoal(professionalScope, student.getId(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.updateTrainingGoal(studentScope, student.getId(), goalCommand))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem atualizar objetivo de treino.");
        verifyNoInteractions(studentRepository, membershipRepository, auditService);

        UUID missingId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () -> service.updateTrainingGoal(professionalScope, missingId, goalCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentResponse updated =
                service.updateTrainingGoal(professionalScope, student.getId(), goalCommand);
        assertThat(updated.trainingGoal()).isEqualTo("Hipertrofia e condicionamento");
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(updated.name()).isEqualTo("Lucas Silva");
        assertThat(updated.toString()).doesNotContain("Hipertrofia e condicionamento");
        verifyNoInteractions(auditService);

        // Preservação pelos serviços ALU-02, ALU-05 e ALU-01 recadastro
        StudentResponse afterEdit =
                service.update(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentCommand("Lucas Editado", null));
        assertThat(afterEdit.trainingGoal()).isEqualTo("Hipertrofia e condicionamento");

        StudentResponse afterDeactivate =
                service.deactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(afterDeactivate.active()).isFalse();
        assertThat(afterDeactivate.trainingGoal()).isEqualTo("Hipertrofia e condicionamento");

        StudentResponse afterReactivate =
                service.reactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(afterReactivate.active()).isTrue();
        assertThat(afterReactivate.trainingGoal()).isEqualTo("Hipertrofia e condicionamento");

        membership.deactivate(FIXED_NOW);
        ProvisionAccessResult reenrolled =
                new ProvisionAccessResult(
                        studentUser.getId(),
                        academyId,
                        membership.getId(),
                        MembershipRole.STUDENT,
                        UserStatus.ACTIVE,
                        false,
                        null,
                        null);
        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Lucas Retorno", "lucas@fitmanager.com", MembershipRole.STUDENT)))
                .thenReturn(reenrolled);
        when(studentRepository.findByMembershipIdAndAcademyId(membership.getId(), academyId))
                .thenReturn(Optional.of(student));
        service.register(
                professionalScope,
                ACTOR_ID,
                new RegisterStudentCommand("Lucas Retorno", "lucas@fitmanager.com", "11999990000"));
        assertThat(student.getTrainingGoal()).isEqualTo("Hipertrofia e condicionamento");
        membership.reactivate(FIXED_NOW);

        StudentResponse clearedByBlank =
                service.updateTrainingGoal(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentTrainingGoalCommand("   "));
        assertThat(clearedByBlank.trainingGoal()).isNull();

        service.updateTrainingGoal(
                professionalScope,
                student.getId(),
                new UpdateStudentTrainingGoalCommand("Novo objetivo"));
        StudentResponse clearedByNull =
                service.updateTrainingGoal(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentTrainingGoalCommand(null));
        assertThat(clearedByNull.trainingGoal()).isNull();

        // Guardas 422 nunca chamam save
        membership.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.updateTrainingGoal(
                                        professionalScope, student.getId(), goalCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não pode ser editado.");

        membership.reactivate(FIXED_NOW);
        studentUser.deactivate();
        assertThatThrownBy(
                        () ->
                                service.updateTrainingGoal(
                                        professionalScope, student.getId(), goalCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ser editada.");

        studentUser.reactivate();
        activeAcademy.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.updateTrainingGoal(
                                        professionalScope, student.getId(), goalCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar alunos.");

        // 1 updateTrainingGoal + 1 update + 1 register + 3 updateTrainingGoal = 6 saves (guardas 422 não salvam)
        verify(studentRepository, times(6)).save(any(Student.class));
    }

    @Test
    void updatesClearsAndPreservesTrainingContextEnforcingGuardsAndMasking() {
        Academy activeAcademy =
                Academy.create(
                        "Academia Centro", null, null, null, FIXED_NOW.minusSeconds(3600));
        UUID academyId = activeAcademy.getId();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        User studentUser =
                User.createActive(
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(
                        studentUser,
                        activeAcademy,
                        MembershipRole.STUDENT,
                        FIXED_NOW.minusSeconds(1800));
        Instant createdAt = FIXED_NOW.minusSeconds(1800);
        Student student =
                Student.register(
                        academyId,
                        membership.getId(),
                        studentUser.getId(),
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        "+55 11 98888-1111",
                        createdAt);
        assertThat(student.getExperienceLevel()).isNull();
        assertThat(student.getAvailability()).isNull();
        assertThat(student.getObservations()).isNull();

        UpdateStudentTrainingContextCommand contextCommand =
                new UpdateStudentTrainingContextCommand(
                        ExperienceLevel.INTERMEDIATE,
                        "  Seg/Qua/Sex 18h-19h  ",
                        "  Tendinite leve no joelho direito  ");
        assertThat(contextCommand.experienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(contextCommand.availability()).isEqualTo("Seg/Qua/Sex 18h-19h");
        assertThat(contextCommand.observations()).isEqualTo("Tendinite leve no joelho direito");
        assertThat(contextCommand.toString())
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h-19h")
                .doesNotContain("Tendinite leve no joelho direito");

        UpdateStudentTrainingContextCommand blankCommand =
                new UpdateStudentTrainingContextCommand(null, "   ", "   ");
        assertThat(blankCommand.experienceLevel()).isNull();
        assertThat(blankCommand.availability()).isNull();
        assertThat(blankCommand.observations()).isNull();

        String exactAvailability = "a".repeat(Student.MAX_AVAILABILITY_LENGTH);
        String exactObservations = "o".repeat(Student.MAX_OBSERVATIONS_LENGTH);
        UpdateStudentTrainingContextCommand exactCommand =
                new UpdateStudentTrainingContextCommand(
                        ExperienceLevel.ADVANCED, exactAvailability, exactObservations);
        assertThat(exactCommand.availability()).isEqualTo(exactAvailability);
        assertThat(exactCommand.observations()).isEqualTo(exactObservations);

        assertThatThrownBy(
                        () ->
                                new UpdateStudentTrainingContextCommand(
                                        ExperienceLevel.BEGINNER,
                                        "a".repeat(Student.MAX_AVAILABILITY_LENGTH + 1),
                                        "Observação válida"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Disponibilidade deve ter no máximo 200 caracteres.");
        assertThatThrownBy(
                        () ->
                                new UpdateStudentTrainingContextCommand(
                                        ExperienceLevel.BEGINNER,
                                        "Disponibilidade válida",
                                        "o".repeat(Student.MAX_OBSERVATIONS_LENGTH + 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Observações devem ter no máximo 1000 caracteres.");
        assertThatThrownBy(
                        () ->
                                student.updateTrainingContext(
                                        ExperienceLevel.BEGINNER,
                                        "Disponibilidade",
                                        "o".repeat(Student.MAX_OBSERVATIONS_LENGTH + 1),
                                        FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(student.getExperienceLevel()).isNull();
        assertThat(student.getAvailability()).isNull();
        assertThat(student.getObservations()).isNull();
        assertThatThrownBy(
                        () ->
                                student.updateTrainingContext(
                                        ExperienceLevel.BEGINNER, "Seg/Qua", "Obs", null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(
                        () -> service.updateTrainingContext(null, student.getId(), contextCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> service.updateTrainingContext(professionalScope, null, contextCommand))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () -> service.updateTrainingContext(professionalScope, student.getId(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                service.updateTrainingContext(
                                        studentScope, student.getId(), contextCommand))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(
                        "Apenas profissionais ativos da academia podem atualizar contexto de"
                                + " treino.");
        verifyNoInteractions(studentRepository, membershipRepository, auditService);

        UUID missingId = UUID.randomUUID();
        when(studentRepository.findByIdAndAcademyId(missingId, academyId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(
                        () ->
                                service.updateTrainingContext(
                                        professionalScope, missingId, contextCommand))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        when(studentRepository.findByIdAndAcademyId(student.getId(), academyId))
                .thenReturn(Optional.of(student));
        when(membershipRepository.findWithUserAndAcademyByIdAndAcademyIdAndRole(
                        membership.getId(), academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(membership));
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentResponse updated =
                service.updateTrainingContext(professionalScope, student.getId(), contextCommand);
        assertThat(updated.experienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(updated.availability()).isEqualTo("Seg/Qua/Sex 18h-19h");
        assertThat(updated.observations()).isEqualTo("Tendinite leve no joelho direito");
        assertThat(updated.updatedAt()).isEqualTo(FIXED_NOW);
        assertThat(updated.name()).isEqualTo("Lucas Silva");
        assertThat(updated.toString())
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h-19h")
                .doesNotContain("Tendinite leve no joelho direito");
        verifyNoInteractions(auditService);

        // Preservação pelos serviços ALU-02, ALU-06, ALU-05 e ALU-01 recadastro
        StudentResponse afterEdit =
                service.update(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentCommand("Lucas Editado", null));
        assertThat(afterEdit.experienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(afterEdit.availability()).isEqualTo("Seg/Qua/Sex 18h-19h");
        assertThat(afterEdit.observations()).isEqualTo("Tendinite leve no joelho direito");

        StudentResponse afterGoal =
                service.updateTrainingGoal(
                        professionalScope,
                        student.getId(),
                        new UpdateStudentTrainingGoalCommand("Hipertrofia"));
        assertThat(afterGoal.trainingGoal()).isEqualTo("Hipertrofia");
        assertThat(afterGoal.experienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(afterGoal.availability()).isEqualTo("Seg/Qua/Sex 18h-19h");
        assertThat(afterGoal.observations()).isEqualTo("Tendinite leve no joelho direito");

        StudentResponse afterReapply =
                service.updateTrainingContext(professionalScope, student.getId(), blankCommand);
        assertThat(afterReapply.trainingGoal()).isEqualTo("Hipertrofia");
        assertThat(afterReapply.experienceLevel()).isNull();
        assertThat(afterReapply.availability()).isNull();
        assertThat(afterReapply.observations()).isNull();

        service.updateTrainingContext(professionalScope, student.getId(), exactCommand);
        StudentResponse afterDeactivate =
                service.deactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(afterDeactivate.active()).isFalse();
        assertThat(afterDeactivate.experienceLevel()).isEqualTo(ExperienceLevel.ADVANCED);
        assertThat(afterDeactivate.availability()).isEqualTo(exactAvailability);
        assertThat(afterDeactivate.observations()).isEqualTo(exactObservations);

        StudentResponse afterReactivate =
                service.reactivate(professionalScope, ACTOR_ID, student.getId());
        assertThat(afterReactivate.active()).isTrue();
        assertThat(afterReactivate.experienceLevel()).isEqualTo(ExperienceLevel.ADVANCED);
        assertThat(afterReactivate.availability()).isEqualTo(exactAvailability);
        assertThat(afterReactivate.observations()).isEqualTo(exactObservations);

        membership.deactivate(FIXED_NOW);
        ProvisionAccessResult reenrolled =
                new ProvisionAccessResult(
                        studentUser.getId(),
                        academyId,
                        membership.getId(),
                        MembershipRole.STUDENT,
                        UserStatus.ACTIVE,
                        false,
                        null,
                        null);
        when(accessProvisioningService.provisionInAcademy(
                        professionalScope,
                        ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Lucas Retorno", "lucas@fitmanager.com", MembershipRole.STUDENT)))
                .thenReturn(reenrolled);
        when(studentRepository.findByMembershipIdAndAcademyId(membership.getId(), academyId))
                .thenReturn(Optional.of(student));
        service.register(
                professionalScope,
                ACTOR_ID,
                new RegisterStudentCommand("Lucas Retorno", "lucas@fitmanager.com", "11999990000"));
        assertThat(student.getExperienceLevel()).isEqualTo(ExperienceLevel.ADVANCED);
        assertThat(student.getAvailability()).isEqualTo(exactAvailability);
        assertThat(student.getObservations()).isEqualTo(exactObservations);
        membership.reactivate(FIXED_NOW);

        // Guardas 422 nunca chamam save
        membership.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.updateTrainingContext(
                                        professionalScope, student.getId(), contextCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Vínculo de aluno inativo não pode ser editado.");

        membership.reactivate(FIXED_NOW);
        studentUser.deactivate();
        assertThatThrownBy(
                        () ->
                                service.updateTrainingContext(
                                        professionalScope, student.getId(), contextCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Conta desativada não pode ser editada.");

        studentUser.reactivate();
        activeAcademy.deactivate(FIXED_NOW);
        assertThatThrownBy(
                        () ->
                                service.updateTrainingContext(
                                        professionalScope, student.getId(), contextCommand))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Academia inativa não permite alterar alunos.");

        // 1 updateTrainingContext + 1 update + 1 updateTrainingGoal + 2 updateTrainingContext + 1 register = 6 saves
        verify(studentRepository, times(6)).save(any(Student.class));
    }

    @Test
    void returnsConsolidatedStudentProfileForActiveAndInactiveStudentsEnforcingScopeAndMasking() {
        UUID academyId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AcademyScope professionalScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));

        assertThatThrownBy(() -> service.getProfile(null, studentId))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getProfile(professionalScope, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getProfile(studentScope, studentId))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas profissionais ativos da academia podem consultar perfil de alunos.");
        verifyNoInteractions(studentRepository, membershipRepository, auditService);

        when(studentRepository.findProfileByIdAndAcademyIdAndRole(
                        studentId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getProfile(professionalScope, studentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        Instant studentCreatedAt = FIXED_NOW.minusSeconds(7200);
        Instant studentUpdatedAt = FIXED_NOW.minusSeconds(1800);
        Instant linkedAt = FIXED_NOW.minusSeconds(7200);
        Instant membershipUpdatedAt = FIXED_NOW.minusSeconds(900);
        StudentProfileRow activeRow =
                new StudentProfileRow(
                        studentId,
                        membershipId,
                        userId,
                        academyId,
                        "FitManager Centro",
                        true,
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        "+55 11 98888-1111",
                        studentCreatedAt,
                        studentUpdatedAt,
                        true,
                        UserStatus.ACTIVE,
                        linkedAt,
                        membershipUpdatedAt,
                        null,
                        "Hipertrofia",
                        ExperienceLevel.INTERMEDIATE,
                        "Seg/Qua/Sex 18h",
                        "Histórico de ombro");
        assertThat(activeRow.toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111")
                .doesNotContain("Hipertrofia")
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h")
                .doesNotContain("Histórico de ombro");

        when(studentRepository.findProfileByIdAndAcademyIdAndRole(
                        studentId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeRow));

        StudentProfileResponse activeProfile = service.getProfile(professionalScope, studentId);
        assertThat(activeProfile.studentId()).isEqualTo(studentId);
        assertThat(activeProfile.membershipId()).isEqualTo(membershipId);
        assertThat(activeProfile.userId()).isEqualTo(userId);
        assertThat(activeProfile.academy())
                .isEqualTo(
                        new StudentProfileResponse.AcademySummary(
                                academyId, "FitManager Centro", true));
        assertThat(activeProfile.registration())
                .isEqualTo(
                        new StudentProfileResponse.RegistrationDetails(
                                "Lucas Silva",
                                "lucas@fitmanager.com",
                                "+55 11 98888-1111",
                                studentCreatedAt,
                                studentUpdatedAt));
        assertThat(activeProfile.membership())
                .isEqualTo(
                        new StudentProfileResponse.MembershipDetails(
                                true,
                                UserStatus.ACTIVE,
                                linkedAt,
                                membershipUpdatedAt,
                                null));
        assertThat(activeProfile.trainingProfile())
                .isEqualTo(
                        new StudentProfileResponse.TrainingProfile(
                                "Hipertrofia",
                                ExperienceLevel.INTERMEDIATE,
                                "Seg/Qua/Sex 18h",
                                "Histórico de ombro"));
        assertThat(activeProfile.generatedAt()).isEqualTo(FIXED_NOW);
        assertThat(activeProfile.toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111")
                .doesNotContain("Hipertrofia")
                .doesNotContain("Seg/Qua/Sex 18h")
                .doesNotContain("Histórico de ombro");
        assertThat(activeProfile.registration().toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111");
        assertThat(activeProfile.trainingProfile().toString())
                .doesNotContain("Hipertrofia")
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h")
                .doesNotContain("Histórico de ombro");

        // Consulta histórica permanece acessível quando vínculo e conta estão inativos e campos opcionais são nulos
        Instant deactivatedAt = FIXED_NOW.minusSeconds(300);
        UUID inactiveStudentId = UUID.randomUUID();
        StudentProfileRow inactiveRow =
                new StudentProfileRow(
                        inactiveStudentId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "FitManager Centro",
                        true,
                        "Bruno Inativo",
                        "bruno@fitmanager.com",
                        null,
                        studentCreatedAt,
                        deactivatedAt,
                        false,
                        UserStatus.INACTIVE,
                        linkedAt,
                        deactivatedAt,
                        deactivatedAt,
                        null,
                        null,
                        null,
                        null);
        when(studentRepository.findProfileByIdAndAcademyIdAndRole(
                        inactiveStudentId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(inactiveRow));

        StudentProfileResponse inactiveProfile =
                service.getProfile(professionalScope, inactiveStudentId);
        assertThat(inactiveProfile.membership().active()).isFalse();
        assertThat(inactiveProfile.membership().userStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(inactiveProfile.membership().deactivatedAt()).isEqualTo(deactivatedAt);
        assertThat(inactiveProfile.registration().phone()).isNull();
        assertThat(inactiveProfile.trainingProfile())
                .isEqualTo(new StudentProfileResponse.TrainingProfile(null, null, null, null));

        UUID pendingStudentId = UUID.randomUUID();
        StudentProfileRow pendingRow =
                new StudentProfileRow(
                        pendingStudentId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        academyId,
                        "FitManager Centro",
                        true,
                        "Pedro Pendente",
                        "pedro@fitmanager.com",
                        null,
                        studentCreatedAt,
                        studentCreatedAt,
                        true,
                        UserStatus.PENDING_ACTIVATION,
                        linkedAt,
                        linkedAt,
                        null,
                        "Condicionamento",
                        ExperienceLevel.BEGINNER,
                        null,
                        null);
        when(studentRepository.findProfileByIdAndAcademyIdAndRole(
                        pendingStudentId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(pendingRow));

        StudentProfileResponse pendingProfile =
                service.getProfile(professionalScope, pendingStudentId);
        assertThat(pendingProfile.membership().active()).isTrue();
        assertThat(pendingProfile.membership().userStatus())
                .isEqualTo(UserStatus.PENDING_ACTIVATION);
        assertThat(pendingProfile.membership().deactivatedAt()).isNull();
        assertThat(pendingProfile.trainingProfile().experienceLevel())
                .isEqualTo(ExperienceLevel.BEGINNER);

        verifyNoInteractions(auditService);
    }

    @Test
    void returnsOwnBasicProfileForActiveStudentEnforcingRoleStateAndMasking() {
        UUID academyId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AcademyScope studentScope = new AcademyScope(academyId, Set.of(MembershipRole.STUDENT));
        AcademyScope dualSameAcademyScope =
                new AcademyScope(
                        academyId, Set.of(MembershipRole.PROFESSIONAL, MembershipRole.STUDENT));
        AcademyScope professionalOnlyScope =
                new AcademyScope(academyId, Set.of(MembershipRole.PROFESSIONAL));

        assertThatThrownBy(() -> service.getOwnProfile(null, studentScope))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getOwnProfile(userId, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.getOwnProfile(userId, professionalOnlyScope))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Apenas alunos ativos da academia podem consultar seus próprios dados.");
        verifyNoInteractions(studentRepository, membershipRepository, auditService);

        when(studentRepository.findSelfByUserIdAndAcademyIdAndRole(
                        userId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getOwnProfile(userId, studentScope))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Aluno não encontrado.");

        Instant studentCreatedAt = FIXED_NOW.minusSeconds(7200);
        Instant studentUpdatedAt = FIXED_NOW.minusSeconds(1800);
        Instant linkedAt = FIXED_NOW.minusSeconds(7200);
        Instant membershipUpdatedAt = FIXED_NOW.minusSeconds(900);

        StudentSelfRow activeRow =
                new StudentSelfRow(
                        studentId,
                        membershipId,
                        userId,
                        academyId,
                        "FitManager Centro",
                        true,
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        "+55 11 98888-1111",
                        studentCreatedAt,
                        studentUpdatedAt,
                        true,
                        UserStatus.ACTIVE,
                        linkedAt,
                        membershipUpdatedAt,
                        null,
                        "Hipertrofia",
                        ExperienceLevel.INTERMEDIATE,
                        "Seg/Qua/Sex 18h");
        assertThat(activeRow.toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111")
                .doesNotContain("Hipertrofia")
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h");

        when(studentRepository.findSelfByUserIdAndAcademyIdAndRole(
                        userId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(activeRow));

        StudentSelfResponse selfProfile = service.getOwnProfile(userId, dualSameAcademyScope);
        assertThat(selfProfile.studentId()).isEqualTo(studentId);
        assertThat(selfProfile.membershipId()).isEqualTo(membershipId);
        assertThat(selfProfile.userId()).isEqualTo(userId);
        assertThat(selfProfile.academy())
                .isEqualTo(
                        new StudentProfileResponse.AcademySummary(
                                academyId, "FitManager Centro", true));
        assertThat(selfProfile.registration())
                .isEqualTo(
                        new StudentProfileResponse.RegistrationDetails(
                                "Lucas Silva",
                                "lucas@fitmanager.com",
                                "+55 11 98888-1111",
                                studentCreatedAt,
                                studentUpdatedAt));
        assertThat(selfProfile.membership())
                .isEqualTo(
                        new StudentProfileResponse.MembershipDetails(
                                true,
                                UserStatus.ACTIVE,
                                linkedAt,
                                membershipUpdatedAt,
                                null));
        assertThat(selfProfile.trainingGoal()).isEqualTo("Hipertrofia");
        assertThat(selfProfile.experienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(selfProfile.availability()).isEqualTo("Seg/Qua/Sex 18h");
        assertThat(selfProfile.generatedAt()).isEqualTo(FIXED_NOW);
        assertThat(selfProfile.toString())
                .doesNotContain("Lucas Silva")
                .doesNotContain("lucas@fitmanager.com")
                .doesNotContain("+55 11 98888-1111")
                .doesNotContain("Hipertrofia")
                .doesNotContain("INTERMEDIATE")
                .doesNotContain("Seg/Qua/Sex 18h");

        // Campos opcionais ausentes permanecem nulos sem expor observações
        StudentSelfRow minimalRow =
                new StudentSelfRow(
                        studentId,
                        membershipId,
                        userId,
                        academyId,
                        "FitManager Centro",
                        true,
                        "Lucas Silva",
                        "lucas@fitmanager.com",
                        null,
                        studentCreatedAt,
                        studentUpdatedAt,
                        true,
                        UserStatus.ACTIVE,
                        linkedAt,
                        membershipUpdatedAt,
                        null,
                        null,
                        null,
                        null);
        when(studentRepository.findSelfByUserIdAndAcademyIdAndRole(
                        userId, academyId, MembershipRole.STUDENT))
                .thenReturn(Optional.of(minimalRow));

        StudentSelfResponse minimalResponse = service.getOwnProfile(userId, studentScope);
        assertThat(minimalResponse.registration().phone()).isNull();
        assertThat(minimalResponse.trainingGoal()).isNull();
        assertThat(minimalResponse.experienceLevel()).isNull();
        assertThat(minimalResponse.availability()).isNull();

        verifyNoInteractions(auditService);
    }
}
