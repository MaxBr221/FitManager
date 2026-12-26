package com.fitmanager.academy;

import com.fitmanager.common.validation.DomainText;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Payload para criação e atualização de planos SaaS globais pelo Administrador da Plataforma. */
public record SavePlanRequest(
        @NotBlank(message = "Código do plano é obrigatório.")
                @Size(
                        max = Plan.MAX_CODE_LENGTH,
                        message = "Código do plano deve ter no máximo 40 caracteres.")
                String code,
        @NotBlank(message = "Nome do plano é obrigatório.")
                @Size(
                        max = Plan.MAX_NAME_LENGTH,
                        message = "Nome do plano deve ter no máximo 120 caracteres.")
                String name,
        @Size(
                        max = Plan.MAX_DESCRIPTION_LENGTH,
                        message = "Descrição do plano deve ter no máximo 500 caracteres.")
                String description,
        @NotNull(message = "Valor mensal do plano é obrigatório.")
                @DecimalMin(
                        value = "0.00",
                        message = "Valor mensal do plano não pode ser negativo.")
                @DecimalMax(
                        value = "99999999.99",
                        message = "Valor mensal do plano excede o máximo permitido.")
                @Digits(
                        integer = 8,
                        fraction = 2,
                        message = "Valor mensal deve ter até 8 dígitos inteiros e 2 decimais.")
                BigDecimal monthlyPriceBrl,
        @Min(value = 0, message = "Limite de alunos ativos não pode ser negativo.")
                Integer maxActiveStudents,
        @Min(value = 0, message = "Limite de profissionais ativos não pode ser negativo.")
                Integer maxActiveProfessionals,
        @Min(value = 0, message = "Limite de exercícios personalizados não pode ser negativo.")
                Integer maxCustomExercises) {

    public SavePlanRequest {
        code = DomainText.normalizeOptional(code);
        name = DomainText.normalizeOptional(name);
        description = DomainText.normalizeOptional(description);
    }

    public SavePlanCommand toCommand() {
        return new SavePlanCommand(
                code,
                name,
                description,
                monthlyPriceBrl,
                maxActiveStudents,
                maxActiveProfessionals,
                maxCustomExercises);
    }
}
