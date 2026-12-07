package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.academy.Academy;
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
    private final StudentService service =
            new StudentService(
                    accessProvisioningService,
                    studentRepository,
                    membershipRepository,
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
}
