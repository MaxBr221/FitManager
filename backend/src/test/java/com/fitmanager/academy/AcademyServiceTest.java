package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.audit.AdministrativeAction;
import com.fitmanager.audit.AdministrativeAuditService;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

@Tag("unit")
class AcademyServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-04T15:00:00Z");
    private static final UUID ACTOR_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");

    private final AcademyRepository academyRepository = mock(AcademyRepository.class);
    private final PlanRepository planRepository = mock(PlanRepository.class);
    private final AdministrativeAuditService auditService = mock(AdministrativeAuditService.class);
    private final Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final AcademyService service =
            new AcademyService(academyRepository, planRepository, auditService, clock);

    @Test
    void createsListsGetsUpdatesAndTogglesAcademyLifecycle() {
        when(academyRepository.save(any(Academy.class))).thenAnswer(inv -> inv.getArgument(0));

        AcademyResponse created =
                service.create(
                        ACTOR_ID,
                        new SaveAcademyCommand(
                                "  Iron Hub  ",
                                "CONTATO@ironhub.com",
                                "11999998888",
                                "Av. Brasil, 500"));

        assertThat(created.id()).isNotNull();
        assertThat(created.name()).isEqualTo("Iron Hub");
        assertThat(created.email()).isEqualTo("contato@ironhub.com");
        assertThat(created.phone()).isEqualTo("11999998888");
        assertThat(created.address()).isEqualTo("Av. Brasil, 500");
        assertThat(created.active()).isTrue();
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
        assertThat(created.updatedAt()).isEqualTo(FIXED_NOW);
        verify(auditService)
                .recordAcademyAction(ACTOR_ID, created.id(), AdministrativeAction.ACADEMY_CREATED);

        Academy stored =
                Academy.create("Iron Hub", "contato@ironhub.com", "11999998888", "Av. Brasil, 500", FIXED_NOW);
        when(academyRepository.findAllByOrderByNameAscIdAsc()).thenReturn(List.of(stored));
        when(academyRepository.findAllByActiveOrderByNameAscIdAsc(true)).thenReturn(List.of(stored));
        when(academyRepository.findAllByActiveOrderByNameAscIdAsc(false)).thenReturn(List.of());

        assertThat(service.list(null)).hasSize(1);
        assertThat(service.list(true)).hasSize(1);
        assertThat(service.list(false)).isEmpty();
        verify(academyRepository).findAllByOrderByNameAscIdAsc();
        verify(academyRepository).findAllByActiveOrderByNameAscIdAsc(true);
        verify(academyRepository).findAllByActiveOrderByNameAscIdAsc(false);

        when(academyRepository.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertThat(service.getById(stored.getId()).name()).isEqualTo("Iron Hub");

        AcademyResponse updated =
                service.update(
                        ACTOR_ID,
                        stored.getId(),
                        new SaveAcademyCommand("Iron Hub Matriz", " ", null, "Rua Nova, 10"));
        assertThat(updated.name()).isEqualTo("Iron Hub Matriz");
        assertThat(updated.email()).isNull();
        assertThat(updated.phone()).isNull();
        assertThat(updated.address()).isEqualTo("Rua Nova, 10");

        AcademyResponse deactivated = service.deactivate(ACTOR_ID, stored.getId());
        assertThat(deactivated.active()).isFalse();

        AcademyResponse reactivated = service.reactivate(ACTOR_ID, stored.getId());
        assertThat(reactivated.active()).isTrue();

        InOrder order = inOrder(auditService);
        order.verify(auditService)
                .recordAcademyAction(ACTOR_ID, stored.getId(), AdministrativeAction.ACADEMY_UPDATED);
        order.verify(auditService)
                .recordAcademyAction(
                        ACTOR_ID, stored.getId(), AdministrativeAction.ACADEMY_DEACTIVATED);
        order.verify(auditService)
                .recordAcademyAction(
                        ACTOR_ID, stored.getId(), AdministrativeAction.ACADEMY_REACTIVATED);
    }

    @Test
    void throwsResourceNotFoundWhenAcademyDoesNotExistWithoutRecordingAudit() {
        UUID missingId = UUID.randomUUID();
        when(academyRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(missingId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Academia não encontrada.");
        assertThatThrownBy(
                        () ->
                                service.update(
                                        ACTOR_ID,
                                        missingId,
                                        new SaveAcademyCommand("A", null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deactivate(ACTOR_ID, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.reactivate(ACTOR_ID, missingId))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(auditService);
    }

    @Test
    void requiresActorForMutatingOperations() {
        assertThatThrownBy(
                        () -> service.create(null, new SaveAcademyCommand("A", null, null, null)))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.deactivate(null, UUID.randomUUID()))
                .isInstanceOf(NullPointerException.class);
        verifyNoInteractions(academyRepository, auditService);
    }
}
