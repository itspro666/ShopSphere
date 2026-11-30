package com.shopsphere.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopsphere.product.api.ProductDtos.CreateProduct;
import com.shopsphere.product.api.ProductDtos.ProductView;
import com.shopsphere.product.domain.Product;
import com.shopsphere.product.repo.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;

@Service
public class CatalogService {
    private final ProductRepository repo;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final CatalogCacheInvalidator cacheInvalidator;

    public CatalogService(ProductRepository repo, StringRedisTemplate redis,
                          ObjectMapper mapper, CatalogCacheInvalidator cacheInvalidator) {
        this.repo = repo;
        this.redis = redis;
        this.mapper = mapper;
        this.cacheInvalidator = cacheInvalidator;
    }

    @Transactional(readOnly = true)
    public List<ProductView> search(String query) {
        return search(query, null);
    }

    @Transactional(readOnly = true)
    public List<ProductView> search(String query, String category) {
        String normalizedQuery = query == null || query.isBlank()
                ? null : query.trim().toLowerCase(Locale.ROOT);
        String normalizedCategory = category == null || category.isBlank()
                ? null : category.trim();
        String cacheKey = resolveCacheKey(normalizedQuery, normalizedCategory);
        if (cacheKey != null) {
            try {
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null) {
                    return Arrays.asList(mapper.readValue(cached, ProductView[].class));
                }
            } catch (Exception ignored) {
                // Cache failures never prevent catalogue browsing.
            }
        }

        List<Product> catalogueProducts = normalizedQuery == null && normalizedCategory == null
                ? repo.findTop30ByActiveTrueOrderByCreatedAtDesc()
                : repo.searchActiveCatalogue(normalizedQuery, normalizedCategory);
        List<ProductView> result = catalogueProducts.stream()
                .filter(Product::isActive)
                .map(this::view)
                .toList();

        if (cacheKey != null) {
            try {
                redis.opsForValue().set(cacheKey, mapper.writeValueAsString(result), Duration.ofSeconds(45));
            } catch (Exception ignored) {
                // Cache failures never prevent catalogue browsing.
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<String> categories() {
        return repo.findActiveCategories();
    }

    @Transactional(readOnly = true)
    public ProductView get(String id) {
        return repo.findById(id).filter(Product::isActive).map(this::view)
                .orElseThrow(() -> new NoSuchElementException("Product not found"));
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ProductView create(CreateProduct request) {
        String sku = request.sku().trim();
        if (repo.existsBySkuIgnoreCase(sku)) {
            throw new AdminOperationConflictException("A product with SKU '" + sku + "' already exists.");
        }
        try {
            Product product = repo.saveAndFlush(new Product(sku, request.name().trim(), request.description(),
                    request.category().trim(), request.price(), request.stock(), normalizeImageUrl(request.imageUrl())));
            cacheInvalidator.invalidateAfterCommit();
            return view(product);
        } catch (DataIntegrityViolationException exception) {
            throw new AdminOperationConflictException("A product with this SKU already exists.");
        }
    }

    private String resolveCacheKey(String query, String category) {
        try {
            String version = redis.opsForValue().get(CatalogCacheInvalidator.VERSION_KEY);
            return "catalog:v:" + (version == null ? "0" : version) + ":q:" +
                    (query == null ? "" : query) + ":category:" +
                    (category == null ? "" : category.toLowerCase(Locale.ROOT));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private ProductView view(Product product) {
        return new ProductView(product.getId(), product.getSku(), product.getName(), product.getDescription(),
                product.getCategory(), product.getPrice(), product.getAvailableStock(), product.getImageUrl());
    }

    private String normalizeImageUrl(String value) {
        if (value == null || value.isBlank()) return null;
        String url = value.trim();
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw new IllegalArgumentException("Product image URL must use HTTPS");
            }
            return url;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Product image URL must be a valid HTTPS URL");
        }
    }
}
