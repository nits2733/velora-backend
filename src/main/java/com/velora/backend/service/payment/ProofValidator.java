package com.velora.backend.service.payment;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Accepts only real images or PDFs, judged by the file's own bytes (not the declared type or name), up to 5 MB.
 * Pure local logic: no storage provider involved.
 */
@Component
public class ProofValidator {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int MAX_FILES = 5;

    public record Proof(String fileName, String contentType, byte[] bytes, String sha256) {
    }

    public Proof validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("A proof file is empty");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("A proof file is larger than 5 MB");
        }
        byte[] b;
        try {
            b = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("A proof file could not be read");
        }
        String type = sniff(b);
        if (type == null) {
            throw new IllegalArgumentException("Proof must be a JPEG, PNG, WEBP image or a PDF");
        }
        return new Proof(cleanName(file.getOriginalFilename()), type, b, sha256(b));
    }

    static String sniff(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return "application/pdf";
        }
        return null;
    }

    static String cleanName(String original) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._ -]", "_").trim();
        if (n.isEmpty() || n.chars().allMatch(c -> c == '.' || c == '_')) {
            return "proof";
        }
        return n.length() > 100 ? n.substring(n.length() - 100) : n;
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
