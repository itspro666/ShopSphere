package com.shopsphere.product.api;

import com.shopsphere.product.api.AdminProductDtos.AdminProductAuditPage;
import com.shopsphere.product.api.AdminProductDtos.AdminProductView;
import com.shopsphere.product.api.AdminProductDtos.BulkImportResult;
import com.shopsphere.product.api.AdminProductDtos.CreateAdminProductRequest;
import com.shopsphere.product.api.AdminProductDtos.PermanentDeleteRequest;
import com.shopsphere.product.api.AdminProductDtos.ProductDeleteResult;
import com.shopsphere.product.api.AdminProductDtos.ProductPage;
import com.shopsphere.product.api.AdminProductDtos.ProductStatusRequest;
import com.shopsphere.product.api.AdminProductDtos.ProductSummary;
import com.shopsphere.product.api.AdminProductDtos.UpdateAdminProductRequest;
import com.shopsphere.product.api.ProductDtos.CreateProduct;
import com.shopsphere.product.api.ProductDtos.ProductView;
import com.shopsphere.product.service.AdminCatalogService;
import com.shopsphere.product.service.CatalogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final CatalogService service;
    private final AdminCatalogService adminService;

    public ProductController(CatalogService service, AdminCatalogService adminService) {
        this.service = service;
        this.adminService = adminService;
    }

    @GetMapping
    public List<ProductView> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category
    ) {
        return service.search(q, category);
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return service.categories();
    }

    @GetMapping("/{id}")
    public ProductView get(@PathVariable String id) {
        return service.get(id);
    }

    /** Legacy Admin create endpoint retained for compatibility. */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ProductView create(@Valid @RequestBody CreateProduct request) {
        return service.create(request);
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductPage adminProducts(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return adminService.page(q, page, size);
    }

    @PostMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView createAdminProduct(@Valid @RequestBody CreateAdminProductRequest request) {
        return adminService.create(request);
    }

    @PutMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView updateAdminProduct(
            @PathVariable String id,
            @Valid @RequestBody UpdateAdminProductRequest request
    ) {
        return adminService.update(id, request);
    }

    /** Soft delete: keeps the product and its history; it simply leaves the storefront. */
    @PatchMapping("/admin/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView changeProductStatus(
            @PathVariable String id,
            @Valid @RequestBody ProductStatusRequest request
    ) {
        return adminService.changeStatus(id, request);
    }

    /** Exceptional hard delete. The backend always requires ADMIN and an audited reason. */
    @DeleteMapping("/admin/{id}/permanent")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductDeleteResult permanentlyDelete(
            @PathVariable String id,
            @Valid @RequestBody PermanentDeleteRequest request
    ) {
        return adminService.permanentlyDelete(id, request);
    }

    @GetMapping("/admin/deletion-audit")
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductAuditPage deletionAudit(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return adminService.deletionAudit(page, size);
    }

    @GetMapping("/admin/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductSummary adminSummary() {
        return adminService.summary();
    }

    @GetMapping("/admin/low-stock")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AdminProductView> lowStock() {
        return adminService.lowStock();
    }

    @GetMapping(value = "/admin/import-template", produces = "text/csv")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> importTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=shopsphere-products-template.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(adminService.csvTemplate().getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping(value = "/admin/bulk-import", consumes = "text/csv", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BulkImportResult> bulkImport(@RequestBody String csv) {
        BulkImportResult result = adminService.importCsv(csv);
        // A completed partial import is a successful HTTP operation; row failures are in the result body.
        return ResponseEntity.ok(result);
    }
}
