package com.shopsphere.product.config;

import com.shopsphere.common.security.JwtAuthenticationFilter;
import com.shopsphere.common.security.JwtTokenService;
import com.shopsphere.product.service.AdminCatalogService;
import com.shopsphere.product.service.CatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = com.shopsphere.product.api.ProductController.class)
@ContextConfiguration(classes = {com.shopsphere.product.api.ProductController.class, SecurityConfig.class, JwtAuthenticationFilter.class})
class ProductAdminSecurityTest {

    @Autowired
    private MockMvc mvc;

    @MockBean
    private JwtTokenService tokens;

    @MockBean
    private CatalogService catalog;

    @MockBean
    private AdminCatalogService adminCatalog;

    @Test
    void adminCatalogueReadRequiresAuthenticationAtHttpLayer() throws Exception {
        mvc.perform(get("/api/products/admin/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadAdminCatalogue() throws Exception {
        mvc.perform(get("/api/products/admin/summary"))
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyProductCreateRequiresAuthenticationAtHttpLayer() throws Exception {
        mvc.perform(post("/api/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotUseLegacyProductCreateEndpoint() throws Exception {
        mvc.perform(post("/api/products"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicCatalogueBrowsingRemainsUnauthenticated() throws Exception {
        mvc.perform(get("/api/products"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReachProtectedCatalogueSummary() throws Exception {
        mvc.perform(get("/api/products/admin/summary"))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(adminCatalog).summary();
    }

}
