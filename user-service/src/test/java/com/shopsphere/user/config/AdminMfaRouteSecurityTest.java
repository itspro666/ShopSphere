package com.shopsphere.user.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.service.AdminMfaService;
import com.shopsphere.user.service.OAuth2LoginFailureHandler;
import com.shopsphere.user.service.OAuth2LoginSuccessHandler;
import com.shopsphere.user.service.ShopSphereOAuth2UserService;
import com.shopsphere.user.service.ShopSphereOidcUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = com.shopsphere.user.api.AdminMfaController.class)
@ContextConfiguration(classes = {com.shopsphere.user.api.AdminMfaController.class, SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminMfaRouteSecurityTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private StringRedisTemplate redis;

    @MockBean
    private JwtTokenService tokens;

    @MockBean
    private ShopSphereOAuth2UserService oauth2UserService;

    @MockBean
    private ShopSphereOidcUserService oidcUserService;

    @MockBean
    private OAuth2LoginSuccessHandler successHandler;

    @MockBean
    private OAuth2LoginFailureHandler failureHandler;

    @MockBean
    private ClientRegistrationRepository registrations;

    @MockBean
    private OAuth2AuthorizationRequestResolver authorizationRequestResolver;

    @MockBean
    private AdminMfaService adminMfa;

    @Test
    void authenticatorReplacementStartRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/replacement/start")
                        .contentType("application/json")
                        .content("{\"currentCode\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotStartAuthenticatorReplacement() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/replacement/start")
                        .contentType("application/json")
                        .content("{\"currentCode\":\"123456\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void recoveryCodeRegenerationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/recovery-codes/regenerate"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotRegenerateAdminRecoveryCodes() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/recovery-codes/regenerate"))
                .andExpect(status().isForbidden());
    }
    @Test
    void operatorRecoveryRequestRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests")
                        .contentType("application/json")
                        .content("{\"targetUserId\":\"admin-2\",\"caseReference\":\"INC-123\",\"reason\":\"Administrator lost authenticator and recovery codes.\",\"currentCode\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotCreateOperatorRecoveryRequest() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests")
                        .contentType("application/json")
                        .content("{\"targetUserId\":\"admin-2\",\"caseReference\":\"INC-123\",\"reason\":\"Administrator lost authenticator and recovery codes.\",\"currentCode\":\"123456\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void operatorRecoveryApprovalRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests/request-1/approve")
                        .contentType("application/json").content("{\"currentCode\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotListOperatorRecoveryRequests() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/auth/admin-mfa/operator-recovery/requests"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotApproveOperatorRecoveryRequest() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests/request-1/approve")
                        .contentType("application/json")
                        .content("{\"currentCode\":\"123456\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotCancelOperatorRecoveryRequest() throws Exception {
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests/request-1/cancel"))
                .andExpect(status().isForbidden());
    }

}
