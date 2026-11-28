package com.shopsphere.order.service;

import com.shopsphere.common.security.CurrentUser;
import com.shopsphere.order.api.OrderDtos.ItemRequest;
import com.shopsphere.order.api.OrderDtos.ProductView;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CartService {
    private static final String REVISION_FIELD = "__revision";
    private static final long CART_TTL_SECONDS = Duration.ofDays(14).toSeconds();

    private static final DefaultRedisScript<Long> ADD_ITEM_SCRIPT = new DefaultRedisScript<>("""
            local current = tonumber(redis.call('HGET', KEYS[1], ARGV[1]) or '0')
            local requested = tonumber(ARGV[2])
            local maxAllowed = math.min(25, tonumber(ARGV[3]))
            local nextQuantity = current + requested
            if requested < 1 or maxAllowed < 1 or nextQuantity > maxAllowed then
                return -1
            end
            redis.call('HSET', KEYS[1], ARGV[1], tostring(nextQuantity))
            redis.call('SETNX', KEYS[2], ARGV[5])
            local revision = redis.call('INCR', KEYS[2])
            redis.call('HSET', KEYS[1], '__revision', tostring(revision))
            redis.call('EXPIRE', KEYS[1], tonumber(ARGV[4]))
            return nextQuantity
            """, Long.class);

    private static final DefaultRedisScript<Long> REMOVE_ITEM_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
            local removed = redis.call('HDEL', KEYS[1], ARGV[1])
            if removed == 0 then return math.max(0, redis.call('HLEN', KEYS[1]) - 1) end
            redis.call('SETNX', KEYS[2], ARGV[2])
            local revision = redis.call('INCR', KEYS[2])
            redis.call('HSET', KEYS[1], '__revision', tostring(revision))
            local count = redis.call('HLEN', KEYS[1])
            if count == 1 then redis.call('DEL', KEYS[1]); return 0 end
            return count - 1
            """, Long.class);

    private static final DefaultRedisScript<Long> CLEAR_IF_REVISION_MATCHES_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('HGET', KEYS[1], '__revision')
            if (current == ARGV[1] or (not current and ARGV[1] == '0')) then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private static final DefaultRedisScript<Long> REPLACE_SNAPSHOT_SCRIPT = new DefaultRedisScript<>("""
            redis.call('SETNX', KEYS[2], ARGV[2])
            local revision = redis.call('INCR', KEYS[2])
            local ttl = tonumber(ARGV[1])
            redis.call('DEL', KEYS[1])
            for i = 3, #ARGV, 2 do
                redis.call('HSET', KEYS[1], ARGV[i], ARGV[i + 1])
            end
            redis.call('HSET', KEYS[1], '__revision', tostring(revision))
            redis.call('EXPIRE', KEYS[1], ttl)
            return revision
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ProductClient products;

    public CartService(StringRedisTemplate redis, ProductClient products) {
        this.redis = redis;
        this.products = products;
    }

    private String key() {
        return key(CurrentUser.require().userId());
    }

    private String key(String userId) {
        return "shopsphere:cart:" + userId;
    }

    /** Persistent monotonic revision prevents an old checkout retry from clearing a newer cart. */
    private String revisionKey(String userId) {
        return "shopsphere:cart-revision:" + userId;
    }

    public Map<String, Integer> add(ItemRequest item) {
        if (item == null || item.productId() == null || item.productId().isBlank()
                || item.quantity() < 1 || item.quantity() > 25) {
            throw new IllegalArgumentException("A valid product and quantity between 1 and 25 are required");
        }
        ProductView product = products.get(item.productId());
        if (product.availableStock() < 1) {
            throw new IllegalArgumentException("This product is currently out of stock");
        }
        Long quantity = redis.execute(
                ADD_ITEM_SCRIPT,
                List.of(key(), revisionKey(CurrentUser.require().userId())),
                item.productId(),
                Integer.toString(item.quantity()),
                Integer.toString(product.availableStock()),
                Long.toString(CART_TTL_SECONDS),
                Long.toString(System.currentTimeMillis())
        );
        if (quantity == null || quantity < 0) {
            throw new IllegalArgumentException("Requested quantity exceeds the available stock or the per-product cart limit");
        }
        return get();
    }

    /**
     * Replaces the authenticated user's Redis cart in one atomic operation.
     * Product/stock checks happen before the Lua script; checkout revalidates
     * inventory again in the inventory service before reservation.
     */
    public Map<String, Integer> replaceSnapshot(List<ItemRequest> items) {
        if (items == null || items.size() > 20) {
            throw new IllegalArgumentException("Cart may contain at most 20 distinct products");
        }
        Map<String, Integer> validated = new LinkedHashMap<>();
        for (ItemRequest item : items) {
            if (item == null || item.productId() == null || item.productId().isBlank()
                    || item.quantity() < 1 || item.quantity() > 25) {
                throw new IllegalArgumentException("Each cart item must have a valid product and quantity between 1 and 25");
            }
            if (validated.putIfAbsent(item.productId(), item.quantity()) != null) {
                throw new IllegalArgumentException("A product may appear only once in the cart snapshot");
            }
            ProductView product = products.get(item.productId());
            if (product.availableStock() < item.quantity()) {
                throw new IllegalArgumentException("Insufficient stock for " + product.name());
            }
        }
        List<String> arguments = new ArrayList<>();
        arguments.add(Long.toString(CART_TTL_SECONDS));
        arguments.add(Long.toString(System.currentTimeMillis()));
        validated.forEach((productId, quantity) -> {
            arguments.add(productId);
            arguments.add(Integer.toString(quantity));
        });
        String userId = CurrentUser.require().userId();
        redis.execute(REPLACE_SNAPSHOT_SCRIPT, List.of(key(userId), revisionKey(userId)), arguments.toArray());
        return get();
    }

    public Map<String, Integer> remove(String productId) {
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("A product ID is required");
        }
        String userId = CurrentUser.require().userId();
        redis.execute(REMOVE_ITEM_SCRIPT, List.of(key(userId), revisionKey(userId)), productId,
                Long.toString(System.currentTimeMillis()));
        return get();
    }

    public Map<String, Integer> get() {
        Map<Object, Object> raw = redis.opsForHash().entries(key());
        Map<String, Integer> result = new LinkedHashMap<>();
        raw.forEach((field, value) -> {
            String productId = field.toString();
            if (!REVISION_FIELD.equals(productId)) {
                try {
                    int quantity = Integer.parseInt(value.toString());
                    if (quantity > 0) result.put(productId, quantity);
                } catch (NumberFormatException exception) {
                    throw new IllegalStateException("Cart contains an invalid quantity", exception);
                }
            }
        });
        return result;
    }

    /** Reads cart items and revision in one Redis operation for safe post-commit clearing. */
    public CheckoutSnapshot checkoutSnapshot() {
        Map<Object, Object> raw = redis.opsForHash().entries(key());
        List<ItemRequest> items = new ArrayList<>();
        Object revisionValue = raw.get(REVISION_FIELD);
        long revision;
        try {
            revision = revisionValue == null ? 0L : Long.parseLong(revisionValue.toString());
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Cart revision is invalid", exception);
        }
        raw.forEach((field, value) -> {
            String productId = field.toString();
            if (!REVISION_FIELD.equals(productId)) {
                int quantity;
                try {
                    quantity = Integer.parseInt(value.toString());
                } catch (NumberFormatException exception) {
                    throw new IllegalStateException("Cart contains an invalid quantity", exception);
                }
                if (quantity > 0) items.add(new ItemRequest(productId, quantity));
            }
        });
        return new CheckoutSnapshot(List.copyOf(items), revision);
    }

    /** Clears only the exact cart revision used to create the order. */
    public void clearIfUnchanged(String userId, Long expectedRevision) {
        if (expectedRevision == null) return;
        redis.execute(
                CLEAR_IF_REVISION_MATCHES_SCRIPT,
                List.of(key(userId)),
                Long.toString(expectedRevision)
        );
    }

    public List<ItemRequest> checkoutItems() {
        return checkoutSnapshot().items();
    }

    public void clear() {
        redis.delete(key());
    }

    public record CheckoutSnapshot(List<ItemRequest> items, long revision) {
        public CheckoutSnapshot {
            items = List.copyOf(items);
        }
    }
}
