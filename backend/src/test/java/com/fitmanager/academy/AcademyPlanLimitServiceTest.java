package com.fitmanager.academy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@Tag("unit")
class AcademyPlanLimitServiceTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final AcademyPlanLimitService service = new AcademyPlanLimitService(jdbcTemplate);

    @Test
    void skipsCountSupplierWhenAcademyHasNoPlanOrUnlimitedLimit() {
        UUID academyId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        AtomicBoolean called = new AtomicBoolean(false);

        when(jdbcTemplate.query(
                        eq("SELECT plan_id FROM academies WHERE id = ? FOR UPDATE"),
                        any(RowMapper.class),
                        eq(academyId)))
                .thenReturn(List.of());

        assertThatCode(
                        () ->
                                service.checkCanActivateMember(
                                        academyId,
                                        MembershipRole.STUDENT,
                                        () -> {
                                            called.set(true);
                                            return 999;
                                        }))
                .doesNotThrowAnyException();
        assertThat(called).isFalse();

        when(jdbcTemplate.query(
                        eq("SELECT plan_id FROM academies WHERE id = ? FOR UPDATE"),
                        any(RowMapper.class),
                        eq(academyId)))
                .thenReturn(List.of(planId));
        when(jdbcTemplate.query(
                        anyString(), any(RowMapper.class), eq(planId)))
                .thenReturn(
                        List.of(
                                new AcademyPlanLimitService.PlanLimitSnapshot(
                                        "Enterprise", null, null, null)));

        assertThatCode(
                        () ->
                                service.checkCanActivateCustomExercise(
                                        academyId,
                                        () -> {
                                            called.set(true);
                                            return 999;
                                        }))
                .doesNotThrowAnyException();
        assertThat(called).isFalse();
    }

    @Test
    void blocksWhenPostLockCountReachesPlanLimit() {
        UUID academyId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();

        when(jdbcTemplate.query(
                        eq("SELECT plan_id FROM academies WHERE id = ? FOR UPDATE"),
                        any(RowMapper.class),
                        eq(academyId)))
                .thenReturn(List.of(planId));
        when(jdbcTemplate.query(
                        anyString(), any(RowMapper.class), eq(planId)))
                .thenReturn(
                        List.of(
                                new AcademyPlanLimitService.PlanLimitSnapshot(
                                        "Mini", 2, 1, 1)));

        assertThatCode(
                        () ->
                                service.checkCanActivateMember(
                                        academyId, MembershipRole.STUDENT, () -> 1))
                .doesNotThrowAnyException();
        assertThatThrownBy(
                        () ->
                                service.checkCanActivateMember(
                                        academyId, MembershipRole.STUDENT, () -> 2))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("alunos ativos");
        assertThatThrownBy(
                        () ->
                                service.checkCanActivateMember(
                                        academyId, MembershipRole.PROFESSIONAL, () -> 1))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("profissionais ativos");
        assertThatThrownBy(() -> service.checkCanActivateCustomExercise(academyId, () -> 1))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("exercícios personalizados ativos");
    }
}
