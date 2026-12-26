package com.fitmanager.assistant;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calcula tendências objetivas e determinísticas nos registros de treino do aluno para análise do
 * profissional (IA-03, ADR-0003).
 */
@Service
@Transactional(readOnly = true)
public class AssistantTrendsService {

    private static final int MAX_EXERCISE_TRENDS = 20;

    private final JdbcTemplate jdbcTemplate;
    private final StudentRepository studentRepository;
    private final AssistantProperties properties;
    private final Clock clock;

    public AssistantTrendsService(
            JdbcTemplate jdbcTemplate,
            StudentRepository studentRepository,
            AssistantProperties properties,
            Clock clock) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public StudentTrendsResponse analyzeForProfessional(
            AcademyScope scope, UUID studentId, Integer requestedWindowDays) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.RECORD_TRENDS, false);
        Student student =
                studentRepository
                        .findByIdAndAcademyId(studentId, scope.academyId())
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));

        int windowDays =
                AssistantAccessPolicy.normalizeWindowDays(
                        requestedWindowDays, properties.defaultWindowDays());
        Instant now = Instant.now(clock);
        Instant windowStart = now.minus(windowDays, ChronoUnit.DAYS);
        Instant midpoint =
                windowStart.plus(
                        Math.max(1L, ChronoUnit.MILLIS.between(windowStart, now) / 2L),
                        ChronoUnit.MILLIS);

        Timestamp startTs = Timestamp.from(windowStart);
        Timestamp midTs = Timestamp.from(midpoint);
        Timestamp endTs = Timestamp.from(now);

        long prevSessions =
                countCompletedSessions(scope.academyId(), student.getId(), startTs, midTs, false);
        long currSessions =
                countCompletedSessions(scope.academyId(), student.getId(), midTs, endTs, true);
        long totalSessions = prevSessions + currSessions;
        int minRequired = properties.minSessionsForTrends();
        boolean sufficient = totalSessions >= minRequired;

        BigDecimal prevVolume =
                sumCompletedVolume(scope.academyId(), student.getId(), startTs, midTs, false);
        BigDecimal currVolume =
                sumCompletedVolume(scope.academyId(), student.getId(), midTs, endTs, true);

        StudentTrendsResponse.MetricTrend adherenceTrend =
                AssistantTrendsCalculator.calculateMetricTrend(
                        BigDecimal.valueOf(prevSessions),
                        BigDecimal.valueOf(currSessions),
                        sufficient);
        StudentTrendsResponse.MetricTrend volumeTrend =
                AssistantTrendsCalculator.calculateMetricTrend(prevVolume, currVolume, sufficient);

        List<StudentTrendsResponse.ExerciseLoadTrend> exerciseTrends =
                sufficient
                        ? fetchExerciseLoadTrends(
                                scope.academyId(), student.getId(), startTs, midTs, endTs)
                        : List.of();

        String summary =
                AssistantTrendsCalculator.buildSummaryText(
                        windowDays,
                        totalSessions,
                        minRequired,
                        adherenceTrend,
                        volumeTrend,
                        exerciseTrends);
        AssistantSafetyGuard.assertSafeGeneratedText(summary);

        return new StudentTrendsResponse(
                student.getId(),
                windowDays,
                windowStart,
                now,
                totalSessions,
                minRequired,
                adherenceTrend,
                volumeTrend,
                exerciseTrends,
                summary,
                AssistantAccessPolicy.ANALYTICAL_DISCLAIMER,
                now);
    }

    private long countCompletedSessions(
            UUID academyId, UUID studentId, Timestamp from, Timestamp to, boolean inclusiveEnd) {
        String op = inclusiveEnd ? "<=" : "<";
        Long count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM workout_sessions"
                                + " WHERE academy_id = ? AND student_id = ?"
                                + " AND status = 'COMPLETED'"
                                + " AND started_at >= ? AND started_at "
                                + op
                                + " ?",
                        Long.class,
                        academyId,
                        studentId,
                        from,
                        to);
        return count == null ? 0L : count;
    }

    private BigDecimal sumCompletedVolume(
            UUID academyId, UUID studentId, Timestamp from, Timestamp to, boolean inclusiveEnd) {
        String op = inclusiveEnd ? "<=" : "<";
        BigDecimal sum =
                jdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(COALESCE(es.performed_reps, 0)"
                                + " * COALESCE(es.performed_load_kg, 0)), 0)"
                                + " FROM executed_sets es"
                                + " JOIN executed_exercises ee"
                                + "   ON ee.id = es.executed_exercise_id AND ee.academy_id = es.academy_id"
                                + " JOIN workout_sessions ws"
                                + "   ON ws.id = ee.workout_session_id AND ws.academy_id = ee.academy_id"
                                + " WHERE ws.academy_id = ? AND ws.student_id = ?"
                                + " AND ws.status = 'COMPLETED'"
                                + " AND ee.status <> 'SKIPPED'"
                                + " AND es.completed = TRUE"
                                + " AND ws.started_at >= ? AND ws.started_at "
                                + op
                                + " ?",
                        BigDecimal.class,
                        academyId,
                        studentId,
                        from,
                        to);
        return AssistantTrendsCalculator.scale(sum);
    }

    private List<StudentTrendsResponse.ExerciseLoadTrend> fetchExerciseLoadTrends(
            UUID academyId, UUID studentId, Timestamp startTs, Timestamp midTs, Timestamp endTs) {
        return jdbcTemplate.query(
                "SELECT e.id, e.name,"
                        + " MAX(CASE WHEN ws.started_at < ? THEN es.performed_load_kg END) AS prev_max,"
                        + " MAX(CASE WHEN ws.started_at >= ? THEN es.performed_load_kg END) AS curr_max"
                        + " FROM executed_sets es"
                        + " JOIN executed_exercises ee"
                        + "   ON ee.id = es.executed_exercise_id AND ee.academy_id = es.academy_id"
                        + " JOIN workout_sessions ws"
                        + "   ON ws.id = ee.workout_session_id AND ws.academy_id = ee.academy_id"
                        + " JOIN exercises e ON e.id = ee.exercise_id"
                        + " WHERE ws.academy_id = ? AND ws.student_id = ?"
                        + " AND ws.status = 'COMPLETED'"
                        + " AND ee.status <> 'SKIPPED'"
                        + " AND es.completed = TRUE"
                        + " AND es.performed_load_kg > 0"
                        + " AND ws.started_at >= ? AND ws.started_at <= ?"
                        + " AND (e.academy_id IS NULL OR e.academy_id = ?)"
                        + " GROUP BY e.id, e.name"
                        + " HAVING MAX(CASE WHEN ws.started_at < ? THEN es.performed_load_kg END) IS NOT NULL"
                        + "    AND MAX(CASE WHEN ws.started_at >= ? THEN es.performed_load_kg END) IS NOT NULL"
                        + " ORDER BY e.name ASC, e.id ASC"
                        + " LIMIT ?",
                (rs, rowNum) -> {
                    BigDecimal prev = AssistantTrendsCalculator.scale(rs.getBigDecimal(3));
                    BigDecimal curr = AssistantTrendsCalculator.scale(rs.getBigDecimal(4));
                    StudentTrendsResponse.MetricTrend metric =
                            AssistantTrendsCalculator.calculateMetricTrend(prev, curr, true);
                    return new StudentTrendsResponse.ExerciseLoadTrend(
                            rs.getObject(1, UUID.class),
                            rs.getString(2),
                            metric.direction(),
                            metric.previousValue(),
                            metric.currentValue(),
                            metric.deltaValue(),
                            metric.deltaPercent());
                },
                midTs,
                midTs,
                academyId,
                studentId,
                startTs,
                endTs,
                academyId,
                midTs,
                midTs,
                MAX_EXERCISE_TRENDS);
    }
}
