package com.fitmanager.common.tenancy;

import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import java.util.Objects;
import java.util.UUID;

/** Regras centrais de isolamento entre academias e proteção de recursos globais compartilhados. */
public final class AcademyIsolationPolicy {

    private AcademyIsolationPolicy() {}

    public static void requirePrivateAccess(AcademyScope scope, UUID resourceAcademyId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (!scope.academyId().equals(resourceAcademyId)) {
            // Retorna 404 uniforme para evitar enumeração de recursos privados entre academias.
            throw new ResourceNotFoundException("Recurso não encontrado.");
        }
    }

    public static void requireReadableSharedOrOwned(AcademyScope scope, UUID resourceAcademyId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (resourceAcademyId == null) {
            return;
        }
        requirePrivateAccess(scope, resourceAcademyId);
    }

    public static void requireMutableOwned(AcademyScope scope, UUID resourceAcademyId) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (resourceAcademyId == null) {
            throw new ForbiddenException(
                    "Recurso global compartilhado não pode ser alterado pela academia.");
        }
        requirePrivateAccess(scope, resourceAcademyId);
    }
}
