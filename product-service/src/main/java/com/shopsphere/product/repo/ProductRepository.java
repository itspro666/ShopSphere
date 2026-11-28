package com.shopsphere.product.repo;

import org.springframework.data.domain.Pageable;
import com.shopsphere.product.domain.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id=:id")
    Optional<Product> findLockedById(@Param("id") String id);

    List<Product> findTop30ByActiveTrueOrderByCreatedAtDesc();

    @Query("select p from Product p where p.active = true " +
            "and (:category is null or lower(p.category) = lower(:category)) " +
            "and (:query is null or lower(p.name) like concat('%', :query, '%') " +
            "or lower(p.category) like concat('%', :query, '%')) " +
            "order by p.createdAt desc")
    List<Product> searchActiveCatalogue(@Param("query") String query, @Param("category") String category);

    @Query("select distinct p.category from Product p where p.active = true order by p.category")
    List<String> findActiveCategories();
    List<Product> findByActiveTrueAndNameContainingIgnoreCaseOrActiveTrueAndCategoryContainingIgnoreCase(String name, String category);
    Page<Product> findByNameContainingIgnoreCaseOrSkuContainingIgnoreCaseOrCategoryContainingIgnoreCase(
            String name, String sku, String category, Pageable pageable);
    List<Product> findAllBySkuIn(Collection<String> skus);
    boolean existsBySkuIgnoreCase(String sku);
    boolean existsBySkuIgnoreCaseAndIdNot(String sku, String id);
    long countByActiveTrue();
    long countByActiveTrueAndAvailableStockLessThanEqual(int threshold);
    List<Product> findTop8ByActiveTrueAndAvailableStockLessThanEqualOrderByAvailableStockAsc(int threshold);

    @Query("select count(distinct p.category) from Product p where p.active = true")
    long countActiveCategories();

    @Query("select coalesce(sum(p.availableStock), 0) from Product p where p.active = true")
    Long sumAvailableStockForActiveProducts();
}
