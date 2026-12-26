package com.fitmanager.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Utilitário compartilhado de limpeza para testes de integração, preservando os exercícios padrão
 * semeados pela migration V11 em execuções que compartilham o container PostgreSQL.
 */
public final class TestDatabaseCleaner {

    private static final String V11_SEED_UUID_PREFIX = "10000000-0000-4000-8000-%";
    private static final String V22_PLAN_SEED_UUID_PREFIX = "20000000-0000-4000-8000-%";

    private TestDatabaseCleaner() {}

    public static void cleanPreservingSeededStandardLibrary(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.update("DELETE FROM assistant_suggestion_events");
        jdbcTemplate.update("DELETE FROM assistant_suggestions");
        jdbcTemplate.update("DELETE FROM exercise_requests");
        jdbcTemplate.update("DELETE FROM exercise_video_assets");
        jdbcTemplate.update("DELETE FROM executed_sets");
        jdbcTemplate.update("DELETE FROM executed_exercises");
        jdbcTemplate.update("DELETE FROM workout_sessions");
        jdbcTemplate.update("DELETE FROM prescribed_exercises");
        jdbcTemplate.update("DELETE FROM workout_days");
        jdbcTemplate.update("DELETE FROM workout_plans");
        jdbcTemplate.update(
                "DELETE FROM exercises WHERE academy_id IS NOT NULL OR id::text NOT LIKE ?",
                V11_SEED_UUID_PREFIX);
        jdbcTemplate.update("DELETE FROM assessments");
        jdbcTemplate.update("DELETE FROM students");
        jdbcTemplate.update("DELETE FROM reminders");
        jdbcTemplate.update("DELETE FROM notification_email_outbox");
        jdbcTemplate.update("DELETE FROM notifications");
        jdbcTemplate.update("DELETE FROM administrative_audit_events");
        jdbcTemplate.update("DELETE FROM revoked_access_tokens");
        jdbcTemplate.update("DELETE FROM password_reset_tokens");
        jdbcTemplate.update("DELETE FROM activation_tokens");
        jdbcTemplate.update("DELETE FROM academy_memberships");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM billing_webhook_events");
        jdbcTemplate.update("DELETE FROM subscriptions");
        jdbcTemplate.update("DELETE FROM academies");
        jdbcTemplate.update(
                "DELETE FROM plans WHERE id::text NOT LIKE ?", V22_PLAN_SEED_UUID_PREFIX);
    }
}
