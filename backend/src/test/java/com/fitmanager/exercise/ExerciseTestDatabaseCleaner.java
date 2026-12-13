package com.fitmanager.exercise;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Limpeza local para testes de integração de exercícios preservando os itens semeados pela
 * migration V11 em execuções que compartilham o container PostgreSQL.
 */
final class ExerciseTestDatabaseCleaner {

    private static final String V11_SEED_UUID_PREFIX = "10000000-0000-4000-8000-%";

    private ExerciseTestDatabaseCleaner() {}

    static void cleanPreservingSeededStandardLibrary(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.update(
                "DELETE FROM exercises WHERE academy_id IS NOT NULL OR id::text NOT LIKE ?",
                V11_SEED_UUID_PREFIX);
        jdbcTemplate.update("DELETE FROM students");
        jdbcTemplate.update("DELETE FROM administrative_audit_events");
        jdbcTemplate.update("DELETE FROM activation_tokens");
        jdbcTemplate.update("DELETE FROM academy_memberships");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM academies");
    }
}
