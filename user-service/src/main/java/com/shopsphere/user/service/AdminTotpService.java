package com.shopsphere.user.service;

import org.springframework.stereotype.Component;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;

@Component
public class AdminTotpService {
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int SECRET_BYTES = 20;
    private static final long PERIOD_SECONDS = 30L;
    private static final long MODULUS = 1_000_000L;

    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public AdminTotpService() {
        this(Clock.systemUTC());
    }

    public AdminTotpService(Clock clock) {
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    public String generateSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        random.nextBytes(secret);
        return encodeBase32(secret);
    }

    /**
     * Accepts only the current 30-second time step or one adjacent step.
     * A previously accepted step is never accepted again for this credential.
     */
    public OptionalLong verify(String base32Secret, String suppliedCode, long lastAcceptedStep) {
        if (suppliedCode == null || !suppliedCode.matches("[0-9]{6}")) return OptionalLong.empty();
        byte[] secret = decodeBase32(base32Secret);
        long currentStep = Instant.now(clock).getEpochSecond() / PERIOD_SECONDS;
        byte[] expected = suppliedCode.getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        // Prefer the newest matching step. In the exceptionally rare event that
        // adjacent steps produce the same six-digit value, this prevents reusing
        // the earlier value from being accepted as the later step.
        for (long step = currentStep + 1; step >= currentStep - 1; step--) {
            if (step <= lastAcceptedStep || step < 0) continue;
            byte[] candidate = codeForStep(secret, step)
                    .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            if (MessageDigest.isEqual(candidate, expected)) return OptionalLong.of(step);
        }
        return OptionalLong.empty();
    }

    public String provisioningUri(String accountName, String secret) {
        String label = "ShopSphere:" + accountName;
        String encodedLabel = java.net.URLEncoder.encode(
                label, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String encodedIssuer = java.net.URLEncoder.encode(
                "ShopSphere", java.nio.charset.StandardCharsets.UTF_8);
        return "otpauth://totp/" + encodedLabel + "?secret=" + secret
                + "&issuer=" + encodedIssuer + "&algorithm=SHA1&digits=6&period=30";
    }


    public String provisioningQrSvg(String provisioningUri) {
        if (provisioningUri == null || !provisioningUri.startsWith("otpauth://totp/")) {
            throw new IllegalArgumentException("A valid TOTP provisioning URI is required");
        }
        try {
            java.util.Map<EncodeHintType, Object> hints = new java.util.EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 2);
            var matrix = new QRCodeWriter().encode(provisioningUri, BarcodeFormat.QR_CODE, 240, 240, hints);
            StringBuilder path = new StringBuilder();
            for (int y = 0; y < matrix.getHeight(); y++) {
                int x = 0;
                while (x < matrix.getWidth()) {
                    while (x < matrix.getWidth() && !matrix.get(x, y)) x++;
                    int start = x;
                    while (x < matrix.getWidth() && matrix.get(x, y)) x++;
                    if (start < x) {
                        path.append('M').append(start).append(' ').append(y)
                                .append('h').append(x - start).append("v1h-")
                                .append(x - start).append('z');
                    }
                }
            }
            return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 "
                    + matrix.getWidth() + " " + matrix.getHeight()
                    + "\" role=\"img\" aria-label=\"Authenticator setup QR code\">"
                    + "<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>"
                    + "<path fill=\"#000\" d=\"" + path + "\"/></svg>";
        } catch (WriterException exception) {
            throw new IllegalStateException("Unable to create administrator MFA QR code", exception);
        }
    }

    private String codeForStep(byte[] secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(step).array());
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            return String.format(Locale.ROOT, "%06d", binary % MODULUS);
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("TOTP cryptographic operation is unavailable", exception);
        }
    }

    private String encodeBase32(byte[] bytes) {
        StringBuilder encoded = new StringBuilder((bytes.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte value : bytes) {
            buffer = (buffer << 8) | (value & 0xff);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                encoded.append(BASE32_ALPHABET.charAt((buffer >> (bitsLeft - 5)) & 0x1f));
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            encoded.append(BASE32_ALPHABET.charAt((buffer << (5 - bitsLeft)) & 0x1f));
        }
        return encoded.toString();
    }

    private byte[] decodeBase32(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("TOTP secret is missing");
        String normalized = value.replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
        byte[] output = new byte[(normalized.length() * 5) / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int index = 0;
        for (int i = 0; i < normalized.length(); i++) {
            int digit = BASE32_ALPHABET.indexOf(normalized.charAt(i));
            if (digit < 0) throw new IllegalArgumentException("TOTP secret is not valid Base32");
            buffer = (buffer << 5) | digit;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                output[index++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xff);
                bitsLeft -= 8;
            }
        }
        if (index != output.length || output.length < 16) {
            throw new IllegalArgumentException("TOTP secret has an invalid length");
        }
        return output;
    }
}
