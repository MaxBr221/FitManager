package com.fitmanager.billing;

import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequirePlatformAdmin;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Gestão global de assinaturas SaaS reservada ao Administrador da Plataforma (SAAS-06). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/subscriptions")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração — Assinaturas",
        description = "Criação, consulta e cancelamento global de assinaturas SaaS (SAAS-06).")
public class AdminSubscriptionController {

    private final SubscriptionService subscriptionService;

    public AdminSubscriptionController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @PostMapping
    @Operation(summary = "Abrir nova assinatura SaaS para uma academia")
    public ResponseEntity<SubscriptionResponse> create(
            @Valid @RequestBody CreateSubscriptionRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        SubscriptionResponse created =
                subscriptionService.createSubscription(
                        actorId(authenticatedUser), request.academyId(), request.planId());
        URI location =
                ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{subscriptionId}")
                        .buildAndExpand(created.id())
                        .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Listar assinaturas SaaS paginadas")
    public SubscriptionPageResponse list(
            @RequestParam(required = false) UUID academyId,
            @RequestParam(required = false) SubscriptionStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(SubscriptionService.MAX_PAGE_SIZE) int size) {
        return subscriptionService.list(academyId, status, page, size);
    }

    @GetMapping("/{subscriptionId}")
    @Operation(summary = "Consultar assinatura SaaS por identificador")
    public SubscriptionResponse getById(@PathVariable UUID subscriptionId) {
        return subscriptionService.getById(subscriptionId);
    }

    @PatchMapping("/{subscriptionId}/cancel")
    @Operation(summary = "Cancelar assinatura SaaS preservando dados e histórico da academia")
    public SubscriptionResponse cancel(
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody(required = false) CancelSubscriptionRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        String reason = request != null ? request.reason() : null;
        return subscriptionService.cancel(actorId(authenticatedUser), subscriptionId, reason);
    }

    @PatchMapping("/{subscriptionId}/mark-past-due")
    @Operation(summary = "Marcar assinatura como inadimplente preservando acesso com alerta (SAAS-07)")
    public SubscriptionResponse markPastDue(
            @PathVariable UUID subscriptionId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return subscriptionService.markPastDue(actorId(authenticatedUser), subscriptionId);
    }

    @PatchMapping("/{subscriptionId}/confirm-payment")
    @Operation(
            summary =
                    "Confirmar pagamento manualmente, ativar assinatura e sincronizar plano"
                            + " (SAAS-07)")
    public SubscriptionResponse confirmPayment(
            @PathVariable UUID subscriptionId,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return subscriptionService.confirmPaymentManual(
                actorId(authenticatedUser), subscriptionId);
    }

    @PostMapping("/expire-overdue")
    @Operation(summary = "Expirar assinaturas inadimplentes após o período de tolerância (SAAS-07)")
    public ExpireOverdueSubscriptionsResponse expireOverdue(
            @RequestParam(defaultValue = "15") @Min(1) @Max(90) int graceDays,
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return subscriptionService.expireOverduePastDue(actorId(authenticatedUser), graceDays);
    }

    private static UUID actorId(AuthenticatedUser authenticatedUser) {
        return SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser)
                .getUserId();
    }
}
