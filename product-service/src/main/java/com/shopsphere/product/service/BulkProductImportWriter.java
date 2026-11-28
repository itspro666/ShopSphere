package com.shopsphere.product.service;

import com.shopsphere.product.domain.Product;
import com.shopsphere.product.repo.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Isolates the short database transaction from remote image and currency HTTP calls. */
@Service
public class BulkProductImportWriter {
    private final ProductRepository products;
    private final CatalogCacheInvalidator cacheInvalidator;

    public BulkProductImportWriter(ProductRepository products, CatalogCacheInvalidator cacheInvalidator) {
        this.products = products;
        this.cacheInvalidator = cacheInvalidator;
    }

    @Transactional
    public void persist(List<Product> batch) {
        Set<String> skus = batch.stream().map(Product::getSku).collect(Collectors.toSet());
        Set<String> existing = products.findAllBySkuIn(skus).stream()
                .map(Product::getSku).map(sku -> sku.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        boolean duplicate = batch.stream().anyMatch(product -> existing.contains(product.getSku().toUpperCase(Locale.ROOT)));
        if (duplicate) {
            throw new AdminOperationConflictException(
                    "A SKU was added by another request while this batch was being validated. No products were imported; refresh and retry.");
        }
        try {
            products.saveAllAndFlush(batch);
        } catch (DataIntegrityViolationException exception) {
            throw new AdminOperationConflictException(
                    "A SKU was added by another request while this batch was being validated. No products were imported; refresh and retry.");
        }
        cacheInvalidator.invalidateAfterCommit();
    }
}
