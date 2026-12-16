package com.shopsphere.user.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.user.service.AdminMfaService;
import com.shopsphere.user.api.AuthDtos.AdminMfaOperatorRecoveryView;
import com.shopsphere.user.api.AuthDtos.AdminMfaRecoveryCodes;

import java.util.List;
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


    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachProtectedOperatorRecoveryHandlers() throws Exception {
        AdminMfaOperatorRecoveryView view = new AdminMfaOperatorRecoveryView(
                "request-1", "admin-2", "admin-1", null, "INC-123",
                "Administrator lost authenticator and recovery codes.", "PENDING",
                null, null, null);
        org.mockito.Mockito.when(adminMfa.createOperatorRecoveryRequest(
                "admin-2", "INC-123",
                "Administrator lost authenticator and recovery codes.", "123456"))
                .thenReturn(view);
        org.mockito.Mockito.when(adminMfa.listPendingOperatorRecoveryRequests())
                .thenReturn(List.of(view));
        org.mockito.Mockito.when(adminMfa.approveOperatorRecoveryRequest("request-1", "123456"))
                .thenReturn(view);
        org.mockito.Mockito.when(adminMfa.cancelOperatorRecoveryRequest("request-1"))
                .thenReturn(view);

        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests")
                        .contentType("application/json")
                        .content("{\\"targetUserId\\":\\"admin-2\\",\\"caseReference\\":\\"INC-123\\",\\"reason\\":\\"Administrator lost authenticator and recovery codes.\\",\\"currentCode\\":\\"123456\\"}"))
                .andExpect(status().isCreated());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/auth/admin-mfa/operator-recovery/requests"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests/request-1/approve")
                        .contentType("application/json").content("{\\"currentCode\\":\\"123456\\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/admin-mfa/operator-recovery/requests/request-1/cancel"))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(adminMfa).createOperatorRecoveryRequest(
                "admin-2", "INC-123",
                "Administrator lost authenticator and recovery codes.", "123456");
        org.mockito.Mockito.verify(adminMfa).listPendingOperatorRecoveryRequests();
        org.mockito.Mockito.verify(adminMfa).approveOperatorRecoveryRequest("request-1", "123456");
        org.mockito.Mockito.verify(adminMfa).cancelOperatorRecoveryRequest("request-1");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachRecoveryCodeRegenerationHandler() throws Exception {
        org.mockito.Mockito.when(adminMfa.regenerateRecoveryCodes("123456"))
                .thenReturn(new AdminMfaRecoveryCodes(List.of("recovery-code-1")));

        mvc.perform(post("/api/auth/admin-mfa/recovery-codes/regenerate")
                        .contentType("application/json")
                        .content("{\\"currentCode\\":\\"123456\\"}"))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(adminMfa).regenerateRecoveryCodes("123456");
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachAuthenticatorReplacementStartHandler() throws Exception {
        org.mockito.Mockito.when(adminMfa.beginAuthenticatorReplacement("123456"))
                .thenReturn("replacement-ticket");

        mvc.perform(post("/api/auth/admin-mfa/replacement/start")
                        .contentType("application/json")
                        .content("{\\"currentCode\\":\\"123456\\"}"))
                .andExpect(status().isOk());

        org.mockito.Mockito.verify(adminMfa).beginAuthenticatorReplacement("123456");
    }

}
