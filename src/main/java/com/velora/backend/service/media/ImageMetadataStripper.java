package com.velora.backend.service.media;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Removes embedded metadata (EXIF - which carries GPS position and camera/owner details - XMP and similar) from
 * uploaded JPEG and PNG bytes before they leave the server, because customer room photos are served from a
 * public URL. It never re-encodes pixels: segments/chunks are dropped, everything else is copied byte for byte.
 * <p>
 * Anything it does not recognise, including WebP and malformed files, is returned unchanged (the upload is
 * not rejected here - content validation is a separate check). Colour-profile data (ICC) is kept so colours do
 * not change. WebP metadata is not stripped.
 */
public final class ImageMetadataStripper {

    private ImageMetadataStripper() {
    }

    public static byte[] strip(byte[] data) {
        if (data == null || data.length < 12) {
            return data;
        }
        try {
            if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) {
                return stripJpeg(data);
            }
            if ((data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') {
                return stripPng(data);
            }
        } catch (RuntimeException malformed) {
            return data;
        }
        return data;
    }

    private static byte[] stripJpeg(byte[] d) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(d.length);
        out.write(0xFF);
        out.write(0xD8);
        int i = 2;
        while (i + 3 < d.length) {
            if ((d[i] & 0xFF) != 0xFF) {
                return d; // not a marker where one is expected: leave the file alone
            }
            int marker = d[i + 1] & 0xFF;
            if (marker == 0xFF) { // fill byte
                i++;
                continue;
            }
            if (marker == 0xDA) { // start of scan: the rest is entropy-coded data, copy it all
                out.write(d, i, d.length - i);
                return out.toByteArray();
            }
            if (marker == 0xD9 || (marker >= 0xD0 && marker <= 0xD7) || marker == 0x01) { // no length
                out.write(d, i, 2);
                i += 2;
                continue;
            }
            int length = ((d[i + 2] & 0xFF) << 8) | (d[i + 3] & 0xFF);
            if (length < 2 || i + 2 + length > d.length) {
                return d;
            }
            boolean metadata = marker == 0xE1   // EXIF / XMP
                    || marker == 0xED           // Photoshop IRB / IPTC
                    || marker == 0xFE;          // comment
            if (!metadata) {
                out.write(d, i, 2 + length);
            }
            i += 2 + length;
        }
        out.write(d, Math.min(i, d.length), Math.max(0, d.length - i));
        return out.toByteArray();
    }

    private static byte[] stripPng(byte[] d) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(d.length);
        out.write(d, 0, 8);
        int i = 8;
        while (i + 12 <= d.length) {
            long length = ((d[i] & 0xFFL) << 24) | ((d[i + 1] & 0xFFL) << 16) | ((d[i + 2] & 0xFFL) << 8) | (d[i + 3] & 0xFFL);
            if (length < 0 || i + 12 + length > d.length) {
                return d;
            }
            String type = new String(d, i + 4, 4, StandardCharsets.ISO_8859_1);
            int total = (int) (12 + length);
            boolean metadata = type.equals("eXIf") || type.equals("tEXt") || type.equals("zTXt") || type.equals("iTXt");
            if (!metadata) {
                out.write(d, i, total);
            }
            i += total;
            if (type.equals("IEND")) {
                break;
            }
        }
        return out.toByteArray();
    }
}
