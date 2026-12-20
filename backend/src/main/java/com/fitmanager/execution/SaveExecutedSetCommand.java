package com.fitmanager.execution;

import java.math.BigDecimal;

/** Comando para registrar ou atualizar uma Série Executada. */
public record SaveExecutedSetCommand(
        Integer performedReps, BigDecimal performedLoadKg, boolean completed, String notes) {}
