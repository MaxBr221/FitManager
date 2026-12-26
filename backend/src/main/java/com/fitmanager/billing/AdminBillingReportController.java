package com.fitmanager.billing;

import com.fitmanager.security.RequirePlatformAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Relatórios comerciais consolidados reservados ao Administrador da Plataforma (SAAS-07). */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequirePlatformAdmin
@RequestMapping("/api/v1/admin/billing/reports")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Administração — Relatórios Comerciais",
        description =
                "Indicadores comerciais globais (MRR, inadimplência, churn e quebra por plano)"
                        + " sem dados pessoais (SAAS-07).")
public class AdminBillingReportController {

    private final BillingReportService reportService;

    public AdminBillingReportController(BillingReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Consultar resumo comercial global da plataforma")
    public CommercialReportResponse getSummary() {
        return reportService.getSummary();
    }
}
