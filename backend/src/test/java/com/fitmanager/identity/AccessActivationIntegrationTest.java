package com.fitmanager.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.academy.Academy;
import com.fitmanager.academy.AcademyRepository;
import com.fitmanager.common.exception.BusinessRuleException;
import com.fitmanager.common.exception.ResourceNotFoundException;
import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.FitManagerUserDetailsService;
import com.fitmanager.support.IntegrationTest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@Import(AccessActivationIntegrationTest.MutableClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class AccessActivationIntegrationTest {

    private static final UUID PROVISIONING_ACTOR_ID = UUID.randomUUID();

    private static final Instant BASE_INSTANT = Instant.parse("2026-12-03T15:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class MutableClockConfig {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(BASE_INSTANT);
        }
    }

    static final class MutableClock extends Clock {

        private final AtomicReference<Instant> current;

        MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(now -> now.plus(duration));
        }

        void reset() {
            current.set(BASE_INSTANT);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }

    @Autowired
    private Flyway flyway;

    @Autowired
    private MutableClock testClock;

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

    @Autowired
    private AccessActivationService activationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private FitManagerUserDetailsService userDetailsService;

    @Autowired
    private MockMvc mockMvc;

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
    void appliesV3MigrationActivatesPendingAccountWithBcryptAndBlocksTokenReuse() {
        assertThat(flyway.info().applied())
                .extracting(m -> m.getVersion().getVersion())
                .contains("1", "2", "3");

        Academy academy = academyRepository.saveAndFlush(Academy.create("FitManager Matriz"));
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ProvisionAccessResult invite =
                provisioningService.provisionInAcademy(
                        scope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Fernanda Dias", "Fernanda@Fit.com", MembershipRole.STUDENT));

        ActivationResult activated =
                activationService.activate(invite.activationToken(), "SenhaSegura!2026");

        assertThat(activated.userId()).isEqualTo(invite.userId());
        assertThat(activated.email()).isEqualTo("fernanda@fit.com");
        assertThat(activated.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(activated.activatedAt()).isEqualTo(BASE_INSTANT);

        UserDetails loaded = userDetailsService.loadUserByUsername("fernanda@fit.com");
        assertThat(loaded).isInstanceOf(AuthenticatedUser.class);
        assertThat(loaded.isEnabled()).isTrue();
        assertThat(loaded.getPassword()).startsWith("$2");
        assertThat(passwordEncoder.matches("SenhaSegura!2026", loaded.getPassword())).isTrue();
        assertThat(((AuthenticatedUser) loaded).resolveAcademyScope(null).academyId())
                .isEqualTo(academy.getId());

        assertThatThrownBy(() -> activationService.activate(invite.activationToken(), "OutraSenha123!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");
    }

    @Test
    void rejectsRevokedExpiredUnknownTokensAndPasswordsExceedingBcrypt72Utf8Bytes() {
        Academy academy = academyRepository.saveAndFlush(Academy.create("FitManager Sul"));
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ProvisionAccessResult firstInvite =
                provisioningService.provisionInAcademy(
                        scope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Lucas", "lucas@fit.com", MembershipRole.STUDENT));
        ReissueActivationResult secondInvite =
                provisioningService.reissueActivationInvite(scope, "lucas@fit.com");

        assertThatThrownBy(() -> activationService.activate(firstInvite.activationToken(), "SenhaValida1!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");

        String multibyteOver72Bytes = "á".repeat(40);
        assertThatThrownBy(() -> activationService.activate(secondInvite.activationToken(), multibyteOver72Bytes))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8.");

        testClock.advance(Duration.ofHours(48).plusSeconds(1));
        assertThatThrownBy(() -> activationService.activate(secondInvite.activationToken(), "SenhaValida1!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");

        assertThatThrownBy(() -> activationService.activate("token-inexistente", "SenhaValida1!"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Token de ativação inválido ou expirado.");
    }

    @Test
    void activatesAccountViaHttpEndpointProtectsApiV1AndBlocksReissueForInactiveMembership()
            throws Exception {
        Academy academyA = academyRepository.saveAndFlush(Academy.create("Academia A"));
        Academy academyB = academyRepository.saveAndFlush(Academy.create("Academia B"));
        AcademyScope scopeA = new AcademyScope(academyA.getId(), Set.of(MembershipRole.PROFESSIONAL));
        AcademyScope scopeB = new AcademyScope(academyB.getId(), Set.of(MembershipRole.PROFESSIONAL));

        provisioningService.provisionInAcademy(
                scopeA, PROVISIONING_ACTOR_ID,
                new ProvisionAcademyAccessCommand(
                        "Marina", "marina@fit.com", MembershipRole.STUDENT));
        UserAcademyMembership inactiveMembershipA =
                membershipRepository
                        .findByUserIdAndAcademyIdAndRole(
                                userRepository.findByEmailIgnoreCase("marina@fit.com").orElseThrow().getId(),
                                academyA.getId(),
                                MembershipRole.STUDENT)
                        .orElseThrow();
        inactiveMembershipA.deactivate();
        membershipRepository.saveAndFlush(inactiveMembershipA);

        ProvisionAccessResult inviteB =
                provisioningService.provisionInAcademy(
                        scopeB, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Marina", "marina@fit.com", MembershipRole.STUDENT));

        assertThatThrownBy(() -> provisioningService.reissueActivationInvite(scopeA, "marina@fit.com"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Usuário não encontrado.");

        String body = "{\"token\":\"" + inviteB.activationToken() + "\",\"password\":\"SenhaForte!2026\"}";
        MvcResult response =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.userId").value(inviteB.userId().toString()))
                        .andExpect(jsonPath("$.email").value("marina@fit.com"))
                        .andExpect(jsonPath("$.status").value("ACTIVE"))
                        .andReturn();

        assertThat(response.getResponse().getContentAsString())
                .doesNotContain("passwordHash")
                .doesNotContain("SenhaForte!2026")
                .doesNotContain(inviteB.activationToken());

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Token de ativação inválido ou expirado."));

        mockMvc.perform(get("/api/v1/protected-probe")).andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesUtf872ByteBoundaryAndUniqueBcryptSaltsAcrossPostgresAndHttp(
            CapturedOutput output) throws Exception {
        int logBaseline = output.getOut().length();
        Academy academy = academyRepository.saveAndFlush(Academy.create("FitManager Cripto"));
        AcademyScope scope = new AcademyScope(academy.getId(), Set.of(MembershipRole.PROFESSIONAL));

        ProvisionAccessResult inviteOne =
                provisioningService.provisionInAcademy(
                        scope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Paulo", "paulo@fit.com", MembershipRole.STUDENT));
        ProvisionAccessResult inviteTwo =
                provisioningService.provisionInAcademy(
                        scope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Carla", "carla@fit.com", MembershipRole.STUDENT));
        ProvisionAccessResult inviteOverLimit =
                provisioningService.provisionInAcademy(
                        scope, PROVISIONING_ACTOR_ID,
                        new ProvisionAcademyAccessCommand(
                                "Rafael", "rafael@fit.com", MembershipRole.STUDENT));

        String exact72Utf8Password = "á".repeat(36);
        String over72Utf8Password = "á".repeat(36) + "a";
        String over72AsciiPassword = "a".repeat(73);

        mockMvc.perform(
                        post("/api/v1/auth/activate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"token\":\""
                                                + inviteOne.activationToken()
                                                + "\",\"password\":\""
                                                + exact72Utf8Password
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        activationService.activate(inviteTwo.activationToken(), exact72Utf8Password);

        String hashOne = userRepository.findByEmailIgnoreCase("paulo@fit.com").orElseThrow().getPasswordHash();
        String hashTwo = userRepository.findByEmailIgnoreCase("carla@fit.com").orElseThrow().getPasswordHash();
        assertThat(hashOne)
                .startsWith("$2a$10$")
                .isNotEqualTo(hashTwo)
                .doesNotContain(exact72Utf8Password);
        assertThat(passwordEncoder.matches(exact72Utf8Password, hashOne)).isTrue();
        assertThat(passwordEncoder.matches(exact72Utf8Password, hashTwo)).isTrue();

        mockMvc.perform(
                        post("/api/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"paulo@fit.com\",\"password\":\""
                                                + exact72Utf8Password
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"));

        MvcResult overUtf8Result =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"token\":\""
                                                        + inviteOverLimit.activationToken()
                                                        + "\",\"password\":\""
                                                        + over72Utf8Password
                                                        + "\"}"))
                        .andExpect(status().isUnprocessableEntity())
                        .andExpect(
                                jsonPath("$.detail")
                                        .value("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8."))
                        .andReturn();

        MvcResult overAsciiResult =
                mockMvc.perform(
                                post("/api/v1/auth/activate")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"token\":\""
                                                        + inviteOverLimit.activationToken()
                                                        + "\",\"password\":\""
                                                        + over72AsciiPassword
                                                        + "\"}"))
                        .andExpect(status().isUnprocessableEntity())
                        .andExpect(
                                jsonPath("$.detail")
                                        .value("Senha deve ter entre 8 caracteres e 72 bytes em UTF-8."))
                        .andReturn();

        assertThat(overUtf8Result.getResponse().getContentAsString())
                .doesNotContain(over72Utf8Password);
        assertThat(overAsciiResult.getResponse().getContentAsString())
                .doesNotContain(over72AsciiPassword);

        String logs = output.getOut().substring(logBaseline);
        assertThat(logs)
                .doesNotContain(exact72Utf8Password)
                .doesNotContain(over72Utf8Password)
                .doesNotContain(over72AsciiPassword)
                .doesNotContain(inviteOne.activationToken())
                .doesNotContain(hashOne)
                .doesNotContain(hashTwo);
    }
}
