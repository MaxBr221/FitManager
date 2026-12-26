package com.fitmanager.assistant;

import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera resumos factuais e determinísticos (custo \$0) do histórico de treinos e avaliações do aluno
 * para análise do profissional ou visualização própria do aluno (IA-02, ADR-0003).
 */
@Service
@Transactional(readOnly = true)
public class AssistantHistorySummaryService {

    private static final BigDecimal ZERO_KG = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final JdbcTemplate jdbcTemplate;
    private final StudentRepository studentRepository;
    private final AssistantProperties properties;
    private final AssistantSummaryEnhancer enhancer;
    private final Clock clock;

    public AssistantHistorySummaryService(
            JdbcTemplate jdbcTemplate,
            StudentRepository studentRepository,
            AssistantProperties properties,
            AssistantSummaryEnhancer enhancer,
            Clock clock) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate não pode ser nulo.");
        this.studentRepository =
                Objects.requireNonNull(studentRepository, "studentRepository não pode ser nulo.");
        this.properties = Objects.requireNonNull(properties, "properties não pode ser nulo.");
        this.enhancer = Objects.requireNonNull(enhancer, "enhancer não pode ser nulo.");
        this.clock = Objects.requireNonNull(clock, "clock não pode ser nulo.");
    }

    public StudentHistorySummaryResponse summarizeForProfessional(
            AcademyScope scope, UUID studentId, Integer requestedWindowDays) {
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        Objects.requireNonNull(studentId, "studentId não pode ser nulo.");
        boolean hidePrivate =
                AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                        scope, AssistantUseCase.HISTORY_SUMMARY, false);
        Student student =
                studentRepository
                        .findByIdAndAcademyId(studentId, scope.academyId())
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
        return buildSummary(scope.academyId(), student.getId(), requestedWindowDays, hidePrivate);
    }

    public StudentHistorySummaryResponse summarizeForOwnStudent(
            UUID userId, AcademyScope scope, Integer requestedWindowDays) {
        Objects.requireNonNull(userId, "userId não pode ser nulo.");
        Objects.requireNonNull(scope, "scope não pode ser nulo.");
        AssistantAccessPolicy.enforceAndShouldHidePrivateObservations(
                scope, AssistantUseCase.HISTORY_SUMMARY, true);
        Student student =
                studentRepository
                        .findByUserIdAndAcademyId(userId, scope.academyId())
                        .orElseThrow(() -> new ResourceNotFoundException("Aluno não encontrado."));
        return buildSummary(scope.academyId(), student.getId(), requestedWindowDays, true);
    }

    private StudentHistorySummaryResponse buildSummary(
            UUID academyId, UUID studentId, Integer requestedWindowDays, boolean hidePrivate) {
        int windowDays =
                AssistantAccessPolicy.normalizeWindowDays(
                        requestedWindowDays, properties.defaultWindowDays());
        Instant now = Instant.now(clock);
        Instant windowStart = now.minus(windowDays, ChronoUnit.DAYS);
        Timestamp startTs = Timestamp.from(windowStart);
        Timestamp endTs = Timestamp.from(now);
        LocalDate endDate = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate startDate = endDate.minusDays(windowDays - 1L);

        SessionCounts counts = fetchSessionCounts(academyId, studentId, startTs, endTs);
        SetTotals setTotals = fetchSetTotals(academyId, studentId, startTs, endTs);
        long assessmentsCount =
                queryLong(
                        "SELECT COUNT(*) FROM assessments"
                                + " WHERE academy_id = ? AND student_id = ?"
                                + " AND assessed_on >= ? AND assessed_on <= ?",
                        academyId,
                        studentId,
                        Date.valueOf(startDate),
                        Date.valueOf(endDate));
        long pendingRequests =
                queryLong(
                        "SELECT COUNT(*) FROM exercise_requests"
                                + " WHERE academy_id = ? AND student_id = ?"
                                + " AND status = 'PENDING'",
                        academyId,
                        studentId);

        LatestAssessment latest =
                fetchLatestAssessment(
                        academyId,
                        studentId,
                        Date.valueOf(startDate),
                        Date.valueOf(endDate),
                        hidePrivate);
        String latestSummary = formatLatestAssessment(latest);
        boolean includePrivate = !hidePrivate && latest != null && latest.observations() != null;
        String privateNote = includePrivate ? latest.observations() : null;

        String deterministicText =
                buildDeterministicText(
                        windowDays,
                        counts,
                        setTotals,
                        assessmentsCount,
                        pendingRequests,
                        latestSummary,
                        !hidePrivate);
        String finalText =
                enhancer.enhance(AssistantUseCase.HISTORY_SUMMARY, deterministicText)
                        .filter(s -> !s.isBlank())
                        .orElse(deterministicText);
        AssistantSafetyGuard.assertSafeGeneratedText(finalText);

        return new StudentHistorySummaryResponse(
                studentId,
                windowDays,
                windowStart,
                now,
                counts.completed(),
                counts.cancelled(),
                counts.inProgress(),
                setTotals.completedSets(),
                setTotals.totalVolumeKg(),
                assessmentsCount,
                pendingRequests,
                latestSummary,
                includePrivate,
                privateNote,
                finalText,
                AssistantAccessPolicy.ANALYTICAL_DISCLAIMER,
                enhancer.providerName(),
                now);
    }

    private SessionCounts fetchSessionCounts(
            UUID academyId, UUID studentId, Timestamp startTs, Timestamp endTs) {
        return jdbcTemplate.queryForObject(
                "SELECT"
                        + " COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0),"
                        + " COALESCE(SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END), 0),"
                        + " COALESCE(SUM(CASE WHEN status = 'IN_PROGRESS' THEN 1 ELSE 0 END), 0)"
                        + " FROM workout_sessions"
                        + " WHERE academy_id = ? AND student_id = ?"
                        + " AND started_at >= ? AND started_at <= ?",
                (rs, rowNum) ->
                        new SessionCounts(rs.getLong(1), rs.getLong(2), rs.getLong(3)),
                academyId,
                studentId,
                startTs,
                endTs);
    }

    private SetTotals fetchSetTotals(
            UUID academyId, UUID studentId, Timestamp startTs, Timestamp endTs) {
        return jdbcTemplate.queryForObject(
                "SELECT"
                        + " COUNT(es.id),"
                        + " COALESCE(SUM(COALESCE(es.performed_reps, 0)"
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
                        + " AND ws.started_at >= ? AND ws.started_at <= ?",
                (rs, rowNum) -> {
                    BigDecimal rawVolume = rs.getBigDecimal(2);
                    BigDecimal volume =
                            rawVolume == null
                                    ? ZERO_KG
                                    : rawVolume.setScale(2, RoundingMode.HALF_UP);
                    return new SetTotals(rs.getLong(1), volume);
                },
                academyId,
                studentId,
                startTs,
                endTs);
    }

    private LatestAssessment fetchLatestAssessment(
            UUID academyId,
            UUID studentId,
            Date startDate,
            Date endDate,
            boolean hidePrivate) {
        String observationsColumn = hidePrivate ? "NULL::varchar" : "observations";
        var rows =
                jdbcTemplate.query(
                        "SELECT assessed_on, weight_kg, "
                                + observationsColumn
                                + " FROM assessments"
                                + " WHERE academy_id = ? AND student_id = ?"
                                + " AND assessed_on >= ? AND assessed_on <= ?"
                                + " ORDER BY assessed_on DESC, created_at DESC, id DESC LIMIT 1",
                        (rs, rowNum) ->
                                new LatestAssessment(
                                        rs.getDate(1).toLocalDate(),
                                        rs.getBigDecimal(2),
                                        rs.getString(3)),
                        academyId,
                        studentId,
                        startDate,
                        endDate);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private long queryLong(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    static String formatLatestAssessment(LatestAssessment latest) {
        if (latest == null) {
            return null;
        }
        if (latest.weightKg() != null) {
            return "Avaliação em "
                    + latest.assessedOn()
                    + " ("
                    + latest.weightKg().setScale(2, RoundingMode.HALF_UP).toPlainString()
                    + " kg).";
        }
        return "Avaliação registrada em " + latest.assessedOn() + ".";
    }

    static String buildDeterministicText(
            int windowDays,
            SessionCounts counts,
            SetTotals setTotals,
            long assessmentsCount,
            long pendingRequests,
            String latestSummary,
            boolean forProfessional) {
        StringBuilder sb = new StringBuilder();
        sb.append("Nos últimos ").append(windowDays).append(" dias: ");
        sb.append(counts.completed())
                .append(counts.completed() == 1 ? " sessão concluída" : " sessões concluídas");
        if (counts.cancelled() > 0) {
            sb.append(", ")
                    .append(counts.cancelled())
                    .append(counts.cancelled() == 1 ? " cancelada" : " canceladas");
        }
        if (counts.inProgress() > 0) {
            sb.append(", ")
                    .append(counts.inProgress())
                    .append(" em andamento");
        }
        sb.append(". Total de ")
                .append(setTotals.completedSets())
                .append(setTotals.completedSets() == 1 ? " série concluída" : " séries concluídas")
                .append(" com volume acumulado de ")
                .append(setTotals.totalVolumeKg().toPlainString())
                .append(" kg.");
        if (assessmentsCount > 0) {
            sb.append(" ")
                    .append(assessmentsCount)
                    .append(
                            assessmentsCount == 1
                                    ? " avaliação física registrada."
                                    : " avaliações físicas registradas.");
            if (latestSummary != null) {
                sb.append(" ").append(latestSummary);
            }
        }
        if (forProfessional && pendingRequests > 0) {
            sb.append(" Há ")
                    .append(pendingRequests)
                    .append(
                            pendingRequests == 1
                                    ? " solicitação de exercício pendente de revisão."
                                    : " solicitações de exercício pendentes de revisão.");
        }
        return sb.toString();
    }

    record SessionCounts(long completed, long cancelled, long inProgress) {}

    record SetTotals(long completedSets, BigDecimal totalVolumeKg) {}

    record LatestAssessment(LocalDate assessedOn, BigDecimal weightKg, String observations) {
        @Override
        public String toString() {
            return "LatestAssessment[assessedOn="
                    + assessedOn
                    + ", hasObservations="
                    + (observations != null)
                    + "]";
        }
    }
}
