package com.fitmanager.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.support.TestPasswordHashes;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class AssessmentSchemaAndRepositoryIntegrationTest {

    private static final Instant T1 = Instant.parse("2026-12-20T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-20T14:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-23T09:00:00Z");

    @Autowired
    private Flyway flyway;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private AssessmentRepository assessmentRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void flywayAppliesV16PersistsAssessmentsAllowsSameDayMultipleAndIsolatesByAcademy() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("16");

        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alfa"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User authorA = createUser("prof-ava-a@fitmanager.local");
        Student studentA = createStudent(academyA, "aluno-ava-a@fitmanager.local", "Aluno A");
        Student studentB = createStudent(academyB, "aluno-ava-b@fitmanager.local", "Aluno B");

        Assessment firstSameDay =
                assessmentRepository.saveAndFlush(
                        Assessment.createInitial(
                                academyA.getId(),
                                studentA.getId(),
                                authorA.getId(),
                                LocalDate.of(2026, 12, 20),
                                T1));

        BodyMeasurements fullMeasures =
                BodyMeasurements.builder()
                        .neckCm(new BigDecimal("39.50"))
                        .chestCm(new BigDecimal("101.00"))
                        .waistCm(new BigDecimal("82.25"))
                        .abdomenCm(new BigDecimal("85.00"))
                        .hipCm(new BigDecimal("97.50"))
                        .rightArmCm(new BigDecimal("35.00"))
                        .leftArmCm(new BigDecimal("34.75"))
                        .rightThighCm(new BigDecimal("57.50"))
                        .leftThighCm(new BigDecimal("57.00"))
                        .rightCalfCm(new BigDecimal("38.00"))
                        .leftCalfCm(new BigDecimal("37.75"))
                        .build();

        Assessment secondSameDay =
                assessmentRepository.saveAndFlush(
                        Assessment.create(
                                academyA.getId(),
                                studentA.getId(),
                                authorA.getId(),
                                LocalDate.of(2026, 12, 20),
                                new BigDecimal("78.50"),
                                new BigDecimal("176.00"),
                                new BigDecimal("16.20"),
                                fullMeasures,
                                "Sem restrições.\nAvaliação de rechecagem.",
                                T2));

        Assessment newest =
                assessmentRepository.saveAndFlush(
                        Assessment.createInitial(
                                academyA.getId(),
                                studentA.getId(),
                                authorA.getId(),
                                LocalDate.of(2026, 12, 23),
                                T3));

        assessmentRepository.saveAndFlush(
                Assessment.createInitial(
                        academyB.getId(),
                        studentB.getId(),
                        authorA.getId(),
                        LocalDate.of(2026, 12, 23),
                        T3));

        entityManager.clear();

        List<Assessment> studentAHistory =
                assessmentRepository
                        .findAllByStudentIdAndAcademyIdOrderByAssessedOnDescCreatedAtDescIdDesc(
                                studentA.getId(), academyA.getId());

        assertThat(studentAHistory)
                .extracting(Assessment::getId)
                .containsExactly(newest.getId(), secondSameDay.getId(), firstSameDay.getId());

        Assessment reloadedEmpty =
                assessmentRepository
                        .findByIdAndAcademyId(firstSameDay.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(reloadedEmpty.getMeasurements()).isEqualTo(BodyMeasurements.empty());
        assertThat(reloadedEmpty.getMeasurements().isEmpty()).isTrue();
        assertThat(reloadedEmpty).isEqualTo(firstSameDay);

        Assessment reloaded =
                assessmentRepository
                        .findByIdAndAcademyId(secondSameDay.getId(), academyA.getId())
                        .orElseThrow();
        assertThat(reloaded.getWeightKg()).isEqualByComparingTo("78.50");
        assertThat(reloaded.getHeightCm()).isEqualByComparingTo("176.00");
        assertThat(reloaded.getBodyFatPercent()).isEqualByComparingTo("16.20");
        assertThat(reloaded.getMeasurements()).isEqualTo(fullMeasures);
        assertThat(reloaded.getObservations())
                .isEqualTo("Sem restrições.\nAvaliação de rechecagem.");

        Optional<Assessment> crossAcademyLookup =
                assessmentRepository.findByIdAndAcademyId(secondSameDay.getId(), academyB.getId());
        assertThat(crossAcademyLookup).isEmpty();

        // Desempate determinístico por id DESC quando assessed_on e created_at coincidem
        UUID lowId = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID highId = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");
        LocalDate tieDate = LocalDate.of(2026, 12, 24);
        Timestamp tieTs = Timestamp.from(T3.plusSeconds(60));
        String tieInsert =
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        jdbcTemplate.update(
                tieInsert,
                lowId,
                academyA.getId(),
                studentA.getId(),
                authorA.getId(),
                Date.valueOf(tieDate),
                tieTs,
                tieTs);
        jdbcTemplate.update(
                tieInsert,
                highId,
                academyA.getId(),
                studentA.getId(),
                authorA.getId(),
                Date.valueOf(tieDate),
                tieTs,
                tieTs);

        List<Assessment> afterTie =
                assessmentRepository
                        .findAllByStudentIdAndAcademyIdOrderByAssessedOnDescCreatedAtDescIdDesc(
                                studentA.getId(), academyA.getId());
        assertThat(afterTie)
                .extracting(Assessment::getId)
                .containsExactly(
                        highId, lowId, newest.getId(), secondSameDay.getId(), firstSameDay.getId());
    }

    @Test
    void databaseEnforcesCompositeAcademyFkRestrictDeleteAndCheckConstraints() {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia Alfa"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia Beta"));

        User author = createUser("prof-ava-check@fitmanager.local");
        Student studentA = createStudent(academyA, "aluno-ava-check@fitmanager.local", "Aluno Check");
        Assessment saved =
                assessmentRepository.saveAndFlush(
                        Assessment.createInitial(
                                academyA.getId(),
                                studentA.getId(),
                                author.getId(),
                                LocalDate.of(2026, 12, 23),
                                T1));

        Timestamp ts = Timestamp.from(T1);
        Date assessedOn = Date.valueOf(LocalDate.of(2026, 12, 23));

        // FK composta: aluno da academia A não pode ser gravado sob academia B
        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyB.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                ts,
                ts);

        // CHECKs de domínio
        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, weight_kg, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                BigDecimal.ZERO,
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, weight_kg, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                new BigDecimal("500.01"),
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, height_cm, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                new BigDecimal("300.01"),
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, body_fat_percent, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                new BigDecimal("-0.01"),
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, body_fat_percent, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                new BigDecimal("75.01"),
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, waist_cm, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                new BigDecimal("300.01"),
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, observations, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                "   ",
                ts,
                ts);

        assertRejected(
                """
                INSERT INTO assessments (
                  id, academy_id, student_id, author_user_id, assessed_on, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(),
                academyA.getId(),
                studentA.getId(),
                author.getId(),
                assessedOn,
                ts,
                Timestamp.from(T1.minusSeconds(60)));

        // ON DELETE RESTRICT impede exclusão física de aluno, autor ou academia com avaliação
        assertRejected("DELETE FROM students WHERE id = ?", studentA.getId());
        assertRejected("DELETE FROM users WHERE id = ?", author.getId());
        assertRejected("DELETE FROM academies WHERE id = ?", academyA.getId());

        assertThat(assessmentRepository.findById(saved.getId())).isPresent();
    }

    private void assertRejected(String sql, Object... args) {
        assertThatThrownBy(() -> jdbcTemplate.update(sql, args))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private User createUser(String email) {
        return userRepository.saveAndFlush(
                User.createActive(
                        "Usuário Avaliação", email, TestPasswordHashes.VALID_BCRYPT_HASH, false));
    }

    private Student createStudent(Academy academy, String email, String name) {
        User user = createUser(email);
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        return studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        user.getId(),
                        name,
                        email,
                        null,
                        T1));
    }
}
