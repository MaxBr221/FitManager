package com.fitmanager;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitmanager.common.tenancy.MembershipRole;
import com.fitmanager.identity.User;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.support.IntegrationTest;
import com.fitmanager.support.TestPasswordHashes;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class HealthEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsUpWithoutInternalDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void nonHealthActuatorEndpointsAreRestrictedAndNotExposed() throws Exception {
        mockMvc.perform(get("/actuator/beans")).andExpect(status().isUnauthorized());

        User regularUser =
                User.createActive(
                        "Regular",
                        "regular@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        false);
        AuthenticatedUser regularPrincipal = AuthenticatedUser.from(regularUser, List.of());
        var regularAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        regularPrincipal,
                        null,
                        AuthorityUtils.createAuthorityList("ROLE_" + MembershipRole.PROFESSIONAL.name()));
        mockMvc.perform(get("/actuator/beans").with(authentication(regularAuth)))
                .andExpect(status().isForbidden());

        User adminUser =
                User.createActive(
                        "Admin",
                        "admin@fitmanager.com",
                        TestPasswordHashes.VALID_BCRYPT_HASH,
                        true);
        AuthenticatedUser adminPrincipal = AuthenticatedUser.from(adminUser, List.of());
        var adminAuth =
                UsernamePasswordAuthenticationToken.authenticated(
                        adminPrincipal, null, adminPrincipal.getAuthorities());
        mockMvc.perform(get("/actuator/beans").with(authentication(adminAuth)))
                .andExpect(status().isNotFound());
    }
}
