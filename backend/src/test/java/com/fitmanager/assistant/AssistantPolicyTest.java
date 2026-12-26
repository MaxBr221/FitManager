package com.fitmanager.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AssistantPolicyTest {

    @Test
    void enforcesRoleMatrixAndPrivateObservationsBoundary() {
        AcademyScope proScope =
                new AcademyScope(UUID.randomUUID(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope studentScope =
                new AcademyScope(UUID.randomUUID(), Set.of(MembershipRole.STUDENT));

        assertThat(
                        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                proScope, AssistantUseCase.HISTORY_SUMMARY, false))
                .isFalse();
        assertThat(
                        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                proScope, AssistantUseCase.RECORD_TRENDS, false))
                .isFalse();
        assertThat(
                        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                proScope, AssistantUseCase.REVIEW_SUGGESTIONS, false))
                .isFalse();

        // Aluno vê apenas o próprio resumo, sempre ocultando observações privadas
        assertThat(
                        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                studentScope, AssistantUseCase.HISTORY_SUMMARY, true))
                .isTrue();
        assertThatThrownBy(
                        () ->
                                AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                        studentScope, AssistantUseCase.HISTORY_SUMMARY, false))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                        studentScope, AssistantUseCase.RECORD_TRENDS, true))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(
                        () ->
                                AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                                        studentScope, AssistantUseCase.REVIEW_SUGGESTIONS, true))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(AssistantAccessPolicy::forbidPlatformAdminWithoutAcademyScope)
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void enforcesWindowBoundsSafetyGuardAndZeroCostDefaults() {
        assertThat(AssistantAccessPolicy.normalizeWindowDays(null, 30)).isEqualTo(30);
        assertThat(AssistantAccessPolicy.normalizeWindowDays(90, 30)).isEqualTo(90);
        assertThatThrownBy(() -> AssistantAccessPolicy.normalizeWindowDays(3, 30))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> AssistantAccessPolicy.normalizeWindowDays(181, 30))
                .isInstanceOf(BusinessRuleException.class);

        AssistantSafetyGuard.assertSafeGeneratedText(
                "Volume semanal estável nas últimas 4 semanas. Avalie progressão gradual.");
        assertThatThrownBy(
                        () ->
                                AssistantSafetyGuard.assertSafeGeneratedText(
                                        "Emito diagnóstico médico de tendinite."))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(
                        AssistantSafetyGuard.requiresExplicitHumanApproval(
                                AssistantUseCase.REVIEW_SUGGESTIONS))
                .isTrue();

        AssistantProperties defaults =
                new AssistantProperties(false, "LOCAL_DETERMINISTIC", 30, 3);
        assertThat(defaults.externalProviderEnabled()).isFalse();
        assertThatThrownBy(() -> new AssistantProperties(true, "LOCAL_DETERMINISTIC", 30, 3))
                .isInstanceOf(IllegalArgumentException.class);

        NoOpAssistantSummaryEnhancer enhancer = new NoOpAssistantSummaryEnhancer();
        assertThat(enhancer.providerName()).isEqualTo(AssistantProperties.LOCAL_PROVIDER);
        assertThat(enhancer.enhance(AssistantUseCase.HISTORY_SUMMARY, "Resumo"))
                .isEmpty();
    }
}
