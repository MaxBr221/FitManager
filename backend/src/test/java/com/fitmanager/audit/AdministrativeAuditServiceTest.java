package com.fitmanager.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BadRequestException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@Tag("unit")
class AdministrativeAuditServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-06T18:00:00Z");

    private final AdministrativeAuditEventRepository repository =
            mock(AdministrativeAuditEventRepository.class);
    private final AdministrativeAuditService service =
            new AdministrativeAuditService(repository, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));

    @Test
    void recordsAcademyAndMembershipActionsWithDeterministicTimestamp() {
        when(repository.saveAndFlush(any(AdministrativeAuditEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        UUID actorId = UUID.randomUUID();
        UUID academyId = UUID.randomUUID();
        UUID membershipId = UUID.randomUUID();

        service.recordAcademyAction(actorId, academyId, AdministrativeAction.ACADEMY_CREATED);
        service.recordMembershipAction(
                actorId,
                AuditOrigin.ACADEMY_SCOPE,
                academyId,
                membershipId,
                AdministrativeAction.PROFESSIONAL_DEACTIVATED);

        ArgumentCaptor<AdministrativeAuditEvent> captor =
                ArgumentCaptor.forClass(AdministrativeAuditEvent.class);
        verify(repository, times(2)).saveAndFlush(captor.capture());
        List<AdministrativeAuditEvent> events = captor.getAllValues();

        AdministrativeAuditEvent academyEvent = events.get(0);
        assertThat(academyEvent.getId()).isNotNull();
        assertThat(academyEvent.getOccurredAt()).isEqualTo(FIXED_NOW);
        assertThat(academyEvent.getActorUserId()).isEqualTo(actorId);
        assertThat(academyEvent.getOrigin()).isEqualTo(AuditOrigin.PLATFORM_ADMIN);
        assertThat(academyEvent.getAcademyId()).isEqualTo(academyId);
        assertThat(academyEvent.getAction()).isEqualTo(AdministrativeAction.ACADEMY_CREATED);
        assertThat(academyEvent.getTargetType()).isEqualTo(AuditTargetType.ACADEMY);
        assertThat(academyEvent.getTargetId()).isEqualTo(academyId);

        AdministrativeAuditEvent membershipEvent = events.get(1);
        assertThat(membershipEvent.getOrigin()).isEqualTo(AuditOrigin.ACADEMY_SCOPE);
        assertThat(membershipEvent.getAction())
                .isEqualTo(AdministrativeAction.PROFESSIONAL_DEACTIVATED);
        assertThat(membershipEvent.getTargetType()).isEqualTo(AuditTargetType.MEMBERSHIP);
        assertThat(membershipEvent.getTargetId()).isEqualTo(membershipId);
    }

    @Test
    void rejectsMissingMandatoryFields() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(
                        () ->
                                service.recordAcademyAction(
                                        null, id, AdministrativeAction.ACADEMY_UPDATED))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.recordAcademyAction(id, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(
                        () ->
                                service.recordMembershipAction(
                                        id,
                                        null,
                                        id,
                                        id,
                                        AdministrativeAction.PROFESSIONAL_LINKED))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void listsAcademyEventsNewestFirstAsPageResponse() {
        UUID academyId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        AdministrativeAuditEvent event =
                AdministrativeAuditEvent.record(
                        actorId,
                        AuditOrigin.PLATFORM_ADMIN,
                        academyId,
                        AdministrativeAction.ACADEMY_REACTIVATED,
                        AuditTargetType.ACADEMY,
                        academyId,
                        FIXED_NOW);
        Pageable expected =
                PageRequest.of(
                        1,
                        5,
                        Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        when(repository.findByAcademyId(academyId, expected))
                .thenReturn(new PageImpl<>(List.of(event), expected, 6));

        AdministrativeAuditEventPageResponse page = service.listByAcademy(academyId, 1, 5);

        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(5);
        assertThat(page.totalElements()).isEqualTo(6);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.items())
                .containsExactly(
                        new AdministrativeAuditEventResponse(
                                event.getId(),
                                FIXED_NOW,
                                actorId,
                                AuditOrigin.PLATFORM_ADMIN,
                                academyId,
                                AdministrativeAction.ACADEMY_REACTIVATED,
                                AuditTargetType.ACADEMY,
                                academyId));
    }

    @Test
    void rejectsOutOfBoundsPaginationArguments() {
        UUID academyId = UUID.randomUUID();
        assertThatThrownBy(() -> service.listByAcademy(academyId, -1, 20))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.listByAcademy(academyId, 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(
                        () ->
                                service.listByAcademy(
                                        academyId, 0, AdministrativeAuditService.MAX_PAGE_SIZE + 1))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(null, null, null, Integer.MAX_VALUE, 20))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void recordsWorkoutPlanAndUserActionsRejectsInvalidPairingsAndSearchesGlobally() {
        when(repository.saveAndFlush(any(AdministrativeAuditEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        UUID actorId = UUID.randomUUID();
        UUID academyId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        service.recordWorkoutPlanAction(
                actorId, academyId, planId, AdministrativeAction.WORKOUT_PLAN_RELEASED);
        service.recordUserAccountAction(actorId, userId, AdministrativeAction.USER_DEACTIVATED);

        ArgumentCaptor<AdministrativeAuditEvent> captor =
                ArgumentCaptor.forClass(AdministrativeAuditEvent.class);
        verify(repository, times(2)).saveAndFlush(captor.capture());

        AdministrativeAuditEvent planEvent = captor.getAllValues().get(0);
        assertThat(planEvent.getOrigin()).isEqualTo(AuditOrigin.ACADEMY_SCOPE);
        assertThat(planEvent.getAcademyId()).isEqualTo(academyId);
        assertThat(planEvent.getTargetType()).isEqualTo(AuditTargetType.WORKOUT_PLAN);
        assertThat(planEvent.getTargetId()).isEqualTo(planId);

        AdministrativeAuditEvent userEvent = captor.getAllValues().get(1);
        assertThat(userEvent.getOrigin()).isEqualTo(AuditOrigin.PLATFORM_ADMIN);
        assertThat(userEvent.getAcademyId()).isNull();
        assertThat(userEvent.getTargetType()).isEqualTo(AuditTargetType.USER);
        assertThat(userEvent.getTargetId()).isEqualTo(userId);

        assertThatThrownBy(
                        () ->
                                AdministrativeAuditEvent.record(
                                        actorId,
                                        AuditOrigin.ACADEMY_SCOPE,
                                        null,
                                        AdministrativeAction.USER_DEACTIVATED,
                                        AuditTargetType.USER,
                                        userId,
                                        FIXED_NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                AdministrativeAuditEvent.record(
                                        actorId,
                                        AuditOrigin.PLATFORM_ADMIN,
                                        academyId,
                                        AdministrativeAction.WORKOUT_PLAN_CREATED,
                                        AuditTargetType.WORKOUT_PLAN,
                                        planId,
                                        FIXED_NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () ->
                                AdministrativeAuditEvent.record(
                                        actorId,
                                        AuditOrigin.ACADEMY_SCOPE,
                                        academyId,
                                        AdministrativeAction.USER_DEACTIVATED,
                                        AuditTargetType.WORKOUT_PLAN,
                                        planId,
                                        FIXED_NOW))
                .isInstanceOf(IllegalArgumentException.class);

        when(repository.findAll(
                        any(org.springframework.data.jpa.domain.Specification.class),
                        any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(userEvent)));
        AdministrativeAuditEventPageResponse result =
                service.search(
                        null, AuditTargetType.USER, AdministrativeAction.USER_DEACTIVATED, 0, 20);
        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.items().getFirst().academyId()).isNull();
    }
}
