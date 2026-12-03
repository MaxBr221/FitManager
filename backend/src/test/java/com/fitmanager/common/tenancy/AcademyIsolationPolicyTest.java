package com.fitmanager.common.tenancy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AcademyIsolationPolicyTest {

    private static final UUID ACADEMY_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ACADEMY_B = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final AcademyScope SCOPE_A =
            new AcademyScope(ACADEMY_A, Set.of(MembershipRole.PROFESSIONAL));

    @Test
    void allowsPrivateAccessWhenResourceBelongsToActiveAcademy() {
        assertThatCode(() -> AcademyIsolationPolicy.requirePrivateAccess(SCOPE_A, ACADEMY_A))
                .doesNotThrowAnyException();
    }

    @Test
    void throwsNotFoundWithoutLeakingExistenceWhenPrivateResourceBelongsToAnotherAcademy() {
        assertThatThrownBy(() -> AcademyIsolationPolicy.requirePrivateAccess(SCOPE_A, ACADEMY_B))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");
    }

    @Test
    void throwsNotFoundWhenPrivateResourceHasNullAcademyId() {
        assertThatThrownBy(() -> AcademyIsolationPolicy.requirePrivateAccess(SCOPE_A, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");
    }

    @Test
    void allowsReadingGlobalSharedResourceAndOwnPrivateResource() {
        assertThatCode(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        SCOPE_A, null))
                .doesNotThrowAnyException();
        assertThatCode(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        SCOPE_A, ACADEMY_A))
                .doesNotThrowAnyException();
    }

    @Test
    void throwsNotFoundWhenReadingPrivateResourceFromAnotherAcademyInSharedCatalog() {
        assertThatThrownBy(
                        () ->
                                AcademyIsolationPolicy.requireReadableSharedOrOwned(
                                        SCOPE_A, ACADEMY_B))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");
    }

    @Test
    void allowsMutatingOwnPrivateResource() {
        assertThatCode(() -> AcademyIsolationPolicy.requireMutableOwned(SCOPE_A, ACADEMY_A))
                .doesNotThrowAnyException();
    }

    @Test
    void throwsForbiddenWhenAcademyAttemptsToMutateGlobalSharedResource() {
        assertThatThrownBy(() -> AcademyIsolationPolicy.requireMutableOwned(SCOPE_A, null))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Recurso global compartilhado não pode ser alterado pela academia.");
    }

    @Test
    void throwsNotFoundWhenMutatingResourceOwnedByAnotherAcademy() {
        assertThatThrownBy(() -> AcademyIsolationPolicy.requireMutableOwned(SCOPE_A, ACADEMY_B))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Recurso não encontrado.");
    }
}
