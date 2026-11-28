package com.shopsphere.product.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AdminProductDtos {
    private AdminProductDtos() { }

    public record ProductPage(
            List<AdminProductView> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) { }

    public record AdminProductView(
            String id, String sku, String name, String description, String category,
            BigDecimal price, int availableStock, String imageUrl, boolean active
    ) { }

    public record ProductSummary(
            long totalProducts,
            long activeProducts,
            long activeCategories,
            long inactiveProducts,
            long totalUnits,
            long lowStockProducts
    ) { }

    public record CreateAdminProductRequest(
            @NotBlank @Size(max = 60) String sku,
            @NotBlank @Size(max = 160) String name,
            @Size(max = 2_000) String description,
            @NotBlank @Size(max = 80) String category,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull @Min(0) @Max(1_000_000) Integer stock,
            @Size(max = 2_048) String imageUrl
    ) { }

    /** Stock is deliberately excluded; stock changes belong to audited inventory operations. */
    public record UpdateAdminProductRequest(
            @NotBlank @Size(max = 60) String sku,
            @NotBlank @Size(max = 160) String name,
            @Size(max = 2_000) String description,
            @NotBlank @Size(max = 80) String category,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @Size(max = 2_048) String imageUrl
    ) { }

    public record ProductStatusRequest(
            @NotNull Boolean active,
            @Size(max = 500) String reason
    ) { }

    public record PermanentDeleteRequest(
            @NotBlank @Size(max = 500) String reason
    ) { }

    public record ProductDeleteResult(
            String productId,
            String sku,
            String auditId,
            String message
    ) { }

    public record AdminProductAuditView(
            String id,
            String productId,
            String sku,
            String productName,
            String productCategory,
            BigDecimal productPrice,
            int availableStock,
            String action,
            String reason,
            String actorEmail,
            Instant createdAt
    ) { }

    public record AdminProductAuditPage(
            List<AdminProductAuditView> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) { }

    public record ImportRowError(int row, String sku, String message) { }

    public record BulkImportResult(
            boolean successful,
            int totalRows,
            int importedCount,
            List<ImportRowError> errors
    ) { }
}
