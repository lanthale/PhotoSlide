package org.photoslide;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.zip.CRC32;

/**
 * Writes the print resolution (pixels per inch) into an exported file, like
 * LightZone's PPI field: JPEG JFIF header or EXIF, PNG pHYs chunk, TIFF
 * XResolution/YResolution. Only the resolution values change, never the
 * pixels. Called after the metadata were written (they may bring the 72 PPI
 * of the camera along).
 */
public final class ExportResolution {

    private static final Logger LOG = Logger.getLogger(ExportResolution.class.getName());

    private ExportResolution() {
    }

    /** @param extension jpg, png, tif/tiff */
    public static void write(Path file, String extension, int ppi) {
        if (ppi <= 0) {
            return;
        }
        try {
            byte[] data = Files.readAllBytes(file);
            String ext = extension.toLowerCase();
            byte[] out;
            if (ext.startsWith("jp")) {
                out = jpeg(data, ppi);
            } else if (ext.equals("png")) {
                out = png(data, ppi);
            } else if (ext.startsWith("tif")) {
                out = data.clone();
                tiff(out, 0, out.length, ppi);
            } else {
                return;
            }
            Files.write(file, out);
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.WARNING, "Cannot write the resolution into " + file, ex);
        }
    }

    // ------------------------------------------------------------------
    // JPEG
    // ------------------------------------------------------------------
    static byte[] jpeg(byte[] d, int ppi) {
        if (d.length < 4 || (d[0] & 0xFF) != 0xFF || (d[1] & 0xFF) != 0xD8) {
            return d;
        }
        byte[] out = d.clone();
        boolean done = false;
        int p = 2;
        while (p + 4 <= out.length && (out[p] & 0xFF) == 0xFF) {
            int marker = out[p + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                break;                                  // image data: no more headers
            }
            int len = ((out[p + 2] & 0xFF) << 8) | (out[p + 3] & 0xFF);
            int seg = p + 4;
            if (marker == 0xE0 && len >= 16 && ascii(out, seg, "JFIF\0")) {
                out[seg + 7] = 1;                       // dots per inch
                put16(out, seg + 8, ppi);
                put16(out, seg + 10, ppi);
                done = true;
            } else if (marker == 0xE1 && len >= 14 && ascii(out, seg, "Exif\0\0")) {
                done |= tiff(out, seg + 6, p + 2 + len, ppi);
            }
            p += 2 + len;
        }
        if (done) {
            return out;
        }
        // no resolution yet: a small EXIF block after the start marker (no JFIF
        // header: the RGB JPEGs of the export carry an Adobe marker, JFIF would
        // declare them YCbCr)
        byte[] tiff = new byte[66];
        tiff[0] = 'M';
        tiff[1] = 'M';
        put16(tiff, 2, 42);
        put32(tiff, 4, 8);
        put16(tiff, 8, 3);
        int[][] entries = {{282, 5, 1, 50}, {283, 5, 1, 58}, {296, 3, 1, 2 << 16}};
        for (int i = 0; i < 3; i++) {
            int e = 10 + i * 12;
            put16(tiff, e, entries[i][0]);
            put16(tiff, e + 2, entries[i][1]);
            put32(tiff, e + 4, entries[i][2]);
            put32(tiff, e + 8, entries[i][3]);
        }
        put32(tiff, 46, 0);
        put32(tiff, 50, ppi);
        put32(tiff, 54, 1);
        put32(tiff, 58, ppi);
        put32(tiff, 62, 1);
        int len = 2 + 6 + tiff.length;
        byte[] res = new byte[out.length + 2 + len];
        System.arraycopy(out, 0, res, 0, 2);
        res[2] = (byte) 0xFF;
        res[3] = (byte) 0xE1;
        put16(res, 4, len);
        System.arraycopy("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1), 0, res, 6, 6);
        System.arraycopy(tiff, 0, res, 12, tiff.length);
        System.arraycopy(out, 2, res, 4 + len, out.length - 2);
        return res;
    }

    // ------------------------------------------------------------------
    // PNG
    // ------------------------------------------------------------------
    static byte[] png(byte[] d, int ppi) {
        if (d.length < 33 || (d[1] != 'P' || d[2] != 'N' || d[3] != 'G')) {
            return d;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(d.length + 21);
        out.write(d, 0, 8);
        int p = 8;
        boolean written = false;
        while (p + 12 <= d.length) {
            int len = get32(d, p, false);
            String type = new String(d, p + 4, 4, StandardCharsets.ISO_8859_1);
            int total = 12 + len;
            if (!type.equals("pHYs")) {
                out.write(d, p, total);
            }
            if (type.equals("IHDR") && !written) {
                out.writeBytes(phys(ppi));
                written = true;
            }
            p += total;
        }
        return out.toByteArray();
    }

    private static byte[] phys(int ppi) {
        int ppm = (int) Math.round(ppi / 0.0254);
        byte[] c = new byte[21];
        put32(c, 0, 9);
        c[4] = 'p';
        c[5] = 'H';
        c[6] = 'Y';
        c[7] = 's';
        put32(c, 8, ppm);
        put32(c, 12, ppm);
        c[16] = 1;                                      // metre
        CRC32 crc = new CRC32();
        crc.update(c, 4, 13);
        put32(c, 17, (int) crc.getValue());
        return c;
    }

    // ------------------------------------------------------------------
    // TIFF (also the EXIF block of a JPEG)
    // ------------------------------------------------------------------
    /**
     * Sets XResolution, YResolution (RATIONAL) and ResolutionUnit (inch) in
     * IFD0 of the TIFF structure at base, where the tags exist.
     */
    static boolean tiff(byte[] d, int base, int end, int ppi) {
        if (base + 8 > end) {
            return false;
        }
        boolean le = d[base] == 'I';
        int ifd = get32(d, base + 4, le);
        int p = base + ifd;
        if (ifd <= 0 || p + 2 > end) {
            return false;
        }
        int n = get16(d, p, le);
        boolean found = false;
        for (int i = 0; i < n; i++) {
            int e = p + 2 + i * 12;
            if (e + 12 > end) {
                break;
            }
            int tag = get16(d, e, le);
            int type = get16(d, e + 2, le);
            if ((tag == 282 || tag == 283) && type == 5) {
                int at = base + get32(d, e + 8, le);
                if (at + 8 <= end) {
                    put32(d, at, ppi, le);
                    put32(d, at + 4, 1, le);
                    found = true;
                }
            } else if (tag == 296 && type == 3) {
                put16(d, e + 8, 2, le);                 // inch
            }
        }
        if (!found) {
            LOG.log(Level.FINE, "No resolution tags in the TIFF structure");
        }
        return found;
    }

    // ------------------------------------------------------------------
    private static boolean ascii(byte[] d, int at, String s) {
        if (at + s.length() > d.length) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (d[at + i] != (byte) s.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    private static int get16(byte[] d, int p, boolean le) {
        return le ? (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) : ((d[p] & 0xFF) << 8) | (d[p + 1] & 0xFF);
    }

    private static int get32(byte[] d, int p, boolean le) {
        return le ? (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8) | ((d[p + 2] & 0xFF) << 16) | ((d[p + 3] & 0xFF) << 24)
                : ((d[p] & 0xFF) << 24) | ((d[p + 1] & 0xFF) << 16) | ((d[p + 2] & 0xFF) << 8) | (d[p + 3] & 0xFF);
    }

    private static void put16(byte[] d, int p, int v) {
        put16(d, p, v, false);
    }

    private static void put16(byte[] d, int p, int v, boolean le) {
        if (le) {
            d[p] = (byte) v;
            d[p + 1] = (byte) (v >> 8);
        } else {
            d[p] = (byte) (v >> 8);
            d[p + 1] = (byte) v;
        }
    }

    private static void put32(byte[] d, int p, int v) {
        put32(d, p, v, false);
    }

    private static void put32(byte[] d, int p, int v, boolean le) {
        for (int i = 0; i < 4; i++) {
            int shift = le ? 8 * i : 24 - 8 * i;
            d[p + i] = (byte) (v >> shift);
        }
    }
}
