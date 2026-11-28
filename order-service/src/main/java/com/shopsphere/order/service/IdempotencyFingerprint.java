package com.shopsphere.order.service;

import com.shopsphere.order.api.OrderDtos.AddressRequest;
import com.shopsphere.order.api.OrderDtos.CreateOrderRequest;
import com.shopsphere.order.api.OrderDtos.ItemRequest;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/** Creates a deterministic, non-reversible request fingerprint for idempotency checks. */
public final class IdempotencyFingerprint {
    private IdempotencyFingerprint() {}

    public static String from(CreateOrderRequest request) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                writeNullable(output, request.paymentMethod());
                output.writeBoolean(Boolean.TRUE.equals(request.delivery()));

                List<ItemRequest> sortedItems = request.items().stream()
                        .sorted(Comparator.comparing(ItemRequest::productId))
                        .toList();
                output.writeInt(sortedItems.size());
                for (ItemRequest item : sortedItems) {
                    writeNullable(output, item.productId());
                    output.writeInt(item.quantity());
                }

                AddressRequest address = request.deliveryAddress();
                output.writeBoolean(address != null);
                if (address != null) {
                    writeNullable(output, address.recipientName());
                    writeNullable(output, address.addressLine1());
                    writeNullable(output, address.addressLine2());
                    writeNullable(output, address.city());
                    writeNullable(output, address.state());
                    writeNullable(output, address.postalCode());
                    writeNullable(output, address.country());
                    writeNullable(output, address.landmark());
                }
            }
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
            return HexFormat.of().formatHex(digest);
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not create order request fingerprint", exception);
        }
    }

    private static void writeNullable(DataOutputStream output, String value) throws IOException {
        output.writeBoolean(value != null);
        if (value != null) output.writeUTF(value);
    }
}
