package com.fitmanager.identity;

import com.fitmanager.academy.AcademyResponse;
import java.time.Instant;
import java.util.Objects;

/** Visão administrativa consolidada de uma academia com contadores agregados de vínculos. */
public record AcademyOverviewResponse(
        AcademyResponse academy,
        RoleMembershipSummary professionals,
        RoleMembershipSummary students,
        Instant generatedAt) {

    public AcademyOverviewResponse {
        Objects.requireNonNull(academy, "academy não pode ser nulo.");
        Objects.requireNonNull(professionals, "professionals não pode ser nulo.");
        Objects.requireNonNull(students, "students não pode ser nulo.");
        Objects.requireNonNull(generatedAt, "generatedAt não pode ser nulo.");
    }
}
