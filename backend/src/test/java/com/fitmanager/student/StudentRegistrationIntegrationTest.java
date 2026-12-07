package com.fitmanager.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.audit.AdministrativeAuditEventRepository;
import com.fitmanager.identity.ActivationTokenRepository;
import com.fitmanager.identity.User;
import com.fitmanager.identity.UserAcademyMembership;
import com.fitmanager.identity.UserAcademyMembershipRepository;
import com.fitmanager.identity.UserRepository;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestPasswordHashes;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class StudentRegistrationIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired private Flyway flyway;
    @Autowired private MockMvc mockMvc;
    @Autowired private AdministrativeAuditEventRepository auditEventRepository;
    @Autowired private ActivationTokenRepository activationTokenRepository;
    @Autowired private UserAcademyMembershipRepository membershipRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AcademyRepository academyRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoSpyBean private StudentRepository studentRepository;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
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
                .contains("1", "2", "3", "4", "5", "6");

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
}
