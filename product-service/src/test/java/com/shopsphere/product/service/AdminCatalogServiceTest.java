package com.shopsphere.product.service;

import com.shopsphere.common.security.JwtPrincipal;
import com.shopsphere.product.api.AdminProductDtos.BulkImportResult;
import com.shopsphere.product.api.AdminProductDtos.CreateAdminProductRequest;
import com.shopsphere.product.api.AdminProductDtos.PermanentDeleteRequest;
import com.shopsphere.product.api.AdminProductDtos.ProductStatusRequest;
import com.shopsphere.product.api.AdminProductDtos.UpdateAdminProductRequest;
import com.shopsphere.product.api.AdminProductDtos.ProductSummary;
import com.shopsphere.product.service.UsdInrRateProvider.UsdInrRate;
import com.shopsphere.product.domain.AdminProductAudit;
import com.shopsphere.product.domain.Product;
import com.shopsphere.product.repo.AdminProductAuditRepository;
import com.shopsphere.product.repo.InventoryReservationRepository;
import com.shopsphere.product.repo.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCatalogServiceTest {
    @Mock ProductRepository products;
    @Mock InventoryReservationRepository reservations;
    @Mock AdminProductAuditRepository audits;
    @Mock CatalogCacheInvalidator cacheInvalidator;
    @Mock RemoteProductImageFetcher imageFetcher;
    @Mock ProductMediaStorageService mediaStorage;
    @Mock UsdInrRateProvider rateProvider;
    @Mock BulkProductImportWriter importWriter;
    private AdminCatalogService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new AdminCatalogService(products, reservations, audits, cacheInvalidator,
                imageFetcher, mediaStorage, rateProvider, importWriter);
        org.mockito.Mockito.lenient().when(imageFetcher.fetch(anyString())).thenAnswer(invocation -> {
            String url = invocation.getArgument(0);
            return new DownloadedProductImage(("fake-image:" + url).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    Integer.toHexString(url.hashCode()));
        });
        org.mockito.Mockito.lenient().when(mediaStorage.store(any(DownloadedProductImage.class))).thenAnswer(invocation ->
                "/media/" + java.util.UUID.randomUUID() + ".jpg");
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
        if (service != null) service.shutdownImageExecutor();
    }

    @Test
    void importsValidCsvAsSingleBatch() throws Exception {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());

        String csv = "sku,name,description,category,price,stock,imageUrl\n" +
                "A-100,Wireless Headphones,\"Over-ear, noise cancelling\",Electronics,2499.00,12,https://cdn.dummyjson.com/a.jpg\n";

        BulkImportResult result = service.importCsv(csv);

        assertTrue(result.successful());
        assertEquals(1, result.totalRows());
        assertEquals(1, result.importedCount());
        assertTrue(result.errors().isEmpty());
        org.mockito.ArgumentCaptor<List<Product>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(importWriter).persist(captor.capture());
        assertEquals(1, captor.getValue().size());
        assertTrue(captor.getValue().get(0).getImageUrl().matches("/media/[0-9a-f-]{36}\\.jpg"));
        assertFalse(captor.getValue().get(0).getImageUrl().startsWith("https://"));
        verify(rateProvider, never()).getLatestUsdInrRate();
        verify(mediaStorage).store(any(DownloadedProductImage.class));
    }

    @Test
    void importsValidRowsWhenAnotherRowHasInvalidPrice() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        BulkImportResult result = service.importCsv("sku,name,category,price,stock,imageUrl\n"
                + "GOOD-1,Mouse,Electronics,99.00,2,https://cdn.dummyjson.com/good.jpg\n"
                + "BAD-PRICE,Keyboard,Electronics,not-a-price,2,https://cdn.dummyjson.com/bad.jpg\n");

        assertFalse(result.successful());
        assertEquals(2, result.totalRows());
        assertEquals(1, result.importedCount());
        assertEquals(1, result.errors().size());
        assertEquals("BAD-PRICE", result.errors().get(0).sku());
        verify(importWriter).persist(argThat(batch -> batch.size() == 1 && batch.get(0).getSku().equals("GOOD-1")));
    }

    @Test
    void templateContainsHeadersOnlyAndCannotSeedSampleProducts() {
        assertEquals("sku,name,description,category,price,currency,stock,imageUrl\n", service.csvTemplate());
    }

    @Test
    void importsFirstOccurrenceAndSkipsLaterDuplicateSkuRow() {
        String csv = "sku,name,category,price,stock,imageUrl\n" +
                "A-100,First,Electronics,100.00,2,https://cdn.dummyjson.com/first.jpg\n" +
                "A-100,Second,Electronics,200.00,3,https://cdn.dummyjson.com/second.jpg\n";

        BulkImportResult result = service.importCsv(csv);

        assertFalse(result.successful());
        assertEquals(2, result.totalRows());
        assertEquals(1, result.importedCount());
        assertEquals(1, result.errors().size());
        verify(importWriter).persist(argThat(batch -> batch.size() == 1 && batch.get(0).getName().equals("First")));
    }

    @Test
    void rejectsBatchWhenExistingSkuIsFound() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of(new Product(
                "A-100", "Existing", null, "Electronics", new BigDecimal("100.00"), 2)));

        BulkImportResult result = service.importCsv("sku,name,category,price,stock,imageUrl\nA-100,New,Electronics,100.00,2,https://cdn.dummyjson.com/a.jpg\n");

        assertFalse(result.successful());
        assertEquals(0, result.importedCount());
        assertTrue(result.errors().get(0).message().contains("already exists"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void rejectsNonHttpsImageUrls() {
        BulkImportResult result = service.importCsv(
                "sku,name,category,price,stock,imageUrl\nA-100,Headphones,Electronics,100.00,2,http://example.com/a.jpg\n");

        assertFalse(result.successful());
        assertTrue(result.errors().get(0).message().contains("HTTPS"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void rejectsMalformedQuoteInsideUnquotedField() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                service.importCsv("sku,name,category,price,stock\nA-100,Head\"phones,Electronics,100.00,2\n"));

        assertTrue(exception.getMessage().contains("Malformed CSV"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void rejectsCharactersAfterClosingQuote() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                service.importCsv("sku,name,category,price,stock\nA-100,\"Headphones\"extra,Electronics,100.00,2\n"));

        assertTrue(exception.getMessage().contains("after a closing quote"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void rejectsUnclosedQuotedField() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                service.importCsv("sku,name,category,price,stock\nA-100,\"Headphones,Electronics,100.00,2\n"));

        assertTrue(exception.getMessage().contains("unclosed quoted field"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void supportsEscapedQuotesAndMultilineFieldsWithPhysicalLineNumbers() {
        String csv = "sku,name,description,category,price,stock,imageUrl\n"
                + "A-100,Headphones,\"Line one\nLine two with \"\"quoted text\"\"\",Electronics,100.00,2,https://cdn.dummyjson.com/a.jpg\n"
                + "A-101,Speaker,Audio,Electronics,not-a-price,4,https://cdn.dummyjson.com/b.jpg\n";

        BulkImportResult result = service.importCsv(csv);

        assertFalse(result.successful());
        assertEquals(2, result.totalRows());
        assertEquals(1, result.errors().size());
        assertEquals(4, result.errors().get(0).row());
        assertEquals(1, result.importedCount());
        verify(importWriter).persist(argThat(batch -> batch.size() == 1 && batch.get(0).getSku().equals("A-100")));
    }

    @Test
    void convertsUsdRowsUsingOneRateSnapshotAndPersistsInr() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        when(rateProvider.getLatestUsdInrRate()).thenReturn(new UsdInrRate(
                new BigDecimal("94.20"), java.time.LocalDate.now(), java.time.Instant.now(), "test"));

        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "USD-1,USB Hub,Electronics,10.00,USD,3,https://cdn.dummyjson.com/usb.jpg\n");

        assertTrue(result.successful());
        org.mockito.ArgumentCaptor<List<Product>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(importWriter).persist(captor.capture());
        assertEquals(new BigDecimal("942.00"), captor.getValue().get(0).getPrice());
        verify(rateProvider, times(1)).getLatestUsdInrRate();
    }


    @Test
    void convertsOnlyUsdRowsInMixedCurrencyBatchUsingOneSnapshot() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        when(rateProvider.getLatestUsdInrRate()).thenReturn(new UsdInrRate(
                new BigDecimal("94.20"), java.time.LocalDate.now(), java.time.Instant.now(), "test"));

        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "USD-1,USB Hub,Electronics,10.00,USD,3,https://cdn.dummyjson.com/usb.jpg\n"
                + "INR-1,Mouse,Electronics,799.00,INR,3,https://cdn.dummyjson.com/mouse.jpg\n");

        assertTrue(result.successful());
        org.mockito.ArgumentCaptor<List<Product>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(importWriter).persist(captor.capture());
        assertEquals(new BigDecimal("942.00"), captor.getValue().get(0).getPrice());
        assertEquals(new BigDecimal("799.00"), captor.getValue().get(1).getPrice());
        verify(rateProvider, times(1)).getLatestUsdInrRate();
    }

    @Test
    void rejectsUsdRowsWhenExchangeRateProviderFails() {
        when(rateProvider.getLatestUsdInrRate()).thenThrow(new IllegalStateException("provider unavailable"));

        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "USD-1,USB Hub,Electronics,10.00,USD,3,https://cdn.dummyjson.com/usb.jpg\n");

        assertFalse(result.successful());
        assertEquals(0, result.importedCount());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).message().contains("exchange rate is unavailable"));
        verify(importWriter, never()).persist(anyList());
        verify(imageFetcher, never()).fetch(anyString());
    }

    @Test
    void importsInrRowsWhenUsdExchangeRateProviderIsUnavailable() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        when(rateProvider.getLatestUsdInrRate()).thenThrow(new IllegalStateException("provider unavailable"));

        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "USD-1,USB Hub,Electronics,10.00,USD,3,https://cdn.dummyjson.com/usb.jpg\n"
                + "INR-1,Mouse,Electronics,799.00,INR,3,https://cdn.dummyjson.com/mouse.jpg\n");

        assertFalse(result.successful());
        assertEquals(1, result.importedCount());
        assertEquals(1, result.errors().size());
        assertEquals("USD-1", result.errors().get(0).sku());
        verify(importWriter).persist(argThat(batch -> batch.size() == 1 && batch.get(0).getSku().equals("INR-1")));
    }

    @Test
    void rejectsBlankCurrencyWhenCurrencyColumnIsPresent() {
        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "NO-CURRENCY,USB Hub,Electronics,10.00,,3,https://cdn.dummyjson.com/usb.jpg\n");

        assertFalse(result.successful());
        assertTrue(result.errors().get(0).message().contains("INR or USD"));
        verify(rateProvider, never()).getLatestUsdInrRate();
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void importsValidImageRowsAndSkipsOnlyBrokenImageRow() throws Exception {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        when(imageFetcher.fetch(contains("broken"))).thenThrow(new ProductImageImportException("Image server returned HTTP 404."));

        BulkImportResult result = service.importCsv("sku,name,category,price,stock,imageUrl\n"
                + "GOOD-1,Headphones,Audio,100.00,2,https://cdn.dummyjson.com/good.jpg\n"
                + "BAD-1,Speaker,Audio,100.00,2,https://cdn.dummyjson.com/broken.jpg\n");

        assertFalse(result.successful());
        assertEquals(1, result.importedCount());
        assertEquals(1, result.errors().size());
        verify(importWriter).persist(argThat(batch -> batch.size() == 1 && batch.get(0).getSku().equals("GOOD-1")));
        verify(mediaStorage, times(1)).store(any(DownloadedProductImage.class));
    }

    @Test
    void leavesExplicitInrPricesUnchangedAndDoesNotCallExchangeProvider() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());

        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "INR-1,Mouse,Electronics,799.00,INR,3,https://cdn.dummyjson.com/mouse.jpg\n");

        assertTrue(result.successful());
        org.mockito.ArgumentCaptor<List<Product>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(importWriter).persist(captor.capture());
        assertEquals(new BigDecimal("799.00"), captor.getValue().get(0).getPrice());
        verify(rateProvider, never()).getLatestUsdInrRate();
    }

    @Test
    void treatsLegacyCsvWithoutCurrencyColumnAsInr() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());

        BulkImportResult result = service.importCsv("sku,name,category,price,stock,imageUrl\n"
                + "LEGACY-1,Mouse,Electronics,499.00,3,https://cdn.dummyjson.com/mouse.jpg\n");

        assertTrue(result.successful());
        org.mockito.ArgumentCaptor<List<Product>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(importWriter).persist(captor.capture());
        assertEquals(new BigDecimal("499.00"), captor.getValue().get(0).getPrice());
        verify(rateProvider, never()).getLatestUsdInrRate();
    }

    @Test
    void rejectsUnsupportedCurrencyWithoutSavingAnyProducts() throws Exception {
        BulkImportResult result = service.importCsv("sku,name,category,price,currency,stock,imageUrl\n"
                + "EUR-1,Mouse,Electronics,10.00,EUR,3,https://cdn.dummyjson.com/mouse.jpg\n");

        assertFalse(result.successful());
        assertTrue(result.errors().get(0).message().contains("INR or USD"));
        verify(importWriter, never()).persist(anyList());
        verify(mediaStorage, never()).store(any(DownloadedProductImage.class));
    }

    @Test
    void rejectsBrokenImageAndImportsNoRows() throws Exception {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        when(imageFetcher.fetch(anyString())).thenThrow(new ProductImageImportException("Image server returned HTTP 404."));

        BulkImportResult result = service.importCsv("sku,name,category,price,stock,imageUrl\n"
                + "BAD-IMAGE,Mouse,Electronics,499.00,3,https://cdn.dummyjson.com/missing.jpg\n");

        assertFalse(result.successful());
        assertEquals(0, result.importedCount());
        assertTrue(result.errors().get(0).message().contains("404"));
        verify(importWriter, never()).persist(anyList());
        verify(mediaStorage, never()).store(any(DownloadedProductImage.class));
    }

    @Test
    void rejectsMissingImageForBulkImport() {
        BulkImportResult result = service.importCsv("sku,name,category,price,stock\n"
                + "NO-IMAGE,Mouse,Electronics,499.00,3\n");

        assertFalse(result.successful());
        assertTrue(result.errors().get(0).message().contains("Image URL is required"));
        verify(importWriter, never()).persist(anyList());
    }

    @Test
    void cleansStoredMediaIfAtomicDatabaseWriteFails() {
        when(products.findAllBySkuIn(anyCollection())).thenReturn(List.of());
        doThrow(new AdminOperationConflictException("conflict")).when(importWriter).persist(anyList());

        assertThrows(AdminOperationConflictException.class, () -> service.importCsv(
                "sku,name,category,price,stock,imageUrl\n" +
                        "A-100,Headphones,Electronics,100.00,2,https://cdn.dummyjson.com/a.jpg\n"));

        verify(mediaStorage).deleteAll(argThat(urls -> urls.size() == 1));
    }

    @Test
    void dashboardInventoryTotalIncludesOnlyActiveProducts() {
        when(products.count()).thenReturn(4L);
        when(products.countByActiveTrue()).thenReturn(3L);
        when(products.countActiveCategories()).thenReturn(2L);
        when(products.sumAvailableStockForActiveProducts()).thenReturn(17L);
        when(products.countByActiveTrueAndAvailableStockLessThanEqual(5)).thenReturn(1L);

        ProductSummary summary = service.summary();

        assertEquals(4, summary.totalProducts());
        assertEquals(3, summary.activeProducts());
        assertEquals(1, summary.inactiveProducts());
        assertEquals(17, summary.totalUnits());
        verify(products).sumAvailableStockForActiveProducts();
    }

    @Test
    void createsProductOnlyWhenSkuIsUnique() {
        when(products.existsBySkuIgnoreCase("A-100")).thenReturn(false);
        when(products.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(new CreateAdminProductRequest(
                " A-100 ", "Headphones", null, "Electronics", new BigDecimal("99.99"), 12, null));

        assertEquals("A-100", result.sku());
        assertEquals(12, result.availableStock());
        verify(cacheInvalidator).invalidateAfterCommit();
    }

    @Test
    void rejectsCreateWhenSkuAlreadyExists() {
        when(products.existsBySkuIgnoreCase("A-100")).thenReturn(true);
        assertThrows(AdminOperationConflictException.class, () -> service.create(
                new CreateAdminProductRequest("A-100", "Headphones", null, "Electronics",
                        new BigDecimal("99.99"), 12, null)));
        verify(products, never()).saveAndFlush(any(Product.class));
    }

    @Test
    void updatesCatalogueDetailsWithoutOverwritingInventoryStock() {
        Product product = new Product("A-100", "Old name", null, "Electronics", new BigDecimal("99.99"), 18);
        when(products.findLockedById("product-id")).thenReturn(java.util.Optional.of(product));
        when(products.existsBySkuIgnoreCaseAndIdNot("A-101", "product-id")).thenReturn(false);
        when(products.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.update("product-id", new UpdateAdminProductRequest(
                "A-101", "Updated name", "Updated description", "Accessories",
                new BigDecimal("129.00"), "https://cdn.example.com/product.jpg"));

        assertEquals("A-101", result.sku());
        assertEquals("Updated name", result.name());
        assertEquals(18, result.availableStock());
        verify(cacheInvalidator).invalidateAfterCommit();
    }

    @Test
    void deactivationIsAuditedAndKeepsProductRecord() {
        Product product = new Product("A-100", "Headphones", null, "Electronics", new BigDecimal("99.99"), 12);
        when(products.findLockedById("product-id")).thenReturn(java.util.Optional.of(product));
        when(audits.saveAndFlush(any(AdminProductAudit.class))).thenAnswer(invocation -> invocation.getArgument(0));
        authenticateAdmin();

        var result = service.changeStatus("product-id", new ProductStatusRequest(false, "Misleading listing"));

        assertFalse(result.active());
        assertFalse(product.isActive());
        verify(audits).saveAndFlush(argThat((AdminProductAudit audit) -> audit.getAction().equals("DEACTIVATED")
                && audit.getReason().equals("Misleading listing")));
        verify(products, never()).delete(any(Product.class));
        verify(cacheInvalidator).invalidateAfterCommit();
    }

    @Test
    void reactivationIsAudited() {
        Product product = new Product("A-100", "Headphones", null, "Electronics", new BigDecimal("99.99"), 12);
        product.setActive(false);
        when(products.findLockedById("product-id")).thenReturn(java.util.Optional.of(product));
        when(audits.saveAndFlush(any(AdminProductAudit.class))).thenAnswer(invocation -> invocation.getArgument(0));
        authenticateAdmin();

        var result = service.changeStatus("product-id", new ProductStatusRequest(true, "Approved after review"));

        assertTrue(result.active());
        verify(audits).saveAndFlush(argThat((AdminProductAudit audit) -> audit.getAction().equals("REACTIVATED")
                && audit.getReason().equals("Approved after review")));
    }

    @Test
    void hardDeleteIsBlockedWhileAnInventoryReservationIsOpen() {
        Product product = new Product("A-100", "Headphones", null, "Electronics", new BigDecimal("99.99"), 12);
        when(products.findLockedById("product-id")).thenReturn(java.util.Optional.of(product));
        when(reservations.countOpenReservationItemsForProduct("product-id")).thenReturn(1L);
        authenticateAdmin();

        assertThrows(AdminOperationConflictException.class, () -> service.permanentlyDelete(
                "product-id", new PermanentDeleteRequest("Incorrect product listing")));

        verify(audits, never()).saveAndFlush(any(AdminProductAudit.class));
        verify(products, never()).delete(any(Product.class));
    }

    @Test
    void hardDeleteWritesAuditAndDoesNotCascadeIntoHistoricalRecords() {
        Product product = new Product("A-100", "Headphones", null, "Electronics", new BigDecimal("99.99"), 12);
        when(products.findLockedById("product-id")).thenReturn(java.util.Optional.of(product));
        when(reservations.countOpenReservationItemsForProduct("product-id")).thenReturn(0L);
        when(audits.saveAndFlush(any(AdminProductAudit.class))).thenAnswer(invocation -> invocation.getArgument(0));
        authenticateAdmin();

        var result = service.permanentlyDelete("product-id", new PermanentDeleteRequest("Misleading listing"));

        assertEquals("A-100", result.sku());
        assertNotNull(result.auditId());
        verify(audits).saveAndFlush(argThat((AdminProductAudit audit) -> audit.getAction().equals("PERMANENTLY_DELETED")
                && audit.getReason().equals("Misleading listing")));
        verify(products).delete(product);
        verify(products).flush();
        verify(cacheInvalidator).invalidateAfterCommit();
    }

    private void authenticateAdmin() {
        JwtPrincipal principal = new JwtPrincipal("admin-user-id", "admin@example.com", false, Set.of("ADMIN"));
        var authentication = new UsernamePasswordAuthenticationToken(principal, null, List.of());
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }
}

