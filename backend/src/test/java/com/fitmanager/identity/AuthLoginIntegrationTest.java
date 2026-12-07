package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.support.IntegrationTest;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@Import(AccessActivationIntegrationTest.MutableClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthLoginIntegrationTest {

    private static final UUID PROVISIONING_ACTOR_ID = UUID.randomUUID();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessActivationIntegrationTest.MutableClock testClock;

    @Autowired
    private AcademyRepository academyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserAcademyMembershipRepository membershipRepository;

    @Autowired
    private ActivationTokenRepository activationTokenRepository;

    @Autowired
    private AccessProvisioningService provisioningService;

    @BeforeEach
    @AfterEach
    void resetState() {
        testClock.reset();
        activationTokenRepository.deleteAllInBatch();
        membershipRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        academyRepository.deleteAllInBatch();
    }

    @Test
    void authenticatesViaHttpReadsMeRejectsDeactivatedUserAndExpiresTokenDeterministically(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();

        Academy activeAcademy = academyRepository.saveAndFlush(Academy.create("FitManager Matriz"));
        Academy secondActiveAcademy =
                academyRepository.saveAndFlush(Academy.create("FitManager Filial"));
        Academy inactiveAcademy =
                academyRepository.saveAndFlush(Academy.create("FitManager Desativada"));
        inactiveAcademy.deactivate();
        academyRepository.saveAndFlush(inactiveAcademy);

        AcademyScope professionalScope =
                new AcademyScope(activeAcademy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ProvisionAccessResult pendingInvite =
                provisioningService.provisionInAcademy(
                        professionalScope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Ana Silva", "Ana.Silva@FitManager.com", MembershipRole.PROFESSIONAL));

        // Conta pendente de ativação não pode autenticar e recebe erro 401 uniforme
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ana.silva@fitmanager.com\",\"password\":\"SenhaForte!2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + pendingInvite.activationToken()
                                                + "\",\"password\":\"SenhaForte!2026\"}"))
                .andExpect(status().isOk());

        // Adiciona segundo vínculo ativo em outra academia ativa, vínculo em academia desativada e vínculo inativo na matriz
        User persistedUser =
                userRepository.findByEmailIgnoreCase("ana.silva@fitmanager.com").orElseThrow();
        UserAcademyMembership secondActiveMembership =
                membershipRepository.saveAndFlush(
                        UserAcademyMembership.grant(
                                persistedUser, secondActiveAcademy, MembershipRole.STUDENT));
        UserAcademyMembership deactivatedMembership =
                UserAcademyMembership.grant(persistedUser, activeAcademy, MembershipRole.STUDENT);
        deactivatedMembership.deactivate();
        membershipRepository.saveAndFlush(deactivatedMembership);
        membershipRepository.saveAndFlush(
                UserAcademyMembership.grant(
                        persistedUser, inactiveAcademy, MembershipRole.PROFESSIONAL));

        // Senha incorreta e e-mail inexistente retornam erro 401 uniforme
        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ana.silva@fitmanager.com\",\"password\":\"SenhaErrada!99\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"naoexiste@fitmanager.com\",\"password\":\"SenhaForte!2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));

        // Login válido normaliza e-mail, ignora header Bearer obsoleto em rota pública e retorna somente vínculos ativos
        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .header("Authorization", "Bearer stale-invalid-jwt")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\"token-inexistente\",\"password\":\"SenhaForte!2026\"}"))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(
                        get("/actuator/health")
                                .header("Authorization", "Bearer stale-invalid-jwt"))
                .andExpect(status().isOk());

        MvcResult loginResult =
                mockMvc.perform(
                                post("/api/v1/auth/login")
                                        .header("Authorization", "Bearer stale-invalid-jwt")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\"  ANA.SILVA@fitmanager.com \",\"password\":\"SenhaForte!2026\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.tokenType").value("Bearer"))
                        .andExpect(jsonPath("$.expiresIn").value(3600))
                        .andExpect(jsonPath("$.user.id").value(persistedUser.getId().toString()))
                        .andExpect(jsonPath("$.user.memberships.length()").value(2))
                        .andExpect(
                                jsonPath("$.user.memberships[*].academyId")
                                        .value(
                                                Matchers.containsInAnyOrder(
                                                        activeAcademy.getId().toString(),
                                                        secondActiveAcademy.getId().toString())))
                        .andExpect(
                                jsonPath("$.user.memberships[*].role")
                                        .value(Matchers.containsInAnyOrder("PROFESSIONAL", "STUDENT")))
                        .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.path("accessToken").asText();
        assertThat(accessToken).isNotBlank();

        // Acesso autenticado a /api/v1/auth/me com Bearer válido refletindo múltiplas academias ativas
        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(persistedUser.getId().toString()))
                .andExpect(jsonPath("$.email").value("ana.silva@fitmanager.com"))
                .andExpect(jsonPath("$.memberships.length()").value(2))
                .andExpect(
                        jsonPath("$.memberships[*].academyId")
                                .value(
                                        Matchers.containsInAnyOrder(
                                                activeAcademy.getId().toString(),
                                                secondActiveAcademy.getId().toString())));

        // Desativação de vínculo ou academia após o login reflete imediatamente em /me
        secondActiveMembership.deactivate();
        membershipRepository.saveAndFlush(secondActiveMembership);

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(
                        jsonPath("$.memberships[0].academyId")
                                .value(activeAcademy.getId().toString()));

        secondActiveAcademy.deactivate();
        academyRepository.saveAndFlush(secondActiveAcademy);
        secondActiveMembership.reactivate();
        membershipRepository.saveAndFlush(secondActiveMembership);

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberships.length()").value(1))
                .andExpect(
                        jsonPath("$.memberships[0].academyId")
                                .value(activeAcademy.getId().toString()));

        // Token adulterado deve retornar 401
        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken + "tampered"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", Matchers.startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        // Desativação da conta bloqueia imediatamente mesmo com JWT dentro da validade
        persistedUser.deactivate();
        userRepository.saveAndFlush(persistedUser);

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ana.silva@fitmanager.com\",\"password\":\"SenhaForte!2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));

        // Reativação restaura acesso enquanto o token não expirou; após 1h+1s o JWT expira
        persistedUser.reactivate();
        userRepository.saveAndFlush(persistedUser);

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        testClock.advance(Duration.ofHours(1).plusSeconds(1));

        mockMvc.perform(
                        get("/api/v1/auth/me")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain("SenhaForte!2026")
                .doesNotContain("SenhaErrada!99")
                .doesNotContain(accessToken);
    }
}
