package com.shopsphere.product.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.product.api.AdminProductDtos.*;
import com.shopsphere.product.domain.AdminProductAudit;
import com.shopsphere.product.domain.Product;
import com.shopsphere.product.repo.AdminProductAuditRepository;
import com.shopsphere.product.repo.InventoryReservationRepository;
import com.shopsphere.product.repo.ProductRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.annotation.PreDestroy;
import java.math.RoundingMode;
import java.util.concurrent.*;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdminCatalogService {
    private static final Logger log = LoggerFactory.getLogger(AdminCatalogService.class);
    private static final int MAX_ROWS = 1_000;
    private static final long MAX_TOTAL_IMAGE_BYTES = 100L * 1024 * 1024;
    private static final long MAX_IMPORT_IMAGE_VALIDATION_SECONDS = 150;
    private static final int MAX_CSV_BYTES = 1_000_000;
    private static final String TEMPLATE = "sku,name,description,category,price,currency,stock,imageUrl\n";
    private static final Set<String> ALLOWED_COLUMNS = Set.of(
            "sku", "name", "description", "category", "price", "currency", "stock", "imageurl");
    private static final List<String> REQUIRED_COLUMNS = List.of("sku", "name", "category", "price", "stock");

    private final ProductRepository products;
    private final InventoryReservationRepository reservations;
    private final AdminProductAuditRepository audits;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final RemoteProductImageFetcher imageFetcher;
    private final ProductMediaStorageService mediaStorage;
    private final UsdInrRateProvider rateProvider;
    private final BulkProductImportWriter importWriter;
    private final ExecutorService imageExecutor = Executors.newFixedThreadPool(4);
    private final Semaphore importLock = new Semaphore(1, true);

    public AdminCatalogService(ProductRepository products,
                               InventoryReservationRepository reservations,
                               AdminProductAuditRepository audits,
                               CatalogCacheInvalidator cacheInvalidator,
                               RemoteProductImageFetcher imageFetcher,
                               ProductMediaStorageService mediaStorage,
                               UsdInrRateProvider rateProvider,
                               BulkProductImportWriter importWriter) {
        this.products = products;
        this.reservations = reservations;
        this.audits = audits;
        this.cacheInvalidator = cacheInvalidator;
        this.imageFetcher = imageFetcher;
        this.mediaStorage = mediaStorage;
        this.rateProvider = rateProvider;
        this.importWriter = importWriter;
    }

    @PreDestroy
    void shutdownImageExecutor() {
        imageExecutor.shutdownNow();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductPage page(String query, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Page<Product> result = (query == null || query.isBlank())
                ? products.findAll(PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")))
                : products.findByNameContainingIgnoreCaseOrSkuContainingIgnoreCaseOrCategoryContainingIgnoreCase(
                        query.trim(), query.trim(), query.trim(),
                        PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new ProductPage(result.getContent().stream().map(this::view).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public ProductSummary summary() {
        long total = products.count();
        long active = products.countByActiveTrue();
        long inactive = total - active;
        Long units = products.sumAvailableStockForActiveProducts();
        return new ProductSummary(total, active, products.countActiveCategories(), inactive, units == null ? 0 : units,
                products.countByActiveTrueAndAvailableStockLessThanEqual(5));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<AdminProductView> lowStock() {
        return products.findTop8ByActiveTrueAndAvailableStockLessThanEqualOrderByAvailableStockAsc(5)
                .stream().map(this::view).toList();
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView create(CreateAdminProductRequest request) {
        String sku = request.sku().trim();
        if (products.existsBySkuIgnoreCase(sku)) {
            throw new AdminOperationConflictException("A product with SKU '" + sku + "' already exists.");
        }
        Product product = new Product(sku, request.name().trim(), normalizeOptional(request.description()),
                request.category().trim(), request.price(), request.stock(), normalizeImageUrl(request.imageUrl()));
        try {
            Product saved = products.saveAndFlush(product);
            cacheInvalidator.invalidateAfterCommit();
            return view(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new AdminOperationConflictException("A product with this SKU already exists. Refresh the catalogue and try again.");
        }
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView update(String id, UpdateAdminProductRequest request) {
        Product product = findLockedProduct(id);
        String sku = request.sku().trim();
        if (products.existsBySkuIgnoreCaseAndIdNot(sku, id)) {
            throw new AdminOperationConflictException("A different product already uses SKU '" + sku + "'.");
        }
        product.updateCatalogueDetails(sku, request.name().trim(), normalizeOptional(request.description()),
                request.category().trim(), request.price(), normalizeImageUrl(request.imageUrl()));
        try {
            Product saved = products.saveAndFlush(product);
            cacheInvalidator.invalidateAfterCommit();
            return view(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new AdminOperationConflictException("A product with this SKU already exists. Refresh the catalogue and try again.");
        }
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductView changeStatus(String id, ProductStatusRequest request) {
        Product product = findLockedProduct(id);
        boolean active = Boolean.TRUE.equals(request.active());
        if (product.isActive() == active) {
            return view(product);
        }

        JwtPrincipal actor = CurrentUser.require();
        String action = active ? "REACTIVATED" : "DEACTIVATED";
        String reason = normalizeAuditReason(request.reason(), active
                ? "Product reactivated by administrator" : "Product deactivated by administrator");
        product.setActive(active);
        products.saveAndFlush(product);
        audits.saveAndFlush(new AdminProductAudit(product, action, reason, actor.userId(), actor.email()));
        cacheInvalidator.invalidateAfterCommit();
        return view(product);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ProductDeleteResult permanentlyDelete(String id, PermanentDeleteRequest request) {
        Product product = findLockedProduct(id);
        long openReservations = reservations.countOpenReservationItemsForProduct(id);
        if (openReservations > 0) {
            throw new AdminOperationConflictException(
                    "This product is part of " + openReservations + " active inventory reservation item(s). " +
                    "Resolve or release those reservations before permanent deletion.");
        }

        JwtPrincipal actor = CurrentUser.require();
        AdminProductAudit audit = audits.saveAndFlush(new AdminProductAudit(
                product, "PERMANENTLY_DELETED", request.reason().trim(), actor.userId(), actor.email()));

        // Product references in order_items are historical snapshots (product_id, name and unit_price)
        // in a separate service database, not foreign keys to this catalogue row. Released/confirmed
        // reservation items also retain their product id. We never cascade into order/payment history.
        String productId = product.getId();
        String sku = product.getSku();
        products.delete(product);
        products.flush();
        cacheInvalidator.invalidateAfterCommit();
        return new ProductDeleteResult(productId, sku, audit.getId(),
                "Product permanently deleted. Historical order and audit records were retained.");
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public AdminProductAuditPage deletionAudit(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        Page<AdminProductAudit> result = audits.findAllByOrderByCreatedAtDesc(
                PageRequest.of(safePage, safeSize));
        return new AdminProductAuditPage(result.getContent().stream().map(this::auditView).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    private Product findLockedProduct(String id) {
        return products.findLockedById(id).orElseThrow(() ->
                new NoSuchElementException("Product not found: " + id));
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeAuditReason(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String normalizeImageUrl(String value) {
        if (value == null || value.isBlank()) return null;
        String url = value.trim();
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw new IllegalArgumentException("Product image URL must be a valid HTTPS URL.");
            }
            return url;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Product image URL must be a valid HTTPS URL.");
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    public String csvTemplate() {
        return TEMPLATE;
    }

    /**
     * Validates all rows, fetches/decodes/re-hosts every image, then performs one
     * short database transaction. Remote calls are deliberately outside a DB
     * transaction. If validation or persistence fails, staged media is deleted.
     */
    @PreAuthorize("hasRole('ADMIN')")
    public BulkImportResult importCsv(String rawCsv) {
        if (!importLock.tryAcquire()) {
            throw new AdminOperationConflictException("Another bulk product import is already being processed. Please retry after it finishes.");
        }
        try {
            return importCsvWithLock(rawCsv);
        } finally {
            importLock.release();
        }
    }

    private BulkImportResult importCsvWithLock(String rawCsv) {
        if (rawCsv == null || rawCsv.isBlank()) {
            throw new IllegalArgumentException("The CSV file is empty.");
        }
        if (rawCsv.getBytes(StandardCharsets.UTF_8).length > MAX_CSV_BYTES) {
            throw new IllegalArgumentException("CSV exceeds the 1 MB import limit.");
        }

        String csv = rawCsv.startsWith("\uFEFF") ? rawCsv.substring(1) : rawCsv;
        List<CsvRecord> records = parseCsv(csv);
        if (records.isEmpty()) {
            throw new IllegalArgumentException("CSV must contain a header and at least one product row.");
        }
        Map<String, Integer> header = headerMap(records.get(0).fields());
        List<String> missing = REQUIRED_COLUMNS.stream().filter(h -> !header.containsKey(h)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Missing required CSV columns: " + String.join(", ", missing));
        }

        List<CsvRecord> dataRecords = records.subList(1, records.size()).stream()
                .filter(record -> record.fields().stream().anyMatch(value -> !value.isBlank()))
                .toList();
        if (dataRecords.isEmpty()) {
            throw new IllegalArgumentException("CSV must contain at least one product row below the header.");
        }
        if (dataRecords.size() > MAX_ROWS) {
            throw new IllegalArgumentException("A maximum of 1,000 products can be imported per batch.");
        }

        Map<Integer, ImportRowError> rowErrors = new LinkedHashMap<>();
        UsdInrRateProvider.UsdInrRate exchangeRate = null;
        boolean hasUsdRows = header.containsKey("currency") && dataRecords.stream()
                .anyMatch(record -> "USD".equalsIgnoreCase(value(record.fields(), header, "currency").trim()));
        if (hasUsdRows) {
            try {
                exchangeRate = rateProvider.getLatestUsdInrRate();
            } catch (RuntimeException exception) {
                // Only USD rows depend on this provider; INR rows remain eligible.
                log.warn("USD rows will be skipped because no fresh exchange-rate snapshot is available.");
            }
        }

        List<ImportCandidate> candidates = new ArrayList<>();
        Set<String> seenSkus = new HashSet<>();
        for (CsvRecord record : dataRecords) {
            List<String> row = record.fields();
            int lineNumber = record.lineNumber();
            String sku = value(row, header, "sku").trim();
            try {
                if (row.size() > records.get(0).fields().size()) {
                    throw new IllegalArgumentException("Row has more columns than the CSV header. Quote text containing commas.");
                }
                Product candidate = mapProduct(row, header, sku, exchangeRate);
                String normalizedSku = candidate.getSku().toUpperCase(Locale.ROOT);
                if (!seenSkus.add(normalizedSku)) {
                    throw new IllegalArgumentException("Duplicate SKU in this CSV batch; the first occurrence takes precedence.");
                }
                candidates.add(new ImportCandidate(lineNumber, candidate, candidate.getImageUrl()));
            } catch (IllegalArgumentException ex) {
                rowErrors.put(lineNumber, new ImportRowError(lineNumber, sku, ex.getMessage()));
            }
        }

        if (!candidates.isEmpty()) {
            Set<String> skuSet = candidates.stream().map(c -> c.product().getSku()).collect(Collectors.toSet());
            Set<String> existing = products.findAllBySkuIn(skuSet).stream()
                    .map(Product::getSku).map(sku -> sku.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
            candidates.removeIf(candidate -> {
                String normalizedSku = candidate.product().getSku().toUpperCase(Locale.ROOT);
                if (!existing.contains(normalizedSku)) return false;
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(),
                        candidate.product().getSku(), "SKU already exists in the catalogue."));
                return true;
            });
        }

        // Fetch and validate images independently. A defective image rejects only its own row.
        Map<ImportCandidate, Future<DownloadedProductImage>> pendingImages = new LinkedHashMap<>();
        for (ImportCandidate candidate : candidates) {
            pendingImages.put(candidate, imageExecutor.submit(() -> imageFetcher.fetch(candidate.sourceImageUrl())));
        }
        Map<ImportCandidate, DownloadedProductImage> downloaded = new LinkedHashMap<>();
        Set<String> imageHashes = new HashSet<>();
        long totalImageBytes = 0;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(MAX_IMPORT_IMAGE_VALIDATION_SECONDS);
        for (Map.Entry<ImportCandidate, Future<DownloadedProductImage>> entry : pendingImages.entrySet()) {
            ImportCandidate candidate = entry.getKey();
            try {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) throw new TimeoutException();
                DownloadedProductImage image = entry.getValue().get(remaining, TimeUnit.NANOSECONDS);
                if (!imageHashes.add(image.sha256())) {
                    throw new ProductImageImportException("This image is identical to another product image in the same batch.");
                }
                if (image.jpegBytes().length > MAX_TOTAL_IMAGE_BYTES - totalImageBytes) {
                    throw new ProductImageImportException("This image would exceed the 100 MB total normalized image limit for the batch.");
                }
                totalImageBytes += image.jpegBytes().length;
                downloaded.put(candidate, image);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(), candidate.product().getSku(),
                        "Image validation was interrupted; this row was skipped."));
            } catch (ExecutionException exception) {
                Throwable cause = exception.getCause();
                String message = cause instanceof ProductImageImportException
                        ? cause.getMessage() : "Image could not be validated. Check the URL and retry.";
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(), candidate.product().getSku(), message));
            } catch (TimeoutException exception) {
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(), candidate.product().getSku(),
                        "Image validation exceeded the 150-second batch limit; this row was skipped."));
            } catch (ProductImageImportException exception) {
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(), candidate.product().getSku(), exception.getMessage()));
            }
        }
        pendingImages.forEach((candidate, future) -> {
            if (!downloaded.containsKey(candidate)) future.cancel(true);
        });

        List<String> storedMediaUrls = new ArrayList<>();
        List<Product> toSave = new ArrayList<>();
        for (ImportCandidate candidate : candidates) {
            DownloadedProductImage image = downloaded.get(candidate);
            if (image == null) continue;
            try {
                String mediaUrl = mediaStorage.store(image);
                storedMediaUrls.add(mediaUrl);
                Product product = candidate.product();
                product.updateCatalogueDetails(product.getSku(), product.getName(), product.getDescription(),
                        product.getCategory(), product.getPrice(), mediaUrl);
                toSave.add(product);
            } catch (Exception exception) {
                log.warn("Skipping product row {} because its validated image could not be stored.", candidate.lineNumber(), exception);
                rowErrors.put(candidate.lineNumber(), new ImportRowError(candidate.lineNumber(), candidate.product().getSku(),
                        "Validated image could not be stored; this product was skipped."));
            }
        }

        if (!toSave.isEmpty()) {
            try {
                // One atomic DB transaction for the complete valid subset. A DB failure rolls back all rows.
                importWriter.persist(toSave);
            } catch (Exception exception) {
                mediaStorage.deleteAll(storedMediaUrls);
                if (exception instanceof AdminOperationConflictException conflict) throw conflict;
                log.error("Bulk product import database transaction failed; no products were committed.", exception);
                throw new IllegalStateException("The valid product subset could not be committed. No products were imported.", exception);
            }
        } else if (!storedMediaUrls.isEmpty()) {
            mediaStorage.deleteAll(storedMediaUrls);
        }

        List<ImportRowError> errors = rowErrors.values().stream()
                .sorted(Comparator.comparingInt(ImportRowError::row)).toList();
        if (exchangeRate != null && toSave.stream().anyMatch(p -> dataRecords.stream()
                .anyMatch(r -> value(r.fields(), header, "sku").equalsIgnoreCase(p.getSku())
                        && "USD".equalsIgnoreCase(value(r.fields(), header, "currency"))))) {
            log.info("Imported products with USD conversion using {} rate {} (as of {}). Prices were stored in INR.",
                    exchangeRate.provider(), exchangeRate.rate(), exchangeRate.rateDate());
        }
        return new BulkImportResult(errors.isEmpty(), dataRecords.size(), toSave.size(), errors);
    }

    private record ImportCandidate(int lineNumber, Product product, String sourceImageUrl) { }

    private Product mapProduct(List<String> row, Map<String, Integer> header, String sku, UsdInrRateProvider.UsdInrRate exchangeRate) {
        String name = value(row, header, "name").trim();
        String description = value(row, header, "description").trim();
        String category = value(row, header, "category").trim();
        String priceText = value(row, header, "price").trim();
        String currency = header.containsKey("currency")
                ? value(row, header, "currency").trim().toUpperCase(Locale.ROOT) : "INR";
        String stockText = value(row, header, "stock").trim();
        String imageUrl = value(row, header, "imageurl").trim();

        if (sku.isBlank() || sku.length() > 60) {
            throw new IllegalArgumentException("SKU is required and must be at most 60 characters.");
        }
        if (name.isBlank() || name.length() > 160) {
            throw new IllegalArgumentException("Name is required and must be at most 160 characters.");
        }
        if (description.length() > 2_000) {
            throw new IllegalArgumentException("Description must be at most 2,000 characters.");
        }
        if (category.isBlank() || category.length() > 80) {
            throw new IllegalArgumentException("Category is required and must be at most 80 characters.");
        }
        if (imageUrl.length() > 2_048) {
            throw new IllegalArgumentException("Image URL must be at most 2,048 characters.");
        }

        BigDecimal price;
        int stock;
        try {
            price = new BigDecimal(priceText);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Price must be a valid decimal number.");
        }
        if (price.compareTo(new BigDecimal("0.01")) < 0 || price.scale() > 2
                || price.precision() - price.scale() > 10) {
            throw new IllegalArgumentException("Source price must be at least 0.01 and have no more than 10 integer and 2 decimal digits.");
        }
        if (!currency.equals("INR") && !currency.equals("USD")) {
            throw new IllegalArgumentException("Unsupported currency. ShopSphere accepts INR or USD only.");
        }
        if (currency.equals("USD")) {
            if (exchangeRate == null) {
                throw new IllegalArgumentException("USD-to-INR exchange rate is unavailable; this USD row was skipped.");
            }
            price = price.multiply(exchangeRate.rate()).setScale(2, RoundingMode.HALF_UP);
        }
        if (price.compareTo(new BigDecimal("0.01")) < 0 || price.precision() - price.scale() > 10) {
            throw new IllegalArgumentException("Converted INR price exceeds the supported database precision.");
        }
        try {
            stock = Integer.parseInt(stockText);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Stock must be a whole number.");
        }
        if (stock < 0 || stock > 1_000_000) {
            throw new IllegalArgumentException("Stock must be between 0 and 1,000,000.");
        }

        if (imageUrl.isBlank()) {
            throw new IllegalArgumentException("Image URL is required for bulk imports. Products without a validated image are not imported.");
        }
        try {
            URI uri = URI.create(imageUrl);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw new IllegalArgumentException("Image URL must be a valid HTTPS URL.");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Image URL must be a valid HTTPS URL.");
        }
        return new Product(sku, name, description.isBlank() ? null : description, category, price, stock, imageUrl);
    }

    private Map<String, Integer> headerMap(List<String> headerRow) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < headerRow.size(); i++) {
            String rawHeader = headerRow.get(i).trim();
            if (rawHeader.isBlank()) {
                throw new IllegalArgumentException("CSV contains an empty column name.");
            }
            String key = rawHeader.toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "");
            if (!ALLOWED_COLUMNS.contains(key)) {
                throw new IllegalArgumentException("Unsupported CSV column: " + rawHeader);
            }
            if (map.putIfAbsent(key, i) != null) {
                throw new IllegalArgumentException("CSV contains duplicate column: " + rawHeader);
            }
        }
        return map;
    }

    private String value(List<String> row, Map<String, Integer> header, String key) {
        Integer index = header.get(key);
        return index == null || index >= row.size() ? "" : row.get(index);
    }

    /** Strict RFC-4180-style parser. Quotes are legal only around a complete field. */
    private List<CsvRecord> parseCsv(String input) {
        List<CsvRecord> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean quoteClosed = false;
        boolean fieldStarted = false;
        int physicalLine = 1;
        int recordStartLine = 1;

        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);

            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length() && input.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        quoteClosed = true;
                    }
                } else if (ch == '\r' || ch == '\n') {
                    if (ch == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') {
                        i++;
                    }
                    cell.append('\n');
                    physicalLine++;
                } else {
                    cell.append(ch);
                }
                continue;
            }

            if (quoteClosed) {
                if (ch == ',') {
                    row.add(cell.toString());
                    cell.setLength(0);
                    quoteClosed = false;
                    fieldStarted = false;
                } else if (ch == '\r' || ch == '\n') {
                    row.add(cell.toString());
                    records.add(new CsvRecord(recordStartLine, List.copyOf(row)));
                    row.clear();
                    cell.setLength(0);
                    quoteClosed = false;
                    fieldStarted = false;
                    if (ch == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') {
                        i++;
                    }
                    physicalLine++;
                    recordStartLine = physicalLine;
                } else {
                    throw malformedCsv(physicalLine, "Unexpected character after a closing quote. Use a comma or new line after the quote.");
                }
                continue;
            }

            if (ch == '"') {
                if (fieldStarted || cell.length() > 0) {
                    throw malformedCsv(physicalLine, "A quoted field must start with a quotation mark at the beginning of the field.");
                }
                inQuotes = true;
                fieldStarted = true;
            } else if (ch == ',') {
                row.add(cell.toString());
                cell.setLength(0);
                fieldStarted = false;
            } else if (ch == '\r' || ch == '\n') {
                row.add(cell.toString());
                records.add(new CsvRecord(recordStartLine, List.copyOf(row)));
                row.clear();
                cell.setLength(0);
                fieldStarted = false;
                if (ch == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') {
                    i++;
                }
                physicalLine++;
                recordStartLine = physicalLine;
            } else {
                cell.append(ch);
                fieldStarted = true;
            }
        }

        if (inQuotes) {
            throw malformedCsv(physicalLine, "CSV contains an unclosed quoted field.");
        }
        if (quoteClosed || fieldStarted || !row.isEmpty() || cell.length() > 0) {
            row.add(cell.toString());
            records.add(new CsvRecord(recordStartLine, List.copyOf(row)));
        }
        return records;
    }

    private IllegalArgumentException malformedCsv(int line, String message) {
        return new IllegalArgumentException("Malformed CSV near line " + line + ": " + message);
    }

    private AdminProductView view(Product product) {
        return new AdminProductView(product.getId(), product.getSku(), product.getName(), product.getDescription(),
                product.getCategory(), product.getPrice(), product.getAvailableStock(), product.getImageUrl(), product.isActive());
    }

    private AdminProductAuditView auditView(AdminProductAudit audit) {
        return new AdminProductAuditView(audit.getId(), audit.getProductId(), audit.getSku(),
                audit.getProductName(), audit.getProductCategory(), audit.getProductPrice(),
                audit.getAvailableStock(), audit.getAction(), audit.getReason(), audit.getActorEmail(),
                audit.getCreatedAt());
    }

    private record CsvRecord(int lineNumber, List<String> fields) { }
}
