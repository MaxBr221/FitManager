package com.fitmanager.dashboard;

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
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.student.Student;
import com.fitmanager.student.StudentRepository;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestDatabaseCleaner;
import com.fitmanager.workout.WorkoutPlan;
import com.fitmanager.workout.WorkoutPlanRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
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
class DashboardStudentsIntegrationTest {

    private static final String PASSWORD = "Dashboard!2026";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private WorkoutPlanRepository workoutPlanRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private Clock clock;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        TestDatabaseCleaner.cleanPreservingSeededStandardLibrary(jdbcTemplate);
    }

    @Test
    void organizesStudentsWithCurrentPlanCountsFiltersSearchAndIsolation() throws Exception {
        Instant now = Instant.now(clock);
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();

        Academy alpha = academyRepository.saveAndFlush(Academy.create("Academia DSH02 Alpha"));
        Academy beta = academyRepository.saveAndFlush(Academy.create("Academia DSH02 Beta"));

        User profAlpha = createActiveUser("Prof Alpha", "prof@dsh02.com", false);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(profAlpha, alpha, MembershipRole.PROFESSIONAL));
        createActiveUser("Admin Plataforma", "admin@dsh02.com", true);

        // 1) Ana: ativa, RELEASED vigente + 1 DRAFT + 2 ARCHIVED
        Student ana = createStudent(alpha, "Ana Vigente", "ana@dsh02.com", true, now);
        WorkoutPlan anaCurrent =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        ana.getId(),
                        profAlpha.getId(),
                        null,
                        "Hipertrofia A",
                        null,
                        null,
                        today.minusDays(5),
                        today.plusDays(25),
                        now);
        anaCurrent.release(now);
        workoutPlanRepository.saveAndFlush(anaCurrent);
        workoutPlanRepository.saveAndFlush(
                WorkoutPlan.createDraft(
                        alpha.getId(), ana.getId(), profAlpha.getId(), null, "Rascunho Ana", null, null, null, null, now));
        for (int i = 1; i <= 2; i++) {
            WorkoutPlan arch =
                    WorkoutPlan.createDraft(
                            alpha.getId(), ana.getId(), profAlpha.getId(), null, "Antiga " + i, null, null, null, null, now);
            arch.release(now);
            arch.archive(now);
            workoutPlanRepository.saveAndFlush(arch);
        }

        // 2) Bruno: ativo, RELEASED expirada (título com '%' literal para testar escape LIKE)
        Student bruno = createStudent(alpha, "Bruno Expirado", "bruno@dsh02.com", true, now);
        WorkoutPlan brunoExpired =
                WorkoutPlan.createDraft(
                        alpha.getId(),
                        bruno.getId(),
                        profAlpha.getId(),
                        null,
                        "Treino 100% Forca",
                        null,
                        null,
                        today.minusDays(40),
                        today.minusDays(2),
                        now);
        brunoExpired.release(now);
        workoutPlanRepository.saveAndFlush(brunoExpired);

        // 3) Carla: ativa, apenas 1 DRAFT
        Student carla = createStudent(alpha, "Carla Rascunho", "carla@dsh02.com", true, now);
        workoutPlanRepository.saveAndFlush(
                WorkoutPlan.createDraft(
                        alpha.getId(), carla.getId(), profAlpha.getId(), null, "Draft Carla", null, null, null, null, now));

        // 4) Diego: desativado, sem fichas
        Student diego = createStudent(alpha, "Diego Inativo", "diego@dsh02.com", false, now);

        // 5) Aluno de outra academia (Beta)
        createStudent(beta, "Elena Beta", "elena@dsh02.com", true, now);

        String profAuth = "Bearer " + loginAndExtractToken("prof@dsh02.com");
        String studentAuth = "Bearer " + loginAndExtractToken("ana@dsh02.com");
        String adminAuth = "Bearer " + loginAndExtractToken("admin@dsh02.com");

        // 1) Listagem completa ordenada por LOWER(name) ASC
        MvcResult allResult =
                mockMvc.perform(
                                get("/api/v1/dashboard/students-overview")
                                        .header("Authorization", profAuth))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.totalElements").value(4))
                        .andExpect(jsonPath("$.items[0].studentId").value(ana.getId().toString()))
                        .andExpect(jsonPath("$.items[0].currentPlan.id").value(anaCurrent.getId().toString()))
                        .andExpect(jsonPath("$.items[0].currentPlan.inValidityWindow").value(true))
                        .andExpect(jsonPath("$.items[0].draftPlansCount").value(1))
                        .andExpect(jsonPath("$.items[0].archivedPlansCount").value(2))
                        .andExpect(jsonPath("$.items[1].studentId").value(bruno.getId().toString()))
                        .andExpect(jsonPath("$.items[1].currentPlan.inValidityWindow").value(false))
                        .andExpect(jsonPath("$.items[1].draftPlansCount").value(0))
                        .andExpect(jsonPath("$.items[1].archivedPlansCount").value(0))
                        .andExpect(jsonPath("$.items[2].studentId").value(carla.getId().toString()))
                        .andExpect(jsonPath("$.items[2].currentPlan").value(Matchers.nullValue()))
                        .andExpect(jsonPath("$.items[2].draftPlansCount").value(1))
                        .andExpect(jsonPath("$.items[3].studentId").value(diego.getId().toString()))
                        .andExpect(jsonPath("$.items[3].active").value(false))
                        .andExpect(jsonPath("$.items[3].currentPlan").value(Matchers.nullValue()))
                        .andReturn();
        assertThat(allResult.getResponse().getContentAsString()).doesNotContain("academyId");

        // 2) Busca q com '%' literal (deve casar apenas com "Treino 100% Forca")
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("q", "100%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(bruno.getId().toString()));

        // 3) Busca q por e-mail e por nome
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("q", "CARLA@"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(carla.getId().toString()));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("q", "vigente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(ana.getId().toString()));

        // 4) Filtros active e planState
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(diego.getId().toString()));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("planState", "WITH_RELEASED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("planState", "WITHOUT_RELEASED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("planState", "WITH_DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(ana.getId().toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(carla.getId().toString()));

        // 5) Paginação e overflow de offset int
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(carla.getId().toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(diego.getId().toString()));
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .param("page", "107374183")
                                .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(4));

        // 6) Isolamento cross-academy e papéis (401/403)
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", profAuth)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        beta.getId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/dashboard/students-overview"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", studentAuth))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/dashboard/students-overview")
                                .header("Authorization", adminAuth))
                .andExpect(status().isForbidden());
    }

    private User createActiveUser(String name, String email, boolean platformAdmin) {
        return userRepository.saveAndFlush(
                User.createActive(name, email, passwordEncoder.encode(PASSWORD), platformAdmin));
    }

    private Student createStudent(
            Academy academy, String name, String email, boolean active, Instant now) {
        User user = createActiveUser(name, email, false);
        UserAcademyMembership membership =
                UserAcademyMembership.grant(user, academy, MembershipRole.STUDENT);
        if (!active) {
            membership.deactivate(now);
        }
        membershipRepository.saveAndFlush(membership);
        return studentRepository.saveAndFlush(
                Student.register(
                        academy.getId(),
                        membership.getId(),
                        user.getId(),
                        name,
                        email,
                        null,
                        now));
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
