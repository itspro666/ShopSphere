package com.shopsphere.product.domain;
import org.junit.jupiter.api.Test;import java.math.BigDecimal;import static org.junit.jupiter.api.Assertions.*;
class ProductInventoryTest {
 @Test void reservationReducesAvailableStock(){Product p=new Product("SKU-1","Test","desc","Books",new BigDecimal("10.00"),5);p.reserve(2);assertEquals(3,p.getAvailableStock());}
 @Test void insufficientStockIsRejectedWithoutNegativeInventory(){Product p=new Product("SKU-2","Test","desc","Books",new BigDecimal("10.00"),1);assertThrows(IllegalStateException.class,()->p.reserve(2));assertEquals(1,p.getAvailableStock());}
 @Test void cancelledReservationCanRestoreStock(){Product p=new Product("SKU-3","Test","desc","Books",new BigDecimal("10.00"),4);p.reserve(3);p.release(3);assertEquals(4,p.getAvailableStock());}
}
