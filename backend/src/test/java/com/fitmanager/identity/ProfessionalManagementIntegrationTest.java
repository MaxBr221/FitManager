package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.SecurityAuthorizationService;
import com.fitmanager.support.IntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class ProfessionalManagementIntegrationTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private ActivationTokenRepository activationTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void managesProfessionalsLifecycleWithIsolationReissuanceAndDeactivationCascade(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        String adminPassword = "AdminPassword!2026";
        String anaPassword = "AnaPassword!2026";
        String brunoPassword = "BrunoPassword!2026";
        String eduardoPassword = "EduardoPassword!2026";
        String cesarPassword = "CesarPassword!2026";
        String danielaPassword = "DanielaPassword!2026";

        userRepository.saveAndFlush(
                User.createActive(
                        "Admin SaaS",
                        "admin@fitmanager.com",
                        passwordEncoder.encode(adminPassword),
                        true));
        String adminToken = loginAndExtractToken("admin@fitmanager.com", adminPassword);

        UUID academyAId = createAcademy(adminToken, "Academia A");
        UUID academyBId = createAcademy(adminToken, "Academia B");

        JsonNode anaLink = linkProfessional(adminToken, academyAId, "Ana Souza", "ana@fit.com");
        String anaToken = activateAndLogin("ana@fit.com", anaLink.path("activationToken").asText(), anaPassword);

        JsonNode brunoLink = linkProfessional(adminToken, academyAId, "Bruno Silva", "bruno@fit.com");
        UUID brunoMembershipId = UUID.fromString(brunoLink.path("membershipId").asText());
        String firstBrunoToken = brunoLink.path("activationToken").asText();

        JsonNode eduardoLinkB = linkProfessional(adminToken, academyBId, "Eduardo Costa", "edu@fit.com");
        UUID eduardoBMembershipId = UUID.fromString(eduardoLinkB.path("membershipId").asText());
        String eduardoInvite = eduardoLinkB.path("activationToken").asText();
        String eduardoToken = activateAndLogin("edu@fit.com", eduardoInvite, eduardoPassword);

        Academy academyA = academyRepository.findById(academyAId).orElseThrow();
        User cesar =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Cesar Inativo",
                                "cesar@fit.com",
                                passwordEncoder.encode(cesarPassword),
                                false));
        UserAcademyMembership cesarInactive =
                UserAcademyMembership.grant(cesar, academyA, MembershipRole.PROFESSIONAL);
        cesarInactive.deactivate();
        UUID cesarMembershipId = membershipRepository.saveAndFlush(cesarInactive).getId();

        User daniela =
                userRepository.saveAndFlush(
                        User.createActive(
                                "Daniela Aluna",
                                "daniela@fit.com",
                                passwordEncoder.encode(danielaPassword),
                                false));
        UUID danielaStudentMembershipId =
                membershipRepository
                        .saveAndFlush(
                                UserAcademyMembership.grant(
                                        daniela, academyA, MembershipRole.STUDENT))
                        .getId();

        // 1. Listagem ordenada e filtrada por active sem expor alunos nem profissionais de outra academia
        mockMvc.perform(get("/api/v1/professionals").header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Ana Souza"))
                .andExpect(jsonPath("$[1].name").value("Bruno Silva"))
                .andExpect(jsonPath("$[2].name").value("Cesar Inativo"));

        mockMvc.perform(
                        get("/api/v1/professionals")
                                .param("active", "true")
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(
                        get("/api/v1/professionals")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].membershipId").value(cesarMembershipId.toString()))
                .andExpect(jsonPath("$[0].deactivatedAt").isNotEmpty());

        // 2. Consulta por ID e política anti-enumeração (404 para outra academia ou papel STUDENT)
        mockMvc.perform(
                        get("/api/v1/professionals/{id}", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bruno@fit.com"))
                .andExpect(jsonPath("$.userStatus").value("PENDING_ACTIVATION"));

        mockMvc.perform(
                        get("/api/v1/professionals/{id}", eduardoBMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        mockMvc.perform(
                        get("/api/v1/professionals/{id}", danielaStudentMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyAId,
                                        eduardoBMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // 3. Reemissão de convite revoga token anterior e ativa conta com novo token
        MvcResult academyReissue =
                mockMvc.perform(
                                post(
                                                "/api/v1/professionals/{id}/reissue-invite",
                                                brunoMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activationToken").isNotEmpty())
                        .andReturn();
        String secondBrunoToken =
                objectMapper
                        .readTree(academyReissue.getResponse().getContentAsString())
                        .path("activationToken")
                        .asText();

        MvcResult adminReissue =
                mockMvc.perform(
                                post(
                                                "/api/v1/admin/academies/{academyId}/professionals/{id}/reissue-invite",
                                                academyAId,
                                                brunoMembershipId)
                                        .header("Authorization", "Bearer " + adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.activationToken").isNotEmpty())
                        .andReturn();
        String thirdBrunoToken =
                objectMapper
                        .readTree(adminReissue.getResponse().getContentAsString())
                        .path("activationToken")
                        .asText();

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + firstBrunoToken
                                                + "\",\"password\":\""
                                                + brunoPassword
                                                + "\"}"))
                .andExpect(status().isUnprocessableEntity());

        String brunoToken = activateAndLogin("bruno@fit.com", thirdBrunoToken, brunoPassword);

        mockMvc.perform(
                        post("/api/v1/professionals/{id}/reissue-invite", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        post("/api/v1/professionals/{id}/reissue-invite", cesarMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isUnprocessableEntity());

        // 4. Atualização cadastral preserva e-mail, bloqueia usuário multi-academia pelo escopo local e libera via Admin
        mockMvc.perform(
                        put("/api/v1/professionals/{id}", brunoMembershipId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"  Bruno Ribeiro  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bruno Ribeiro"))
                .andExpect(jsonPath("$.email").value("bruno@fit.com"));

        mockMvc.perform(
                        put("/api/v1/professionals/{id}", cesarMembershipId)
                                .header("Authorization", "Bearer " + brunoToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Inativo\"}"))
                .andExpect(status().isUnprocessableEntity());

        JsonNode eduardoLinkA =
                linkProfessional(adminToken, academyAId, "Eduardo Costa", "edu@fit.com");
        UUID eduardoAMembershipId = UUID.fromString(eduardoLinkA.path("membershipId").asText());

        mockMvc.perform(
                        put("/api/v1/professionals/{id}", eduardoAMembershipId)
                                .header("Authorization", "Bearer " + anaToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Eduardo Bloqueado\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        put(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyAId,
                                        eduardoAMembershipId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Eduardo Gomes\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Eduardo Gomes"))
                .andExpect(jsonPath("$.email").value("edu@fit.com"));

        // 5. Desativação e reativação idempotente preservando histórico, conta User e outras academias
        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", eduardoAMembershipId)
                                .header("Authorization", "Bearer " + eduardoToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isUnprocessableEntity());

        MvcResult deactivatedEduardoA =
                mockMvc.perform(
                                patch(
                                                "/api/v1/professionals/{id}/deactivate",
                                                eduardoAMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.active").value(false))
                        .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                        .andReturn();
        String deactivatedAtTimestamp =
                objectMapper
                        .readTree(deactivatedEduardoA.getResponse().getContentAsString())
                        .path("deactivatedAt")
                        .asText();

        MvcResult deactivatedEduardoASecond =
                mockMvc.perform(
                                patch("/api/v1/professionals/{id}/deactivate", eduardoAMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.active").value(false))
                        .andExpect(jsonPath("$.deactivatedAt").isNotEmpty())
                        .andReturn();
        String secondDeactivatedAtTimestamp =
                objectMapper
                        .readTree(deactivatedEduardoASecond.getResponse().getContentAsString())
                        .path("deactivatedAt")
                        .asText();
        assertThat(Instant.parse(secondDeactivatedAtTimestamp))
                .isCloseTo(Instant.parse(deactivatedAtTimestamp), within(1, ChronoUnit.MICROS));

        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/deactivate", eduardoAMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.deactivatedAt").value(secondDeactivatedAtTimestamp));

        // Mesmo JWT perde acesso em Academy A imediatamente, mas opera normalmente em Academy B
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + eduardoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(jsonPath("$.memberships[0].academyId").value(academyBId.toString()));

        mockMvc.perform(
                        get("/api/v1/professionals")
                                .header("Authorization", "Bearer " + eduardoToken)
                                .header(
                                        SecurityAuthorizationService.ACADEMY_ID_HEADER,
                                        academyAId.toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/professionals").header("Authorization", "Bearer " + eduardoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].membershipId").value(eduardoBMembershipId.toString()));

        // Histórico preservado e reativação restaura acesso em Academy A sem reemitir JWT
        mockMvc.perform(
                        get("/api/v1/professionals")
                                .param("active", "false")
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].active").value(false))
                .andExpect(jsonPath("$[0].deactivatedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].active").value(false))
                .andExpect(jsonPath("$[1].deactivatedAt").isNotEmpty());

        MvcResult reactivatedEduardoA =
                mockMvc.perform(
                                patch(
                                                "/api/v1/professionals/{id}/reactivate",
                                                eduardoAMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.active").value(true))
                        .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()))
                        .andReturn();
        String firstReactivatedUpdatedAt =
                objectMapper
                        .readTree(reactivatedEduardoA.getResponse().getContentAsString())
                        .path("updatedAt")
                        .asText();

        MvcResult reactivatedEduardoASecond =
                mockMvc.perform(
                                patch(
                                                "/api/v1/professionals/{id}/reactivate",
                                                eduardoAMembershipId)
                                        .header("Authorization", "Bearer " + anaToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.active").value(true))
                        .andExpect(jsonPath("$.deactivatedAt").value(Matchers.nullValue()))
                        .andReturn();
        String secondReactivatedUpdatedAt =
                objectMapper
                        .readTree(reactivatedEduardoASecond.getResponse().getContentAsString())
                        .path("updatedAt")
                        .asText();
        assertThat(Instant.parse(secondReactivatedUpdatedAt))
                .isCloseTo(
                        Instant.parse(firstReactivatedUpdatedAt), within(1, ChronoUnit.MICROS));

        mockMvc.perform(
                        patch("/api/v1/professionals/{id}/reactivate", eduardoAMembershipId)
                                .header("Authorization", "Bearer " + anaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.updatedAt").value(secondReactivatedUpdatedAt));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + eduardoToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(2));

        // Admin desativa e reativa qualquer profissional e respeita bloqueio para User INACTIVE
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                        academyAId,
                                        brunoMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyAId,
                                        brunoMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        String inactiveGlobalPassword = "InactiveUser!2026";
        User inactiveGlobalUser =
                User.createActive(
                        "Usuario Suspenso",
                        "suspenso@fit.com",
                        passwordEncoder.encode(inactiveGlobalPassword),
                        false);
        inactiveGlobalUser.deactivate();
        inactiveGlobalUser = userRepository.saveAndFlush(inactiveGlobalUser);
        UserAcademyMembership suspendedMembership =
                UserAcademyMembership.grant(
                        inactiveGlobalUser, academyA, MembershipRole.PROFESSIONAL);
        suspendedMembership.deactivate();
        UUID suspendedMembershipId = membershipRepository.saveAndFlush(suspendedMembership).getId();

        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyAId,
                                        suspendedMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity());

        // 6. Academia desativada permite leitura histórica pelo Admin e bloqueia mutações
        mockMvc.perform(
                        patch("/api/v1/admin/academies/{id}/deactivate", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(
                        get("/api/v1/admin/academies/{academyId}/professionals", academyBId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Eduardo Gomes"));

        mockMvc.perform(
                        get(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyBId,
                                        eduardoBMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.membershipId").value(eduardoBMembershipId.toString()))
                .andExpect(jsonPath("$.name").value("Eduardo Gomes"));

        mockMvc.perform(
                        put(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}",
                                        academyBId,
                                        eduardoBMembershipId)
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Bloqueado\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/deactivate",
                                        academyBId,
                                        eduardoBMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        patch(
                                        "/api/v1/admin/academies/{academyId}/professionals/{id}/reactivate",
                                        academyBId,
                                        eduardoBMembershipId)
                                .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(inactiveGlobalPassword)
                .doesNotContain(adminPassword)
                .doesNotContain(anaPassword)
                .doesNotContain(brunoPassword)
                .doesNotContain(eduardoPassword)
                .doesNotContain(cesarPassword)
                .doesNotContain(danielaPassword)
                .doesNotContain(adminToken)
                .doesNotContain(anaToken)
                .doesNotContain(brunoToken)
                .doesNotContain(eduardoToken)
                .doesNotContain(firstBrunoToken)
                .doesNotContain(secondBrunoToken)
                .doesNotContain(thirdBrunoToken)
                .doesNotContain(eduardoInvite);
    }

    private UUID createAcademy(String adminToken, String name) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/admin/academies")
                                        .header("Authorization", "Bearer " + adminToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\"}"))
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
                                        .content(
                                                "{\"name\":\""
                                                        + name
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String activateAndLogin(String email, String token, String password) throws Exception {
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + token
                                                + "\",\"password\":\""
                                                + password
                                                + "\"}"))
                .andExpect(status().isOk());
        return loginAndExtractToken(email, password);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + password
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .path("accessToken")
                .asText();
    }
}
