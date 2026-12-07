package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ConflictException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.AccessProvisioningService;
import com.fitmanager.identity.ProvisionAcademyAccessCommand;
import com.fitmanager.identity.ProvisionAccessResult;
import com.fitmanager.identity.UserStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@Tag("unit")
class StudentServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-06T22:00:00Z");
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000010");

    private final AccessProvisioningService accessProvisioningService =
            mock(AccessProvisioningService.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final StudentService service =
            new StudentService(
                    accessProvisioningService,
                    studentRepository,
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
                        academyId, membershipId, userId, "Nome", "a@b.com", null, FIXED_NOW);
        assertThatThrownBy(() -> student.updateContactDetails("Nome", "a@.com", null, FIXED_NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}
