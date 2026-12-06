package com.fitmanager.identity;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.academy.AcademyResponse;
import com.fitmanager.common.exception.ForbiddenException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Visão administrativa consolidada da academia para profissionais e administração global. */
@Service
@Transactional(readOnly = true)
public class AcademyOverviewService {

    private final AcademyRepository academyRepository;
    private final UserAcademyMembershipRepository membershipRepository;
    private final Clock clock;

    public AcademyOverviewService(
            AcademyRepository academyRepository,
            UserAcademyMembershipRepository membershipRepository,
            Clock clock) {
        this.academyRepository = academyRepository;
        this.membershipRepository = membershipRepository;
        this.clock = clock;
    }

    public AcademyOverviewResponse getOverviewInAcademy(AcademyScope scope) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        if (!scope.hasRole(MembershipRole.PROFESSIONAL)) {
            throw new ForbiddenException(
                    "Apenas profissionais ativos da academia podem consultar a visão"
                            + " administrativa.");
        }
        return buildOverview(scope.academyId());
    }

    public AcademyOverviewResponse getOverviewByPlatformAdmin(
            boolean platformAdmin, UUID academyId) {
        if (!platformAdmin) {
            throw new ForbiddenException(
                    "Apenas administrador da plataforma pode consultar a visão administrativa"
                            + " por este acesso.");
        }
        Objects.requireNonNull(academyId, "academyId não pode ser nulo.");
        return buildOverview(academyId);
    }

    private AcademyOverviewResponse buildOverview(UUID academyId) {
        Academy academy =
                academyRepository
                        .findById(academyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Academia não encontrada."));
        List<MembershipAggregateRow> rows = membershipRepository.aggregateByAcademyId(academyId);
        return new AcademyOverviewResponse(
                AcademyResponse.from(academy),
                summarizeRole(rows, MembershipRole.PROFESSIONAL),
                summarizeRole(rows, MembershipRole.STUDENT),
                Instant.now(clock));
    }

    private static RoleMembershipSummary summarizeRole(
            List<MembershipAggregateRow> rows, MembershipRole targetRole) {
        long active = 0;
        long inactive = 0;
        long pendingActivation = 0;
        for (MembershipAggregateRow row : rows) {
            if (row.role() != targetRole) {
                continue;
            }
            if (row.active()) {
                active += row.total();
                if (row.userStatus() == UserStatus.PENDING_ACTIVATION) {
                    pendingActivation += row.total();
                }
            } else {
                inactive += row.total();
            }
        }
        return new RoleMembershipSummary(active + inactive, active, inactive, pendingActivation);
    }
}
