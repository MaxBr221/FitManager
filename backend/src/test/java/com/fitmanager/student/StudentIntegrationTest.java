package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.audit.AdministrativeAuditEventRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestPasswordHashes;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.hamcrest.Matchers;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class StudentIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private ActivationTokenRepository activationTokenRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @MockitoSpyBean private AdministrativeAuditEventRepository auditEventRepository;
    @MockitoSpyBean private StudentRepository studentRepository;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        reset(studentRepository, auditEventRepository);
        studentRepository.deleteAllInBatch();
        auditEventRepository.deleteAllInBatch();
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void registersStudentsWithIsolationOverviewAuditActivationAndGuards(CapturedOutput output)
            throws Exception {
        int logBaseline = output.getOut().length();
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1", "2", "3", "4", "5", "6", "7", "8", "9");

        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String brunoPassword = "BrunoPassword!2026";
        String lucasPassword = "LucasPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        UUID academyAId = createAcademy(adminToken, "{\"name\":\"FitManager Matriz\"}");
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        JsonNode anaLinkA = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        UUID anaUserId = UUID.fromString(anaLinkA.path("userId").asText());
        String anaInvite = anaLinkA.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        JsonNode brunoLinkA =
                linkProfessional(adminToken, academyAId, "Bruno Prof", "bruno@fit.com");
        String brunoInvite = brunoLinkA.path("activationToken").asText();
        String brunoToken = activateAndLogin("bruno@fit.com", brunoInvite, brunoPassword);

        // 1. Escopo ambíguo sem X-Academy-Id (422) e cabeçalho estrangeiro (403) sem gravar
        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fit.com\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + brunoToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fit.com\"}"))
                .andExpect(status().isForbidden());
        assertThat(studentRepository.count()).isZero();

        // 2. Cadastro de novo aluno na Academia A gera Usuário pendente + convite + Student + ACA-05 + ACA-06
        MvcResult createA =
                mockMvc.perform(
                                post("/api/v1/students")
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "  Lucas Pereira  ",
                                                  "email": "  LUCAS@Fit.com ",
                                                  "phone": "  +55 11 98888-7777  "
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.studentId").isNotEmpty())
                        .andExpect(jsonPath("$.membershipId").isNotEmpty())
                        .andExpect(jsonPath("$.userId").isNotEmpty())
                        .andExpect(jsonPath("$.academyId").value(academyAId.toString()))
                        .andExpect(jsonPath("$.name").value("Lucas Pereira"))
                        .andExpect(jsonPath("$.email").value("lucas@fit.com"))
                        .andExpect(jsonPath("$.phone").value("+55 11 98888-7777"))
                        .andExpect(jsonPath("$.active").value(true))
                        .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"))
                        .andExpect(jsonPath("$.activationRequired").value(true))
                        .andExpect(jsonPath("$.activationToken").isNotEmpty())
                        .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                        .andReturn();

        JsonNode createdANode = objectMapper.readTree(createA.getResponse().getContentAsString());
        UUID lucasStudentAId = UUID.fromString(createdANode.path("studentId").asText());
        UUID lucasMembershipAId = UUID.fromString(createdANode.path("membershipId").asText());
        UUID lucasUserId = UUID.fromString(createdANode.path("userId").asText());
        String lucasInvite = createdANode.path("activationToken").asText();

        // 3. Mesmo usuário com papel duplo na Academia A (Ana já PROFESSIONAL recebe vínculo STUDENT)
        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + brunoToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ana Aluna\",\"email\":\"ana@fit.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(anaUserId.toString()))
                .andExpect(jsonPath("$.academyId").value(academyAId.toString()))
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.activationRequired").value(false))
                .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(3));

        mockMvc.perform(
                        get("/api/v1/academy/overview")
                                .header("Authorization", "Bearer " + brunoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students.total").value(2))
                .andExpect(jsonPath("$.students.active").value(2))
                .andExpect(jsonPath("$.students.pendingActivation").value(1));

        // 4. Aluno ativa senha, acessa /auth/me e não pode cadastrar outro aluno (403)
        String lucasToken = activateAndLogin("lucas@fit.com", lucasInvite, lucasPassword);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + lucasToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyAId.toString()))
                .andExpect(jsonPath("$.memberships[0].role").value("STUDENT"));

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + lucasToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Outro\",\"email\":\"outro@fit.com\"}"))
                .andExpect(status().isForbidden());

        // 5. Usuário já ativo em Academia A recebe apenas vínculo + perfil isolado na Academia B
        MvcResult createB =
                mockMvc.perform(
                                post("/api/v1/students")
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyBId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "Lucas Filial",
                                                  "email": "lucas@fit.com",
                                                  "phone": "+55 11 97777-6666"
                                                }
                                                """))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.userId").value(lucasUserId.toString()))
                        .andExpect(jsonPath("$.academyId").value(academyBId.toString()))
                        .andExpect(jsonPath("$.name").value("Lucas Filial"))
                        .andExpect(jsonPath("$.phone").value("+55 11 97777-6666"))
                        .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                        .andExpect(jsonPath("$.activationRequired").value(false))
                        .andExpect(jsonPath("$.activationToken").value(Matchers.nullValue()))
                        .andReturn();

        UUID lucasStudentBId =
                UUID.fromString(
                        objectMapper
                                .readTree(createB.getResponse().getContentAsString())
                                .path("studentId")
                                .asText());
        assertThat(lucasStudentBId).isNotEqualTo(lucasStudentAId);
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getName())
                .isEqualTo("Lucas Pereira");
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getPhone())
                .isEqualTo("+55 11 98888-7777");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + lucasToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));

        // 6. Duplicidade (409) e conta UserStatus.INACTIVE (422) falham sem gravar aluno nem auditoria
        User inactiveUser =
                User.createActive(
                        "Usuario Desativado",
                        "inativo@fit.com",
                        TestPasswordHashes.ALTERNATE_BCRYPT_HASH,
                        false);
        inactiveUser.deactivate();
        userRepository.saveAndFlush(inactiveUser);

        long studentsBeforeFailures = studentRepository.count();
        long auditsBeforeFailures = auditEventRepository.count();

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas\",\"email\":\"lucas@fit.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + brunoToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Inativo\",\"email\":\"inativo@fit.com\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(studentRepository.count()).isEqualTo(studentsBeforeFailures);
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeFailures);

        // 7. Recadastro após vínculo inativo reativa vínculo, atualiza perfil e registra auditoria
        UserAcademyMembership lucasMembershipA =
                membershipRepository.findById(lucasMembershipAId).orElseThrow();
        lucasMembershipA.deactivate();
        membershipRepository.saveAndFlush(lucasMembershipA);

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                        {
                                          "name": "Lucas Retorno",
                                          "email": "lucas@fit.com",
                                          "phone": "+55 11 95555-4444"
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                .andExpect(jsonPath("$.membershipId").value(lucasMembershipAId.toString()))
                .andExpect(jsonPath("$.name").value("Lucas Retorno"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.phone").value("+55 11 95555-4444"));

        assertThat(studentRepository.count()).isEqualTo(studentsBeforeFailures);
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeFailures + 1);

        // 8. Segurança (401, 403 admin, 403 academia inativa) sem gravar e auditoria ACA-06
        long auditsBeforeAuthErrors = auditEventRepository.count();
        mockMvc.perform(
                        post("/api/v1/students")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Anon\",\"email\":\"anon@fit.com\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Admin\",\"email\":\"a@fit.com\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        long auditsAfterAcademyDeactivation = auditEventRepository.count();
        assertThat(auditsAfterAcademyDeactivation).isEqualTo(auditsBeforeAuthErrors + 1);

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Outro\",\"email\":\"outro@fit.com\"}"))
                .andExpect(status().isForbidden());

        assertThat(studentRepository.count()).isEqualTo(studentsBeforeFailures);
        assertThat(auditEventRepository.count()).isEqualTo(auditsAfterAcademyDeactivation);

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("STUDENT_LINKED"))
                .andExpect(jsonPath("$.items[0].origin").value("ACADEMY_SCOPE"))
                .andExpect(jsonPath("$.items[0].actorUserId").value(anaUserId.toString()))
                .andExpect(jsonPath("$.items[0].targetType").value("MEMBERSHIP"))
                .andExpect(jsonPath("$.items[0].targetId").value(lucasMembershipAId.toString()));

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(brunoPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(brunoToken)
                .doesNotContain(lucasToken)
                .doesNotContain(anaInvite)
                .doesNotContain(brunoInvite)
                .doesNotContain(lucasInvite);
    }

    @Test
    void rollsBackUserMembershipTokenAndAuditWhenStudentPersistenceFails() throws Exception {
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);
        UUID academyId = createAcademy(adminToken, "{\"name\":\"Academia Rollback\"}");

        JsonNode anaLink = linkProfessional(adminToken, academyId, "Ana Souza", "ana@fit.com");
        String anaToken =
                activateAndLogin("ana@fit.com", anaLink.path("activationToken").asText(), anaPassword);

        long usersBefore = userRepository.count();
        long membershipsBefore = membershipRepository.count();
        long tokensBefore = activationTokenRepository.count();
        long auditsBefore = auditEventRepository.count();
        long studentsBefore = studentRepository.count();

        doThrow(new DataAccessResourceFailureException("Falha simulada ao gravar aluno"))
                .when(studentRepository)
                .save(any(Student.class));

        mockMvc.perform(
                        post("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Rollback\",\"email\":\"rollback@fit.com\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(userRepository.findByEmailIgnoreCase("rollback@fit.com")).isEmpty();
        assertThat(userRepository.count()).isEqualTo(usersBefore);
        assertThat(membershipRepository.count()).isEqualTo(membershipsBefore);
        assertThat(activationTokenRepository.count()).isEqualTo(tokensBefore);
        assertThat(auditEventRepository.count()).isEqualTo(auditsBefore);
        assertThat(studentRepository.count()).isEqualTo(studentsBefore);
    }

    @Test
    void updatesStudentRegistrationEndToEndWithIsolationAndStatusGuards() throws Exception {
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String lucasPassword = "LucasPassword!2026";

        String adminToken = registerAdminAndLogin(adminPassword);

        UUID academyAId = createAcademy(adminToken, "{\"name\":\"FitManager Matriz\"}");
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        JsonNode anaLink = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        String anaToken =
                activateAndLogin("ana@fit.com", anaLink.path("activationToken").asText(), anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        JsonNode lucasANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        """
                        {
                          "name": "Lucas Pereira",
                          "email": "lucas@fit.com",
                          "phone": "+55 11 98888-7777"
                        }
                        """);
        UUID lucasStudentAId = UUID.fromString(lucasANode.path("studentId").asText());
        UUID lucasMembershipAId = UUID.fromString(lucasANode.path("membershipId").asText());
        UUID lucasUserId = UUID.fromString(lucasANode.path("userId").asText());
        String lucasToken =
                activateAndLogin("lucas@fit.com", lucasANode.path("activationToken").asText(), lucasPassword);

        JsonNode lucasBNode =
                registerStudent(
                        anaToken,
                        academyBId,
                        """
                        {
                          "name": "Lucas Filial",
                          "email": "lucas@fit.com",
                          "phone": "+55 11 97777-6666"
                        }
                        """);
        UUID lucasStudentBId = UUID.fromString(lucasBNode.path("studentId").asText());

        // Também permite editar aluno ainda pendente de ativação
        JsonNode pedroNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Pedro Pendente\",\"email\":\"pedro@fit.com\"}");
        UUID pedroStudentAId = UUID.fromString(pedroNode.path("studentId").asText());
        UUID pedroUserId = UUID.fromString(pedroNode.path("userId").asText());

        long auditsBeforeUpdates = auditEventRepository.count();

        // 1. Edição isolada na Academia A não altera Academia B nem User global nem V5 de auditoria
        MvcResult updateLucasA =
                mockMvc.perform(
                                put("/api/v1/students/{id}", lucasStudentAId)
                                        .header("Authorization", "Bearer " + anaToken)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyAId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "name": "  Lucas Editado Matriz  ",
                                                  "phone": "  +55 11 91111-2222  "
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                        .andExpect(jsonPath("$.name").value("Lucas Editado Matriz"))
                        .andExpect(jsonPath("$.email").value("lucas@fit.com"))
                        .andExpect(jsonPath("$.phone").value("+55 11 91111-2222"))
                        .andExpect(jsonPath("$.active").value(true))
                        .andExpect(jsonPath("$.userStatus").value("ACTIVE"))
                        .andReturn();
        JsonNode updatedANode =
                objectMapper.readTree(updateLucasA.getResponse().getContentAsString());
        assertThat(Instant.parse(updatedANode.path("updatedAt").asText()))
                .isAfter(Instant.parse(updatedANode.path("createdAt").asText()));
        Student persistedA = studentRepository.findById(lucasStudentAId).orElseThrow();
        assertThat(persistedA.getUpdatedAt()).isAfter(persistedA.getCreatedAt());

        Student persistedB = studentRepository.findById(lucasStudentBId).orElseThrow();
        assertThat(persistedB.getName()).isEqualTo("Lucas Filial");
        assertThat(persistedB.getPhone()).isEqualTo("+55 11 97777-6666");
        User persistedUser = userRepository.findById(lucasUserId).orElseThrow();
        assertThat(persistedUser.getName()).isEqualTo("Lucas Pereira");
        assertThat(persistedUser.getEmail()).isEqualTo("lucas@fit.com");

        // 2. Limpeza de telefone opcional e edição de aluno pendente de ativação
        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Sem Fone\",\"phone\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Sem Fone"))
                .andExpect(jsonPath("$.phone").value(Matchers.nullValue()));

        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getPhone()).isNull();

        mockMvc.perform(
                        put("/api/v1/students/{id}", pedroStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Pedro Corrigido\",\"phone\":\"11999990000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pedro Corrigido"))
                .andExpect(jsonPath("$.phone").value("11999990000"))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"));

        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeUpdates);

        // 3. Anti-enumeração (404 cruzado), ambiguidade (422) e segurança (401/403)
        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentBId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Vazamento\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Ambiguo\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Anon\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .header("Authorization", "Bearer " + lucasToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Proprio\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Admin\"}"))
                .andExpect(status().isForbidden());

        // 4. Bloqueio para vínculo inativo (422), conta User INACTIVE (422) e academia inativa (403)
        UserAcademyMembership lucasMembershipA =
                membershipRepository.findById(lucasMembershipAId).orElseThrow();
        lucasMembershipA.deactivate();
        membershipRepository.saveAndFlush(lucasMembershipA);

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bloqueado Vinculo\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getName())
                .isEqualTo("Lucas Sem Fone");

        User pedroUser = userRepository.findById(pedroUserId).orElseThrow();
        pedroUser.deactivate();
        userRepository.saveAndFlush(pedroUser);

        mockMvc.perform(
                        put("/api/v1/students/{id}", pedroStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bloqueado Conta\"}"))
                .andExpect(status().isUnprocessableEntity());

        assertThat(studentRepository.findById(pedroStudentAId).orElseThrow().getName())
                .isEqualTo("Pedro Corrigido");

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        put("/api/v1/students/{id}", lucasStudentBId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bloqueado Academia\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void listsAndConsultsStudentsEndToEndWithOrderingIsolationAndHistoryPreservation(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String brunoPassword = "BrunoPassword!2026";

        String adminToken = registerAdminAndLogin(adminPassword);
        UUID academyAId = createAcademy(adminToken, "{\"name\":\"FitManager Matriz\"}");
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        JsonNode anaLink = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        String anaInvite = anaLink.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        // 1. Listagem inicial vazia na Academia A
        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        // 2. Cadastro fora de ordem alfabética (Carlos inativo, Bruno ativo, ana pendente, Zeca com caracteres especiais) + Filial
        JsonNode carlosNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Carlos Desativado\",\"email\":\"carlos@fit.com\","
                                + "\"phone\":\"+55 11 99999-0003\"}");
        UUID carlosStudentId = UUID.fromString(carlosNode.path("studentId").asText());
        UUID carlosMembershipId = UUID.fromString(carlosNode.path("membershipId").asText());
        UUID carlosUserId = UUID.fromString(carlosNode.path("userId").asText());
        UserAcademyMembership carlosMembership =
                membershipRepository.findById(carlosMembershipId).orElseThrow();
        carlosMembership.deactivate();
        membershipRepository.saveAndFlush(carlosMembership);
        User carlosUser = userRepository.findById(carlosUserId).orElseThrow();
        carlosUser.deactivate();
        userRepository.saveAndFlush(carlosUser);

        JsonNode brunoNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Bruno Ativo\",\"email\":\"bruno@fit.com\","
                                + "\"phone\":\"+55 11 99999-0002\"}");
        UUID brunoStudentId = UUID.fromString(brunoNode.path("studentId").asText());
        String brunoInvite = brunoNode.path("activationToken").asText();
        String brunoToken = activateAndLogin("bruno@fit.com", brunoInvite, brunoPassword);

        JsonNode anaAlunaNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"ana Clara\",\"email\":\"anaclara@fit.com\"}");
        UUID anaAlunaStudentId = UUID.fromString(anaAlunaNode.path("studentId").asText());

        JsonNode zecaNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Zeca 100%_! Extra\",\"email\":\"zeca_100!@fit.com\"}");
        UUID zecaStudentId = UUID.fromString(zecaNode.path("studentId").asText());

        JsonNode dianaNode =
                registerStudent(
                        anaToken,
                        academyBId,
                        "{\"name\":\"Diana Filial\",\"email\":\"diana@fit.com\"}");
        UUID dianaStudentBId = UUID.fromString(dianaNode.path("studentId").asText());

        // 3. Listagem paginada ordenada case-insensitive na Academia A inclui ativo, pendente e desativado
        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].studentId").value(anaAlunaStudentId.toString()))
                .andExpect(jsonPath("$.items[0].name").value("ana Clara"))
                .andExpect(jsonPath("$.items[0].phone").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].active").value(true))
                .andExpect(jsonPath("$.items[0].userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.items[1].studentId").value(brunoStudentId.toString()))
                .andExpect(jsonPath("$.items[1].name").value("Bruno Ativo"))
                .andExpect(jsonPath("$.items[1].phone").value("+55 11 99999-0002"))
                .andExpect(jsonPath("$.items[1].active").value(true))
                .andExpect(jsonPath("$.items[1].userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.items[2].studentId").value(carlosStudentId.toString()))
                .andExpect(jsonPath("$.items[2].name").value("Carlos Desativado"))
                .andExpect(jsonPath("$.items[2].active").value(false))
                .andExpect(jsonPath("$.items[2].userStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.items[2].deactivatedAt").isNotEmpty())
                .andExpect(jsonPath("$.items[3].studentId").value(zecaStudentId.toString()))
                .andExpect(jsonPath("$.items[3].userStatus").value("PENDING_ACTIVATION"));

        // 3b. Pesquisa textual (nome, e-mail, trim, blank e escape de curingas %, _ e !) + filtros e paginação no PostgreSQL
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "  CLARA  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(anaAlunaStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("q", "bruno@FIT.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(brunoStudentId.toString()));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(zecaStudentId.toString()));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "zeca_100!"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(zecaStudentId.toString()));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "____"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(carlosStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("userStatus", "PENDING_ACTIVATION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(anaAlunaStudentId.toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(zecaStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("userStatus", "INACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(carlosStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("q", "fit.com")
                                .param("active", "true")
                                .param("userStatus", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(brunoStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("page", "0")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(anaAlunaStudentId.toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(brunoStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("page", "1")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].studentId").value(carlosStudentId.toString()))
                .andExpect(jsonPath("$.items[1].studentId").value(zecaStudentId.toString()));

        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("page", "2")
                                .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.items.length()").value(0));

        String rejectedQueryMarker = "SecretaLongaPii";
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("userStatus", "INVALIDO"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        authenticatedStudentsGet(anaToken, academyAId)
                                .param("q", rejectedQueryMarker + "x".repeat(240)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 4. Isolamento na Academia B (inclusive com busca ativa por nome/e-mail da Academia A) e consulta unitária
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(dianaStudentBId.toString()));
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyBId).param("q", "bruno"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyBId).param("q", "bruno@fit.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));

        mockMvc.perform(
                        get("/api/v1/students/{id}", brunoStudentId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(brunoStudentId.toString()))
                .andExpect(jsonPath("$.name").value("Bruno Ativo"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.userStatus").value("ACTIVE"));

        mockMvc.perform(
                        get("/api/v1/students/{id}", carlosStudentId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(carlosStudentId.toString()))
                .andExpect(jsonPath("$.email").value("carlos@fit.com"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.userStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty());

        mockMvc.perform(
                        get("/api/v1/students/{id}", dianaStudentBId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // 5. Segurança: 401, 403 aluno e admin, 422 escopo ambíguo e 403 academia desativada
        mockMvc.perform(get("/api/v1/students")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/students/{id}", brunoStudentId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", "Bearer " + brunoToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}", brunoStudentId)
                                .header("Authorization", "Bearer " + brunoToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}", brunoStudentId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/students").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        get("/api/v1/students/{id}", brunoStudentId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/students")
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}", dianaStudentBId)
                                .header("Authorization", "Bearer " + anaToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyBId.toString()))
                .andExpect(status().isForbidden());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(brunoPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(brunoToken)
                .doesNotContain(anaInvite)
                .doesNotContain(brunoInvite)
                .doesNotContain("ana Clara")
                .doesNotContain("CLARA")
                .doesNotContain("anaclara@fit.com")
                .doesNotContain("Bruno Ativo")
                .doesNotContain("bruno@fit.com")
                .doesNotContain("bruno@FIT.com")
                .doesNotContain("+55 11 99999-0002")
                .doesNotContain("Carlos Desativado")
                .doesNotContain("carlos@fit.com")
                .doesNotContain("+55 11 99999-0003")
                .doesNotContain("Zeca 100%_! Extra")
                .doesNotContain("zeca_100!@fit.com")
                .doesNotContain("zeca_100!")
                .doesNotContain("INVALIDO")
                .doesNotContain(rejectedQueryMarker)
                .doesNotContain("Diana Filial")
                .doesNotContain("diana@fit.com");
    }

    @Test
    void deactivatesAndReactivatesStudentsPreservingHistoryCascadeAuditAndIsolation(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String lucasPassword = "LucasPassword!2026";

        String adminToken = registerAdminAndLogin(adminPassword);
        UUID academyAId = createAcademy(adminToken, "{\"name\":\"FitManager Matriz\"}");
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        JsonNode anaLink = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        UUID anaUserId = UUID.fromString(anaLink.path("userId").asText());
        String anaInvite = anaLink.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        // Ana também aluna na Academia A (duplo papel) + Lucas ativo em A e B + Pedro pendente em A
        JsonNode anaStudentNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Ana Aluna\",\"email\":\"ana@fit.com\"}");
        UUID anaStudentId = UUID.fromString(anaStudentNode.path("studentId").asText());

        JsonNode lucasANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Lucas Matriz\",\"email\":\"lucas@fit.com\","
                                + "\"phone\":\"+55 11 97777-1111\"}");
        UUID lucasStudentAId = UUID.fromString(lucasANode.path("studentId").asText());
        UUID lucasMembershipAId = UUID.fromString(lucasANode.path("membershipId").asText());
        String lucasInvite = lucasANode.path("activationToken").asText();
        String lucasToken = activateAndLogin("lucas@fit.com", lucasInvite, lucasPassword);

        JsonNode lucasBNode =
                registerStudent(
                        anaToken,
                        academyBId,
                        "{\"name\":\"Lucas Filial\",\"email\":\"lucas@fit.com\"}");
        UUID lucasStudentBId = UUID.fromString(lucasBNode.path("studentId").asText());

        JsonNode pedroANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Pedro Pendente\",\"email\":\"pedro@fit.com\"}");
        UUID pedroStudentAId = UUID.fromString(pedroANode.path("studentId").asText());
        UUID pedroUserId = UUID.fromString(pedroANode.path("userId").asText());

        // 1. Desativar aluno ativo: preserva histórico, atualiza /auth/me, ACA-05 e ACA-06, bloqueia ALU-02 e mantém idempotência
        Student lucasBeforeDeactivate = studentRepository.findById(lucasStudentAId).orElseThrow();
        UUID lucasUserId = lucasBeforeDeactivate.getUserId();

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Lucas Matriz"));
        Instant persistedFirstDeactivatedAt =
                membershipRepository
                        .findById(lucasMembershipAId)
                        .orElseThrow()
                        .getDeactivatedAt();
        assertThat(persistedFirstDeactivatedAt).isNotNull();

        Student lucasAfterDeactivate = studentRepository.findById(lucasStudentAId).orElseThrow();
        assertThat(lucasAfterDeactivate.getCreatedAt()).isEqualTo(lucasBeforeDeactivate.getCreatedAt());
        assertThat(lucasAfterDeactivate.getUpdatedAt()).isEqualTo(lucasBeforeDeactivate.getUpdatedAt());
        assertThat(userRepository.findById(lucasUserId)).isPresent();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + lucasToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyBId.toString()));

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/academy/overview"), anaToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students.total").value(3))
                .andExpect(jsonPath("$.students.active").value(2))
                .andExpect(jsonPath("$.students.inactive").value(1));

        mockMvc.perform(
                        authenticatedRequest(
                                        put("/api/v1/students/{id}", lucasStudentAId),
                                        anaToken,
                                        academyAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bloqueado\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentId").value(lucasStudentAId.toString()))
                .andExpect(jsonPath("$.items[0].active").value(false));
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(persistedFirstDeactivatedAt.toString()));

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("STUDENT_DEACTIVATED"))
                .andExpect(jsonPath("$.items[0].origin").value("ACADEMY_SCOPE"))
                .andExpect(jsonPath("$.items[0].actorUserId").value(anaUserId.toString()))
                .andExpect(jsonPath("$.items[0].targetType").value("MEMBERSHIP"))
                .andExpect(jsonPath("$.items[0].targetId").value(lucasMembershipAId.toString()))
                .andExpect(jsonPath("$.items[1].action").value("STUDENT_DEACTIVATED"))
                .andExpect(jsonPath("$.items[1].targetId").value(lucasMembershipAId.toString()));

        // 2. Desativação de papel STUDENT em usuário com duplo papel e aluno pendente de ativação
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, anaStudentId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, pedroStudentAId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"));

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/academy/overview"), anaToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students.total").value(3))
                .andExpect(jsonPath("$.students.active").value(0))
                .andExpect(jsonPath("$.students.inactive").value(3))
                .andExpect(jsonPath("$.students.pendingActivation").value(0));

        // 3. Reativação restaura acesso em /auth/me, visão geral, edição PUT e audita STUDENT_REACTIVATED
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()));

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/academy/overview"), anaToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students.total").value(3))
                .andExpect(jsonPath("$.students.active").value(1))
                .andExpect(jsonPath("$.students.inactive").value(2))
                .andExpect(jsonPath("$.students.pendingActivation").value(0));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + lucasToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));

        mockMvc.perform(
                        authenticatedRequest(
                                        put("/api/v1/students/{id}", lucasStudentAId),
                                        anaToken,
                                        academyAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Reativado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Reativado"));

        mockMvc.perform(
                        get("/api/v1/admin/academies/{id}/audit-events", academyAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].action").value("STUDENT_REACTIVATED"))
                .andExpect(jsonPath("$.items[0].targetId").value(lucasMembershipAId.toString()))
                .andExpect(jsonPath("$.items[1].action").value("STUDENT_REACTIVATED"))
                .andExpect(jsonPath("$.items[1].targetId").value(lucasMembershipAId.toString()));

        // 4. Conta User INACTIVE bloqueia reativação (422) sem auditar e segurança/isolamento (401/403/404/422)
        User pedroUser = userRepository.findById(pedroUserId).orElseThrow();
        pedroUser.deactivate();
        userRepository.saveAndFlush(pedroUser);

        long auditsBeforeFailures = auditEventRepository.count();
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, pedroStudentAId, "reactivate"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(membershipRepository.findById(
                        studentRepository.findById(pedroStudentAId).orElseThrow().getMembershipId())
                        .orElseThrow()
                        .isActive())
                .isFalse();

        mockMvc.perform(patch("/api/v1/students/{id}/deactivate", lucasStudentAId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                lucasToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/reactivate", lucasStudentAId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/deactivate", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyAId, lucasStudentBId, "deactivate"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeFailures);

        // 5. Falha ao persistir auditoria reverte transacionalmente a desativação e academia inativa retorna 403
        doThrow(new DataAccessResourceFailureException("Falha simulada de auditoria"))
                .when(auditEventRepository)
                .saveAndFlush(any());
        try {
            mockMvc.perform(
                            authenticatedStudentPatch(
                                    anaToken, academyAId, lucasStudentAId, "deactivate"))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(auditEventRepository);
        }
        assertThat(membershipRepository.findById(lucasMembershipAId).orElseThrow().isActive())
                .isTrue();
        assertThat(membershipRepository.findById(lucasMembershipAId).orElseThrow().getDeactivatedAt())
                .isNull();
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeFailures);

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyBId, lucasStudentBId, "deactivate"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyBId, lucasStudentBId, "reactivate"))
                .andExpect(status().isForbidden());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(lucasToken)
                .doesNotContain(anaInvite)
                .doesNotContain(lucasInvite)
                .doesNotContain("Ana Aluna")
                .doesNotContain("Lucas Matriz")
                .doesNotContain("Lucas Reativado")
                .doesNotContain("Lucas Filial")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("+55 11 97777-1111")
                .doesNotContain("Pedro Pendente")
                .doesNotContain("pedro@fit.com");
    }

    @Test
    void updatesClearsAndPreservesStudentTrainingGoalWithIsolationAndSecurity(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        TwoAcademyStudentFixture fx = createTwoAcademyStudentFixture();
        String adminPassword = fx.adminPassword();
        String anaPassword = fx.anaPassword();
        String lucasPassword = fx.lucasPassword();
        String adminToken = fx.adminToken();
        UUID academyAId = fx.academyAId();
        UUID academyBId = fx.academyBId();
        String anaInvite = fx.anaInvite();
        String anaToken = fx.anaToken();
        UUID lucasStudentAId = fx.lucasStudentAId();
        String lucasInvite = fx.lucasInvite();
        String lucasToken = fx.lucasToken();
        UUID lucasStudentBId = fx.lucasStudentBId();
        UUID pedroStudentAId = fx.pedroStudentAId();
        UUID pedroUserId = fx.pedroUserId();

        // 1. Inicia nulo, grava em ativo e pendente com trim, sem auditoria V5 e sem vazar para Academia B
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));

        long auditsBeforeGoalUpdates = auditEventRepository.count();

        MvcResult setGoalResult =
                mockMvc.perform(
                                authenticatedStudentPatch(
                                                anaToken,
                                                academyAId,
                                                lucasStudentAId,
                                                "training-goal")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"trainingGoal\":\"  Hipertrofia e condicionamento  \"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                        .andExpect(jsonPath("$.name").value("Lucas Matriz"))
                        .andExpect(jsonPath("$.email").value("lucas@fit.com"))
                        .andExpect(jsonPath("$.phone").value("+55 11 97777-1111"))
                        .andExpect(
                                jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"))
                        .andReturn();
        JsonNode setGoalJson = objectMapper.readTree(setGoalResult.getResponse().getContentAsString());
        assertThat(Instant.parse(setGoalJson.path("updatedAt").asText()))
                .isAfter(Instant.parse(setGoalJson.path("createdAt").asText()));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, pedroStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Resistência inicial\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Resistência inicial"))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"));

        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeGoalUpdates);

        // Academia B permanece isolada com trainingGoal nulo
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentBId),
                                anaToken,
                                academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));

        // Visível em GET /{id} e GET /students (ALU-03 / ALU-04)
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"));
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "Lucas Matriz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].trainingGoal").value("Hipertrofia e condicionamento"));

        // 2. Preservação entre ALU-02 (PUT), ALU-05 (deactivate/reactivate) e ALU-01 (recadastro)
        mockMvc.perform(
                        authenticatedRequest(
                                        put("/api/v1/students/{id}", lucasStudentAId),
                                        anaToken,
                                        academyAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Editado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lucas Editado"))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"));

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"));

        // Leitura histórica mantém objetivo enquanto bloqueia alteração em vínculo inativo (422)
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Bloqueado Inativo\"}"))
                .andExpect(status().isUnprocessableEntity());
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getTrainingGoal())
                .isEqualTo("Hipertrofia e condicionamento");

        // Recadastro (ALU-01) de vínculo inativo preserva trainingGoal pré-existente
        registerStudent(
                anaToken,
                academyAId,
                "{\"name\":\"Lucas Retorno\",\"email\":\"lucas@fit.com\","
                        + "\"phone\":\"+55 11 96666-0000\"}");
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getTrainingGoal())
                .isEqualTo("Hipertrofia e condicionamento");

        // Reativação (ALU-05) preserva e desbloqueia limpeza (blank e null)
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia e condicionamento"));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Força máxima\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Força máxima"));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getTrainingGoal())
                .isNull();

        String exactMaxGoal = "b".repeat(Student.MAX_TRAINING_GOAL_LENGTH);
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"  " + exactMaxGoal + "  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(exactMaxGoal));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()));
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getTrainingGoal())
                .isNull();

        // 3. Validações, UserStatus.INACTIVE (422 + leitura histórica), segurança (401/403/422), cross-academy (404) e logs limpos
        String rejectedMarker = "SegredoObjetivo201";
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"trainingGoal\":\""
                                                + rejectedMarker
                                                + "x".repeat(200)
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        User pedroUser = userRepository.findById(pedroUserId).orElseThrow();
        pedroUser.deactivate();
        userRepository.saveAndFlush(pedroUser);
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, pedroStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Bloqueado Conta\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", pedroStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Resistência inicial"));

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", lucasStudentAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Anon\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        lucasToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Proprio Aluno\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", lucasStudentAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Admin Global\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-goal", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Ambiguo\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentBId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Cruzado\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyBId, lucasStudentBId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Academia Inativa\"}"))
                .andExpect(status().isForbidden());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(lucasToken)
                .doesNotContain(anaInvite)
                .doesNotContain(lucasInvite)
                .doesNotContain("Lucas Matriz")
                .doesNotContain("Lucas Editado")
                .doesNotContain("Lucas Retorno")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("+55 11 97777-1111")
                .doesNotContain("Pedro Pendente")
                .doesNotContain("pedro@fit.com")
                .doesNotContain("Hipertrofia e condicionamento")
                .doesNotContain("Resistência inicial")
                .doesNotContain("Força máxima")
                .doesNotContain(rejectedMarker);
    }

    @Test
    void updatesClearsAndPreservesStudentTrainingContextWithIsolationAndSecurity(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        TwoAcademyStudentFixture fx = createTwoAcademyStudentFixture();
        String adminPassword = fx.adminPassword();
        String anaPassword = fx.anaPassword();
        String lucasPassword = fx.lucasPassword();
        String adminToken = fx.adminToken();
        UUID academyAId = fx.academyAId();
        UUID academyBId = fx.academyBId();
        String anaInvite = fx.anaInvite();
        String anaToken = fx.anaToken();
        UUID lucasStudentAId = fx.lucasStudentAId();
        String lucasInvite = fx.lucasInvite();
        String lucasToken = fx.lucasToken();
        UUID lucasStudentBId = fx.lucasStudentBId();
        UUID pedroStudentAId = fx.pedroStudentAId();
        UUID pedroUserId = fx.pedroUserId();

        // 1. Inicia nulo, grava em ativo (INTERMEDIATE) e pendente (BEGINNER) com trim, sem V5 e sem vazar para Academia B
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        long auditsBeforeContextUpdates = auditEventRepository.count();

        MvcResult setContextResult =
                mockMvc.perform(
                                authenticatedStudentPatch(
                                                anaToken,
                                                academyAId,
                                                lucasStudentAId,
                                                "training-context")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {
                                                  "experienceLevel": "INTERMEDIATE",
                                                  "availability": "  Seg/Qua/Sex 18h-19h  ",
                                                  "observations": "  Histórico de tendinite patelar leve  "
                                                }
                                                """))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                        .andExpect(jsonPath("$.name").value("Lucas Matriz"))
                        .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                        .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h-19h"))
                        .andExpect(
                                jsonPath("$.observations")
                                        .value("Histórico de tendinite patelar leve"))
                        .andReturn();
        JsonNode setContextJson =
                objectMapper.readTree(setContextResult.getResponse().getContentAsString());
        assertThat(Instant.parse(setContextJson.path("updatedAt").asText()))
                .isAfter(Instant.parse(setContextJson.path("createdAt").asText()));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, pedroStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"BEGINNER\","
                                                + "\"availability\":\"Sábados manhã\","
                                                + "\"observations\":\"Primeira vivência em"
                                                + " musculação\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("BEGINNER"))
                .andExpect(jsonPath("$.availability").value("Sábados manhã"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Primeira vivência em musculação"))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"));

        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeContextUpdates);

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentBId),
                                anaToken,
                                academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        // Visível em GET /{id} e GET /students (ALU-03 / ALU-04)
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h-19h"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Histórico de tendinite patelar leve"));
        mockMvc.perform(authenticatedStudentsGet(anaToken, academyAId).param("q", "Lucas Matriz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.items[0].availability").value("Seg/Qua/Sex 18h-19h"))
                .andExpect(
                        jsonPath("$.items[0].observations")
                                .value("Histórico de tendinite patelar leve"));

        // 2. Preservação mútua entre ALU-02 (PUT), ALU-06 (training-goal), ALU-05 e ALU-01 (recadastro)
        mockMvc.perform(
                        authenticatedRequest(
                                        put("/api/v1/students/{id}", lucasStudentAId),
                                        anaToken,
                                        academyAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Editado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h-19h"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Histórico de tendinite patelar leve"));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Hipertrofia segura\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia segura"))
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h-19h"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Histórico de tendinite patelar leve"));

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 18h-19h"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Histórico de tendinite patelar leve"));

        // Leitura histórica mantém contexto enquanto vínculo inativo bloqueia alteração (422)
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"ADVANCED\"}"))
                .andExpect(status().isUnprocessableEntity());
        assertThat(studentRepository.findById(lucasStudentAId).orElseThrow().getExperienceLevel())
                .isEqualTo(ExperienceLevel.INTERMEDIATE);

        // Recadastro (ALU-01) de vínculo inativo preserva ALU-07
        registerStudent(
                anaToken,
                academyAId,
                "{\"name\":\"Lucas Retorno\",\"email\":\"lucas@fit.com\","
                        + "\"phone\":\"+55 11 96666-0000\"}");
        Student lucasAfterReenroll = studentRepository.findById(lucasStudentAId).orElseThrow();
        assertThat(lucasAfterReenroll.getExperienceLevel()).isEqualTo(ExperienceLevel.INTERMEDIATE);
        assertThat(lucasAfterReenroll.getAvailability()).isEqualTo("Seg/Qua/Sex 18h-19h");
        assertThat(lucasAfterReenroll.getObservations())
                .isEqualTo("Histórico de tendinite patelar leve");

        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(authenticatedStudentPatch(anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia segura"));

        // Limite exato 200/1000 com ADVANCED + preservação de trainingGoal, seguido de limpeza
        String exactAvailability = "d".repeat(Student.MAX_AVAILABILITY_LENGTH);
        String exactObservations = "n".repeat(Student.MAX_OBSERVATIONS_LENGTH);
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"ADVANCED\","
                                                + "\"availability\":\"  "
                                                + exactAvailability
                                                + "  \",\"observations\":\"  "
                                                + exactObservations
                                                + "  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia segura"))
                .andExpect(jsonPath("$.experienceLevel").value("ADVANCED"))
                .andExpect(jsonPath("$.availability").value(exactAvailability))
                .andExpect(jsonPath("$.observations").value(exactObservations));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":null,\"availability\":\"   \","
                                                + "\"observations\":\"   \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia segura"))
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"BEGINNER\","
                                                + "\"availability\":\"Noite\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("BEGINNER"));
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.availability").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").value(Matchers.nullValue()));

        // 3. Validações, UserStatus.INACTIVE (422 + leitura), segurança (401/403/422), cross-academy (404) e logs limpos
        String rejectedAvailabilityMarker = "SegredoDisp201";
        String rejectedObservationsMarker = "SegredoObs1001";
        MvcResult validationResult =
                mockMvc.perform(
                                authenticatedStudentPatch(
                                                anaToken,
                                                academyAId,
                                                lucasStudentAId,
                                                "training-context")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"availability\":\""
                                                        + rejectedAvailabilityMarker
                                                        + "x".repeat(200)
                                                        + "\",\"observations\":\""
                                                        + rejectedObservationsMarker
                                                        + "y".repeat(1000)
                                                        + "\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andExpect(jsonPath("$.errors.length()").value(2))
                        .andReturn();
        assertThat(validationResult.getResponse().getContentAsString())
                .doesNotContain("rejectedValue")
                .doesNotContain(rejectedAvailabilityMarker)
                .doesNotContain(rejectedObservationsMarker);

        MvcResult invalidEnumResult =
                mockMvc.perform(
                                authenticatedStudentPatch(
                                                anaToken,
                                                academyAId,
                                                lucasStudentAId,
                                                "training-context")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"experienceLevel\":\"PRO_ATHLETE\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(
                                content()
                                        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                        .andReturn();
        assertThat(invalidEnumResult.getResponse().getContentAsString())
                .doesNotContain("PRO_ATHLETE");

        assertThatThrownBy(
                        () ->
                                jdbcTemplate.update(
                                        "UPDATE students SET experience_level = 'PRO_ATHLETE'"
                                                + " WHERE id = ?",
                                        lucasStudentAId))
                .isInstanceOf(DataIntegrityViolationException.class);

        User pedroUser = userRepository.findById(pedroUserId).orElseThrow();
        pedroUser.deactivate();
        userRepository.saveAndFlush(pedroUser);
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, pedroStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"ADVANCED\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", pedroStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceLevel").value("BEGINNER"))
                .andExpect(jsonPath("$.availability").value("Sábados manhã"))
                .andExpect(
                        jsonPath("$.observations")
                                .value("Primeira vivência em musculação"));

        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", lucasStudentAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        lucasToken,
                                        academyAId,
                                        lucasStudentAId,
                                        "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", lucasStudentAId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/students/{id}/training-context", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentBId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyBId, lucasStudentBId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"experienceLevel\":\"BEGINNER\"}"))
                .andExpect(status().isForbidden());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(lucasToken)
                .doesNotContain(anaInvite)
                .doesNotContain(lucasInvite)
                .doesNotContain("Lucas Matriz")
                .doesNotContain("Lucas Editado")
                .doesNotContain("Lucas Retorno")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("+55 11 97777-1111")
                .doesNotContain("Pedro Pendente")
                .doesNotContain("pedro@fit.com")
                .doesNotContain("Seg/Qua/Sex 18h-19h")
                .doesNotContain("Histórico de tendinite patelar leve")
                .doesNotContain("Sábados manhã")
                .doesNotContain("Primeira vivência em musculação")
                .doesNotContain("Hipertrofia segura")
                .doesNotContain(rejectedAvailabilityMarker)
                .doesNotContain(rejectedObservationsMarker)
                .doesNotContain("PRO_ATHLETE");
    }

    @Test
    void retrievesConsolidatedStudentProfileInSingleQueryAcrossStatesIsolationAndSecurity(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        TwoAcademyStudentFixture fx = createTwoAcademyStudentFixture();
        String adminPassword = fx.adminPassword();
        String anaPassword = fx.anaPassword();
        String lucasPassword = fx.lucasPassword();
        String adminToken = fx.adminToken();
        UUID academyAId = fx.academyAId();
        UUID academyBId = fx.academyBId();
        String anaInvite = fx.anaInvite();
        String anaToken = fx.anaToken();
        UUID lucasStudentAId = fx.lucasStudentAId();
        UUID lucasMembershipAId = fx.lucasMembershipAId();
        UUID lucasUserId = fx.lucasUserId();
        String lucasInvite = fx.lucasInvite();
        String lucasToken = fx.lucasToken();
        UUID lucasStudentBId = fx.lucasStudentBId();
        UUID pedroStudentAId = fx.pedroStudentAId();
        UUID pedroUserId = fx.pedroUserId();

        mockMvc.perform(
                        authenticatedRequest(
                                        put("/api/v1/students/{id}", lucasStudentAId),
                                        anaToken,
                                        academyAId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Lucas Perfil\",\"phone\":\"+55 11 98888-2222\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Força e mobilidade\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"ADVANCED\","
                                                + "\"availability\":\"Ter/Qui 07h\","
                                                + "\"observations\":\"Sem restrições"
                                                + " articulares\"}"))
                .andExpect(status().isOk());

        long auditsBeforeProfileReads = auditEventRepository.count();

        // 1. Consulta única no repositório (zero N+1) e resposta consolidada para aluno ativo
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean previousStatsEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertThat(
                            studentRepository.findProfileByIdAndAcademyIdAndRole(
                                    lucasStudentAId, academyAId, MembershipRole.STUDENT))
                    .isPresent();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        } finally {
            statistics.setStatisticsEnabled(previousStatsEnabled);
        }

        MvcResult activeProfileResult =
                mockMvc.perform(
                                authenticatedRequest(
                                        get("/api/v1/students/{id}/profile", lucasStudentAId),
                                        anaToken,
                                        academyAId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                        .andExpect(jsonPath("$.membershipId").value(lucasMembershipAId.toString()))
                        .andExpect(jsonPath("$.userId").value(lucasUserId.toString()))
                        .andExpect(jsonPath("$.academy.academyId").value(academyAId.toString()))
                        .andExpect(jsonPath("$.academy.name").value("FitManager Matriz"))
                        .andExpect(jsonPath("$.academy.active").value(true))
                        .andExpect(jsonPath("$.registration.name").value("Lucas Perfil"))
                        .andExpect(jsonPath("$.registration.email").value("lucas@fit.com"))
                        .andExpect(jsonPath("$.registration.phone").value("+55 11 98888-2222"))
                        .andExpect(jsonPath("$.membership.active").value(true))
                        .andExpect(jsonPath("$.membership.userStatus").value("ACTIVE"))
                        .andExpect(jsonPath("$.membership.deactivatedAt").value(Matchers.nullValue()))
                        .andExpect(
                                jsonPath("$.trainingProfile.trainingGoal")
                                        .value("Força e mobilidade"))
                        .andExpect(jsonPath("$.trainingProfile.experienceLevel").value("ADVANCED"))
                        .andExpect(jsonPath("$.trainingProfile.availability").value("Ter/Qui 07h"))
                        .andExpect(
                                jsonPath("$.trainingProfile.observations")
                                        .value("Sem restrições articulares"))
                        .andExpect(jsonPath("$.generatedAt").isNotEmpty())
                        .andReturn();
        JsonNode activeProfileJson =
                objectMapper.readTree(activeProfileResult.getResponse().getContentAsString());
        assertThat(Instant.parse(activeProfileJson.path("generatedAt").asText()))
                .isAfterOrEqualTo(
                        Instant.parse(activeProfileJson.path("registration").path("updatedAt").asText()));

        // 2. Estados PENDING_ACTIVATION, desativado, reativado e usuário INACTIVE
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", pedroStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registration.name").value("Pedro Pendente"))
                .andExpect(jsonPath("$.membership.active").value(true))
                .andExpect(jsonPath("$.membership.userStatus").value("PENDING_ACTIVATION"))
                .andExpect(jsonPath("$.membership.deactivatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value(Matchers.nullValue()));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membership.active").value(false))
                .andExpect(jsonPath("$.membership.deactivatedAt").isNotEmpty())
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value("Força e mobilidade"))
                .andExpect(jsonPath("$.trainingProfile.experienceLevel").value("ADVANCED"));

        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membership.active").value(true))
                .andExpect(jsonPath("$.membership.deactivatedAt").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value("Força e mobilidade"))
                .andExpect(jsonPath("$.trainingProfile.experienceLevel").value("ADVANCED"));

        User pedroUser = userRepository.findById(pedroUserId).orElseThrow();
        pedroUser.deactivate();
        userRepository.saveAndFlush(pedroUser);
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", pedroStudentAId),
                                anaToken,
                                academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registration.name").value("Pedro Pendente"))
                .andExpect(jsonPath("$.membership.userStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value(Matchers.nullValue()))
                .andExpect(
                        jsonPath("$.trainingProfile.experienceLevel").value(Matchers.nullValue()));

        // Academia B mantém perfil próprio independente e isolado
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentBId),
                                anaToken,
                                academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academy.academyId").value(academyBId.toString()))
                .andExpect(jsonPath("$.academy.name").value("FitManager Filial"))
                .andExpect(jsonPath("$.registration.name").value("Lucas Filial"))
                .andExpect(jsonPath("$.trainingProfile.trainingGoal").value(Matchers.nullValue()));

        // 3. Segurança (401/403/422), cross-academy 404, 400 e sem novos eventos V5
        mockMvc.perform(get("/api/v1/students/{id}/profile", lucasStudentAId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentAId),
                                lucasToken,
                                academyAId))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/profile", lucasStudentAId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        get("/api/v1/students/{id}/profile", lucasStudentAId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentBId),
                                anaToken,
                                academyAId))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", "invalido"),
                                anaToken,
                                academyAId))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}/profile", lucasStudentBId),
                                anaToken,
                                academyBId))
                .andExpect(status().isForbidden());

        // Leituras de perfil não geram eventos V5 adicionais (apenas deactivate, reactivate e academy/deactivate somam 3)
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeProfileReads + 3L);

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(lucasToken)
                .doesNotContain(anaInvite)
                .doesNotContain(lucasInvite)
                .doesNotContain("Lucas Perfil")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("+55 11 98888-2222")
                .doesNotContain("Pedro Pendente")
                .doesNotContain("pedro@fit.com")
                .doesNotContain("Força e mobilidade")
                .doesNotContain("Ter/Qui 07h")
                .doesNotContain("Sem restrições articulares");
    }

    @Test
    void allowsStudentSelfConsultationInSingleQueryHidingObservationsAndEnforcingScope(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        TwoAcademyStudentFixture fx = createTwoAcademyStudentFixture();
        String adminPassword = fx.adminPassword();
        String anaPassword = fx.anaPassword();
        String lucasPassword = fx.lucasPassword();
        String adminToken = fx.adminToken();
        UUID academyAId = fx.academyAId();
        UUID academyBId = fx.academyBId();
        String anaInvite = fx.anaInvite();
        String anaToken = fx.anaToken();
        UUID lucasStudentAId = fx.lucasStudentAId();
        UUID lucasMembershipAId = fx.lucasMembershipAId();
        UUID lucasUserId = fx.lucasUserId();
        String lucasInvite = fx.lucasInvite();
        String lucasToken = fx.lucasToken();
        UUID lucasStudentBId = fx.lucasStudentBId();
        String claraPassword = "ClaraPassword!2026";

        // Cadastra aluna exclusiva da Academia A (sem X-Academy-Id) e usuário duplo papel na mesma Academia A
        JsonNode claraANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Clara Unica\",\"email\":\"clara@fit.com\","
                                + "\"phone\":\"+55 11 98888-7777\"}");
        UUID claraStudentAId = UUID.fromString(claraANode.path("studentId").asText());
        String claraInvite = claraANode.path("activationToken").asText();
        String claraToken = activateAndLogin("clara@fit.com", claraInvite, claraPassword);

        // Promove Ana (já PROFESSIONAL na Matriz) também a STUDENT na Matriz para validar duplo papel
        JsonNode anaDualNode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Ana Aluna Dupla\",\"email\":\"ana@fit.com\"}");
        UUID anaStudentAId = UUID.fromString(anaDualNode.path("studentId").asText());

        // Preenche objetivo, contexto e OBSERVAÇÕES em Lucas Matriz e Clara Unica
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Hipertrofia limpa\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, lucasStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"INTERMEDIATE\","
                                                + "\"availability\":\"Seg/Qua/Sex 19h\","
                                                + "\"observations\":\"Nota privada restrita ao"
                                                + " instrutor\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, claraStudentAId, "training-goal")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"trainingGoal\":\"Condicionamento geral\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                        anaToken, academyAId, claraStudentAId, "training-context")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"experienceLevel\":\"BEGINNER\","
                                                + "\"availability\":\"Ter/Qui manhã\","
                                                + "\"observations\":\"Observação confidencial"
                                                + " interna\"}"))
                .andExpect(status().isOk());

        long auditsBeforeSelfReads = auditEventRepository.count();

        // 1. Query única sem N+1 e sem SELECT em observations
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean previousStatsEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        try {
            statistics.clear();
            assertThat(
                            studentRepository.findSelfByUserIdAndAcademyIdAndRole(
                                    lucasUserId, academyAId, MembershipRole.STUDENT))
                    .isPresent();
            assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        } finally {
            statistics.setStatisticsEnabled(previousStatsEnabled);
        }

        // 2. Aluna única resolve academia automaticamente sem header e não recebe observations
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .header("Authorization", "Bearer " + claraToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(claraStudentAId.toString()))
                .andExpect(jsonPath("$.academy.academyId").value(academyAId.toString()))
                .andExpect(jsonPath("$.academy.name").value("FitManager Matriz"))
                .andExpect(jsonPath("$.registration.name").value("Clara Unica"))
                .andExpect(jsonPath("$.registration.email").value("clara@fit.com"))
                .andExpect(jsonPath("$.registration.phone").value("+55 11 98888-7777"))
                .andExpect(jsonPath("$.membership.active").value(true))
                .andExpect(jsonPath("$.membership.userStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.trainingGoal").value("Condicionamento geral"))
                .andExpect(jsonPath("$.experienceLevel").value("BEGINNER"))
                .andExpect(jsonPath("$.availability").value("Ter/Qui manhã"))
                .andExpect(jsonPath("$.observations").doesNotExist())
                .andExpect(jsonPath("$.generatedAt").isNotEmpty());

        // 3. Multi-academia (422 sem header) e seleção isolada por X-Academy-Id
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .header("Authorization", "Bearer " + lucasToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()))
                .andExpect(jsonPath("$.membershipId").value(lucasMembershipAId.toString()))
                .andExpect(jsonPath("$.userId").value(lucasUserId.toString()))
                .andExpect(jsonPath("$.academy.academyId").value(academyAId.toString()))
                .andExpect(jsonPath("$.registration.name").value("Lucas Matriz"))
                .andExpect(jsonPath("$.trainingGoal").value("Hipertrofia limpa"))
                .andExpect(jsonPath("$.experienceLevel").value("INTERMEDIATE"))
                .andExpect(jsonPath("$.availability").value("Seg/Qua/Sex 19h"))
                .andExpect(jsonPath("$.observations").doesNotExist());

        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(lucasStudentBId.toString()))
                .andExpect(jsonPath("$.academy.academyId").value(academyBId.toString()))
                .andExpect(jsonPath("$.academy.name").value("FitManager Filial"))
                .andExpect(jsonPath("$.registration.name").value("Lucas Filial"))
                .andExpect(jsonPath("$.trainingGoal").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.observations").doesNotExist());

        // Duplo papel (Ana é STUDENT+PROFESSIONAL na Matriz -> 200; apenas PROFESSIONAL na Filial -> 403)
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), anaToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(anaStudentAId.toString()))
                .andExpect(jsonPath("$.registration.name").value("Ana Aluna Dupla"))
                .andExpect(jsonPath("$.observations").doesNotExist());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), anaToken, academyBId))
                .andExpect(status().isForbidden());

        // Roteamento literal /me vs /{studentId} e bloqueios 401/403
        mockMvc.perform(get("/api/v1/students/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/{id}", "nao-e-uuid"),
                                anaToken,
                                academyAId))
                .andExpect(status().isBadRequest());

        // Desativação do vínculo de aluno (ALU-05) bloqueia /me imediatamente (403); reativação restaura 200
        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyAId, lucasStudentAId, "deactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyAId))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        authenticatedStudentPatch(
                                anaToken, academyAId, lucasStudentAId, "reactivate"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(lucasStudentAId.toString()));

        // Desativação da conta de usuário bloqueia com 401; desativação da academia bloqueia com 403
        User claraUser =
                userRepository
                        .findByEmailIgnoreCase("clara@fit.com")
                        .orElseThrow();
        claraUser.deactivate();
        userRepository.saveAndFlush(claraUser);
        mockMvc.perform(
                        get("/api/v1/students/me")
                                .header("Authorization", "Bearer " + claraToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyBId))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/reactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(
                        authenticatedRequest(
                                get("/api/v1/students/me"), lucasToken, academyBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(lucasStudentBId.toString()));

        // Leituras de autoatendimento não geram eventos V5 adicionais (deactivate + reactivate + academy/deactivate + academy/reactivate = +4)
        assertThat(auditEventRepository.count()).isEqualTo(auditsBeforeSelfReads + 4L);

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(lucasPassword)
                .doesNotContain(claraPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(lucasToken)
                .doesNotContain(claraToken)
                .doesNotContain(anaInvite)
                .doesNotContain(lucasInvite)
                .doesNotContain(claraInvite)
                .doesNotContain("Clara Unica")
                .doesNotContain("clara@fit.com")
                .doesNotContain("+55 11 98888-7777")
                .doesNotContain("Lucas Matriz")
                .doesNotContain("lucas@fit.com")
                .doesNotContain("Ana Aluna Dupla")
                .doesNotContain("Hipertrofia limpa")
                .doesNotContain("Condicionamento geral")
                .doesNotContain("Seg/Qua/Sex 19h")
                .doesNotContain("Ter/Qui manhã")
                .doesNotContain("Nota privada restrita ao instrutor")
                .doesNotContain("Observação confidencial interna");
    }

    private MockHttpServletRequestBuilder authenticatedStudentsGet(String token, UUID academyId) {
        return authenticatedRequest(get("/api/v1/students"), token, academyId);
    }

    private MockHttpServletRequestBuilder authenticatedStudentPatch(
            String token, UUID academyId, UUID studentId, String action) {
        return authenticatedRequest(
                patch("/api/v1/students/{id}/" + action, studentId), token, academyId);
    }

    private MockHttpServletRequestBuilder authenticatedRequest(
            MockHttpServletRequestBuilder builder, String token, UUID academyId) {
        return builder.header("Authorization", "Bearer " + token)
                .header(SecurityAuthorizationService.ACADEMY_ID_HEADER, academyId.toString());
    }

    private UUID createAcademy(String adminToken, String payload) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(payload))
                        .andExpect(status().isCreated())
                        .andReturn();
        return UUID.fromString(
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .path("id")
                        .asText());
    }

    private JsonNode linkProfessional(
            String adminToken, UUID academyId, String name, String email) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies/{id}/professionals", academyId)
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String activateAndLogin(String email, String token, String password) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk());
        return loginAndExtractToken(email, password);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .path("accessToken")
                .asText();
    }

    private String registerAdminAndLogin(String password) throws Exception {
        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(password),
                        true));
        return loginAndExtractToken("admin@fitmanager.com", password);
    }

    private JsonNode registerStudent(String token, UUID academyId, String payload)
            throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/students")
                                        .header("Authorization", "Bearer " + token)
                                        .header(
                                                SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                                academyId.toString())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(payload))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private TwoAcademyStudentFixture createTwoAcademyStudentFixture() throws Exception {
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String lucasPassword = "LucasPassword!2026";

        String adminToken = registerAdminAndLogin(adminPassword);
        UUID academyAId = createAcademy(adminToken, "{\"name\":\"FitManager Matriz\"}");
        UUID academyBId = createAcademy(adminToken, "{\"name\":\"FitManager Filial\"}");

        JsonNode anaLink = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        String anaInvite = anaLink.path("activationToken").asText();
        String anaToken = activateAndLogin("ana@fit.com", anaInvite, anaPassword);
        linkProfessional(adminToken, academyBId, "Ana Souza", "ana@fit.com");

        JsonNode lucasANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Lucas Matriz\",\"email\":\"lucas@fit.com\","
                                + "\"phone\":\"+55 11 97777-1111\"}");
        UUID lucasStudentAId = UUID.fromString(lucasANode.path("studentId").asText());
        UUID lucasMembershipAId = UUID.fromString(lucasANode.path("membershipId").asText());
        UUID lucasUserId = UUID.fromString(lucasANode.path("userId").asText());
        String lucasInvite = lucasANode.path("activationToken").asText();
        String lucasToken = activateAndLogin("lucas@fit.com", lucasInvite, lucasPassword);

        JsonNode lucasBNode =
                registerStudent(
                        anaToken,
                        academyBId,
                        "{\"name\":\"Lucas Filial\",\"email\":\"lucas@fit.com\"}");
        UUID lucasStudentBId = UUID.fromString(lucasBNode.path("studentId").asText());

        JsonNode pedroANode =
                registerStudent(
                        anaToken,
                        academyAId,
                        "{\"name\":\"Pedro Pendente\",\"email\":\"pedro@fit.com\"}");
        UUID pedroStudentAId = UUID.fromString(pedroANode.path("studentId").asText());
        UUID pedroUserId = UUID.fromString(pedroANode.path("userId").asText());

        return new TwoAcademyStudentFixture(
                adminPassword,
                anaPassword,
                lucasPassword,
                adminToken,
                academyAId,
                academyBId,
                anaInvite,
                anaToken,
                lucasStudentAId,
                lucasMembershipAId,
                lucasUserId,
                lucasInvite,
                lucasToken,
                lucasStudentBId,
                pedroStudentAId,
                pedroUserId);
    }

    private record TwoAcademyStudentFixture(
            String adminPassword,
            String anaPassword,
            String lucasPassword,
            String adminToken,
            UUID academyAId,
            UUID academyBId,
            String anaInvite,
            String anaToken,
            UUID lucasStudentAId,
            UUID lucasMembershipAId,
            UUID lucasUserId,
            String lucasInvite,
            String lucasToken,
            UUID lucasStudentBId,
            UUID pedroStudentAId,
            UUID pedroUserId) {}
}
