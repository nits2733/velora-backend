package com.velora.backend.service.media;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ImageMetadataStripperTest {

    private static byte[] jpegWith(byte[]... segmentsAfterSoi) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xD8);
        for (byte[] s : segmentsAfterSoi) {
            out.writeBytes(s);
        }
        // start of scan + fake entropy data + EOI
        out.writeBytes(new byte[]{(byte) 0xFF, (byte) 0xDA, 0x00, 0x04, 0x01, 0x02, 0x11, 0x22, 0x33, (byte) 0xFF, (byte) 0xD9});
        return out.toByteArray();
    }

    private static byte[] segment(int marker, String payload) {
        byte[] p = payload.getBytes(StandardCharsets.ISO_8859_1);
        int len = p.length + 2;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(marker);
        out.write(len >> 8);
        out.write(len & 0xFF);
        out.writeBytes(p);
        return out.toByteArray();
    }

    private static boolean contains(byte[] haystack, String needle) {
        return new String(haystack, StandardCharsets.ISO_8859_1).contains(needle);
    }

    @Test
    void jpegExifXmpAndCommentSegmentsAreRemovedButTheRestIsKeptByteForByte() {
        byte[] app0 = segment(0xE0, "JFIF\0keep");
        byte[] exif = segment(0xE1, "Exif\0\0GPSLatitude");
        byte[] icc = segment(0xE2, "ICC_PROFILE\0colour");
        byte[] comment = segment(0xFE, "owner: someone");
        byte[] input = jpegWith(app0, exif, icc, comment);

        byte[] output = ImageMetadataStripper.strip(input);

        assertThat(contains(output, "GPSLatitude")).isFalse();
        assertThat(contains(output, "owner: someone")).isFalse();
        assertThat(output).isEqualTo(jpegWith(app0, icc));
    }

    @Test
    void pngMetadataChunksAreRemoved() {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        byte[] ihdr = chunk("IHDR", new byte[13]);
        byte[] exif = chunk("eXIf", "GPSLongitude".getBytes(StandardCharsets.ISO_8859_1));
        byte[] text = chunk("tEXt", "Author\0someone".getBytes(StandardCharsets.ISO_8859_1));
        byte[] idat = chunk("IDAT", new byte[]{1, 2, 3});
        byte[] iend = chunk("IEND", new byte[0]);
        png.writeBytes(ihdr);
        png.writeBytes(exif);
        png.writeBytes(text);
        png.writeBytes(idat);
        png.writeBytes(iend);

        byte[] output = ImageMetadataStripper.strip(png.toByteArray());

        assertThat(contains(output, "GPSLongitude")).isFalse();
        assertThat(contains(output, "someone")).isFalse();
        ByteArrayOutputStream expected = new ByteArrayOutputStream();
        expected.writeBytes(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        expected.writeBytes(ihdr);
        expected.writeBytes(idat);
        expected.writeBytes(iend);
        assertThat(output).isEqualTo(expected.toByteArray());
    }

    private static byte[] chunk(String type, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(data.length >>> 24);
        out.write(data.length >>> 16);
        out.write(data.length >>> 8);
        out.write(data.length);
        out.writeBytes(type.getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes(data);
        out.writeBytes(new byte[]{0, 0, 0, 0}); // CRC is not checked by the stripper
        return out.toByteArray();
    }

    @Test
    void unknownOrMalformedInputIsReturnedUnchanged() {
        byte[] webp = "RIFF....WEBPVP8 some bytes here".getBytes(StandardCharsets.ISO_8859_1);
        byte[] truncatedJpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F, 0x00, 1, 2, 3, 4, 5, 6};

        assertThat(ImageMetadataStripper.strip(webp)).isSameAs(webp);
        assertThat(ImageMetadataStripper.strip(truncatedJpeg)).isSameAs(truncatedJpeg);
        assertThat(ImageMetadataStripper.strip(null)).isNull();
        assertThat(ImageMetadataStripper.strip(new byte[3])).hasSize(3);
    }
}
