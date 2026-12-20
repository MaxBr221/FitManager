package com.fitmanager.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
class InactiveStudentsIntegrationTest {

    private static final String PASSWORD = "Inactive!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutSessionRepository workoutSessionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void listsEligibleInactiveStudentsInDeterministicOrderWithIsolationAndPagination()
            throws Exception {
        Instant now = Instant.now(clock);
        Instant days40Ago = now.minus(Duration.ofDays(40));
        Instant days30Ago = now.minus(Duration.ofDays(30));
        Instant days25Ago = now.minus(Duration.ofDays(25)).minusSeconds(60);
        Instant days16Ago = now.minus(Duration.ofDays(16)).minusSeconds(60);
        Instant days3Ago = now.minus(Duration.ofDays(3));
        Instant days2Ago = now.minus(Duration.ofDays(2));

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia Inactive Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia Inactive Beta"));

        User profAlpha =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Prof Alpha",
                                "prof@inactive.com",
                                passwordEncoder.encode(PASSWORD),
                                false));
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));

        // 1) Nunca treinou (nome "Ana") -> #1
        Student anaNever = createActiveStudent(alpha, "Ana Nunca", "ana@inactive.com", days30Ago).student();

        // 2) Apenas sessões CANCELLED e IN_PROGRESS recentes (nome "Beto") -> #2 (neverTrained=true)
        Student betoOnlyNonCompleted =
                createActiveStudent(alpha, "Beto Sem Concluir", "beto@inactive.com", days30Ago).student();
        WorkoutSession cancelled =
                WorkoutSession.start(alpha.getId(), betoOnlyNonCompleted.getId(), null, null, null, days3Ago);
        cancelled.cancel(days3Ago.plusSeconds(600));
        workoutSessionRepository.saveAndFlush(cancelled);
        workoutSessionRepository.saveAndFlush(
                WorkoutSession.start(
                        alpha.getId(), betoOnlyNonCompleted.getId(), null, null, null, days2Ago));

        // 3) Último COMPLETED há 25 dias -> #3
        Student carlaOld = createActiveStudent(alpha, "Carla Antiga", "carla@inactive.com", days40Ago).student();
        saveCompleted(alpha.getId(), carlaOld.getId(), days25Ago);

        // 4) Último COMPLETED há 16 dias -> #4
        Student diegoStale = createActiveStudent(alpha, "Diego Parado", "diego@inactive.com", days40Ago).student();
        saveCompleted(alpha.getId(), diegoStale.getId(), days16Ago);

        // 5) Treinou recentemente (COMPLETED há 3 dias) -> EXCLUÍDO
        Student elenaActive = createActiveStudent(alpha, "Elena Ativa", "elena@inactive.com", days40Ago).student();
        saveCompleted(alpha.getId(), elenaActive.getId(), days3Ago);

        // 6) Recém-cadastrado (há 2 dias, sem sessões) -> EXCLUÍDO
        createActiveStudent(alpha, "Fabio Novo", "fabio@inactive.com", days2Ago);

        // 7) Aluno desativado (cadastrado há 40 dias, sem sessões) -> EXCLUÍDO
        StudentFixture deactivated =
                createActiveStudent(alpha, "Gabi Inativa", "gabi@inactive.com", days40Ago);
        deactivated.membership().deactivate(days3Ago);
        membershipRepository.saveAndFlush(deactivated.membership());

        // 8) Aluno PENDING_ACTIVATION (cadastrado há 40 dias, sem sessões) -> EXCLUÍDO
        User pendingUser =
                userRepository.saveAndFlush(
                        User.createPendingActivation("Hugo Pendente", "hugo@inactive.com", false, days40Ago));
        UserAcademyMembership pendingMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(pendingUser, alpha, MembershipRole.STUDENT));
        studentRepository.saveAndFlush(
                Student.register(
                        alpha.getId(),
                        pendingMembership.getId(),
                        pendingUser.getId(),
                        "Hugo Pendente",
                        "hugo@inactive.com",
                        null,
                        days40Ago));

        // 9) Aluno de outra academia (Beta) -> EXCLUÍDO (isolamento multi-academia)
        createActiveStudent(beta, "Iara Beta", "iara@inactive.com", days40Ago);

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin Plataforma",
                        "admin@inactive.com",
                        passwordEncoder.encode(PASSWORD),
                        true));

        String profAuth = "Bearer " + loginAndExtractToken("prof@inactive.com");
        String studentAuth = "Bearer " + loginAndExtractToken("elena@inactive.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@inactive.com");

        // 1) Padrão days=14 -> Ana, Beto, Carla, Diego (nessa ordem exata, sem academyId)
        MvcResult defaultResult =
                mockMvc.perform(
                                get("/api/v1/workout-sessions/inactive-students")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.daysThreshold").value(14))
                        .andExpect(jsonPath("$.totalElements").value(4))
                        .andExpect(jsonPath("$.totalPages").value(1))
                        .andExpect(jsonPath("$.items.length()").value(4))
                        .andExpect(jsonPath("$.items[0].studentId").value(anaNever.getId().toString()))
                        .andExpect(jsonPath("$.items[0].neverTrained").value(true))
                        .andExpect(
                                jsonPath("$.items[0].lastSessionStartedAt")
                                        .value(Matchers.nullValue()))
                        .andExpect(
                                jsonPath("$.items[0].daysSinceLastSession")
                                        .value(Matchers.nullValue()))
                        .andExpect(
                                jsonPath("$.items[1].studentId")
                                        .value(betoOnlyNonCompleted.getId().toString()))
                        .andExpect(jsonPath("$.items[1].neverTrained").value(true))
                        .andExpect(jsonPath("$.items[2].studentId").value(carlaOld.getId().toString()))
                        .andExpect(jsonPath("$.items[2].neverTrained").value(false))
                        .andExpect(jsonPath("$.items[2].daysSinceLastSession").value(25))
                        .andExpect(jsonPath("$.items[3].studentId").value(diegoStale.getId().toString()))
                        .andExpect(jsonPath("$.items[3].neverTrained").value(false))
                        .andExpect(jsonPath("$.items[3].daysSinceLastSession").value(16))
                        .andReturn();
        assertThat(defaultResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Janela customizada days=20 -> exclui Diego (16 dias)
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .header("Authorization", profAuth)
                                .param("days", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.daysThreshold").value(20))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[2].studentId").value(carlaOld.getId().toString()));

        // 3) Paginação real (page=1, size=2)
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .header("Authorization", profAuth)
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(carlaOld.getId().toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(diegoStale.getId().toString()));

        // 4) Overflow de offset int -> 200 vazio com totalElements exato
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .header("Authorization", profAuth)
                                .param("page", "107374183")
                                .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(4));

        // 5) Autorização (401/403)
        mockMvc.perform(get("/api/v1/workout-sessions/inactive-students"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/workout-sessions/inactive-students")
                                .header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
    }

    private record StudentFixture(Student student, UserAcademyMembership membership) {}

    private StudentFixture createActiveStudent(
            Academy academy, String name, String email, Instant registeredAt) {
        User user =
                userRepository.saveAndFlush(
                        User.createActive(name, email, passwordEncoder.encode(PASSWORD), false));
        UserAcademyMembership membership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT));
        Student student =
                studentRepository.saveAndFlush(
                        Student.register(
                                academy.getId(),
                                membership.getId(),
                                user.getId(),
                                name,
                                email,
                                null,
                                registeredAt));
        return new StudentFixture(student, membership);
    }

    private void saveCompleted(UUID academyId, UUID studentId, Instant startedAt) {
        WorkoutSession session =
                WorkoutSession.start(academyId, studentId, null, null, null, startedAt);
        session.complete(startedAt.plusSeconds(1800));
        workoutSessionRepository.saveAndFlush(session);
    }

    private String loginAndExtractToken(String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + PASSWORD
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("accessToken")
                .asText();
    }
}
