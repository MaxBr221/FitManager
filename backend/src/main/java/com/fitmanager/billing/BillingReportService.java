package com.fitmanager.billing;

import com.fitmanager.academy.Plan;
import com.fitmanager.academy.PlanRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serviço somente leitura para geração de relatórios comerciais globais sem PII (SAAS-07). */
@Service
@Transactional(readOnly = true)
public class BillingReportService {

    private final SubscriptionRepository subscriptionRepository;
    private final PlanRepository planRepository;
    private final Clock clock;

    public BillingReportService(
            SubscriptionRepository subscriptionRepository,
            PlanRepository planRepository,
            Clock clock) {
        this.subscriptionRepository =
                Objects.requireNonNull(
                        subscriptionRepository, "subscriptionRepository não pode ser nulo.");
        this.planRepository =
                Objects.requireNonNull(planRepository, "planRepository não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public CommercialReportResponse getSummary() {
        List<Subscription> all = subscriptionRepository.findAll();
        Map<UUID, Plan> plansById =
                planRepository.findAll().stream()
                        .collect(Collectors.toMap(Plan::getId, Function.identity()));
        return CommercialReportCalculator.calculate(all, plansById, Instant.now(clock));
    }
}
