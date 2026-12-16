package com.shopsphere.product.config;

import com.shopsphere.product.api.AdminProductDtos.BulkImportResult;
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


    @Test
    void anonymousCannotDownloadAdminImportTemplate() throws Exception {
        mvc.perform(get("/api/products/admin/import-template"))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotDownloadAdminImportTemplate() throws Exception {
        mvc.perform(get("/api/products/admin/import-template"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    void anonymousCannotSubmitBulkProductImport() throws Exception {
        mvc.perform(post("/api/products/admin/bulk-import")
                        .contentType("text/csv")
                        .content("sku,name,category,price,stock\nSKU-1,Item,Books,10.00,1"))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotSubmitBulkProductImport() throws Exception {
        mvc.perform(post("/api/products/admin/bulk-import")
                        .contentType("text/csv")
                        .content("sku,name,category,price,stock\nSKU-1,Item,Books,10.00,1"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }


    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanSubmitBulkProductImport() throws Exception {
        String csv = "sku,name,category,price,stock\\nSKU-1,Item,Books,10.00,1";
        BulkImportResult result = new BulkImportResult(true, 1, 1, java.util.List.of());
        org.mockito.Mockito.when(adminCatalog.importCsv(csv)).thenReturn(result);

        mvc.perform(post("/api/products/admin/bulk-import")
                        .contentType("text/csv")
                        .content(csv))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.successful").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.importedCount").value(1));

        org.mockito.Mockito.verify(adminCatalog).importCsv(csv);
    }

    @Test
    void anonymousCannotPermanentlyDeleteProduct() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/products/admin/product-1/permanent")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate product record\"}"))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotPermanentlyDeleteProduct() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/products/admin/product-1/permanent")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate product record\"}"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    void anonymousCannotReadProductDeletionAudit() throws Exception {
        mvc.perform(get("/api/products/admin/deletion-audit"))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    void customerCannotReadProductDeletionAudit() throws Exception {
        mvc.perform(get("/api/products/admin/deletion-audit"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(adminCatalog);
    }

}
