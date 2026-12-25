package com.fitmanager.assessment;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

/**
 * Payload HTTP das 11 circunferências corporais opcionais em centímetros (AVA-03).
 *
 * <p>{@code toString()} omite os valores numéricos para evitar vazamento de dados de saúde em logs
 * ({@code SEG-06}).
 */
public record BodyMeasurementsRequest(
        @DecimalMin(value = "0.0", inclusive = false, message = "Pescoço deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Pescoço deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Pescoço deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal neckCm,
        @DecimalMin(value = "0.0", inclusive = false, message = "Peitoral deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Peitoral deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Peitoral deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal chestCm,
        @DecimalMin(value = "0.0", inclusive = false, message = "Cintura deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Cintura deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Cintura deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal waistCm,
        @DecimalMin(value = "0.0", inclusive = false, message = "Abdômen deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Abdômen deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Abdômen deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal abdomenCm,
        @DecimalMin(value = "0.0", inclusive = false, message = "Quadril deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Quadril deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Quadril deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal hipCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Braço direito deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Braço direito deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Braço direito deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal rightArmCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Braço esquerdo deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Braço esquerdo deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Braço esquerdo deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal leftArmCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Coxa direita deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Coxa direita deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Coxa direita deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal rightThighCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Coxa esquerda deve ser maior que 0 cm.")
                @DecimalMax(value = "300.00", message = "Coxa esquerda deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Coxa esquerda deve ter no máximo 3 dígitos inteiros e 2 casas"
                                        + " decimais.")
                BigDecimal leftThighCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Panturrilha direita deve ser maior que 0 cm.")
                @DecimalMax(
                        value = "300.00",
                        message = "Panturrilha direita deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Panturrilha direita deve ter no máximo 3 dígitos inteiros e 2"
                                        + " casas decimais.")
                BigDecimal rightCalfCm,
        @DecimalMin(
                        value = "0.0",
                        inclusive = false,
                        message = "Panturrilha esquerda deve ser maior que 0 cm.")
                @DecimalMax(
                        value = "300.00",
                        message = "Panturrilha esquerda deve ser de até 300,00 cm.")
                @Digits(
                        integer = 3,
                        fraction = 2,
                        message =
                                "Panturrilha esquerda deve ter no máximo 3 dígitos inteiros e 2"
                                        + " casas decimais.")
                BigDecimal leftCalfCm) {

    public BodyMeasurements toBodyMeasurements() {
        return BodyMeasurements.builder()
                .neckCm(neckCm)
                .chestCm(chestCm)
                .waistCm(waistCm)
                .abdomenCm(abdomenCm)
                .hipCm(hipCm)
                .rightArmCm(rightArmCm)
                .leftArmCm(leftArmCm)
                .rightThighCm(rightThighCm)
                .leftThighCm(leftThighCm)
                .rightCalfCm(rightCalfCm)
                .leftCalfCm(leftCalfCm)
                .build();
    }

    @Override
    public String toString() {
        boolean hasValues =
                neckCm != null
                        || chestCm != null
                        || waistCm != null
                        || abdomenCm != null
                        || hipCm != null
                        || rightArmCm != null
                        || leftArmCm != null
                        || rightThighCm != null
                        || leftThighCm != null
                        || rightCalfCm != null
                        || leftCalfCm != null;
        return "BodyMeasurementsRequest[hasValues=" + hasValues + "]";
    }
}
