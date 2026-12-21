package org.photoslide.composition;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageOutputStream;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Writes the pixels of the exported collage as JPEG through ImageIO. The
 * pixels are taken by JavaFX snapshots straight into the raster of the
 * image (no Swing involved).
 */
final class JpegExport {

    private static final float QUALITY = 0.92f;

    private JpegExport() {
    }

    /** An RGB image whose pixel array the snapshots fill. */
    static BufferedImage newImage(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    }

    /** The pixels of the image (0xAARRGGBB, alpha ignored). */
    static int[] pixels(BufferedImage img) {
        return ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    }

    /** Writes the JPEG with the resolution in its JFIF header (printing at the right size). */
    static void write(BufferedImage img, File out, int ppi) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(QUALITY);
            IIOMetadata meta = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(img), param);
            setDensity(meta, ppi);
            File tmp = new File(out.getParentFile(), out.getName() + ".part");
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(tmp)) {
                writer.setOutput(ios);
                writer.write(null, new IIOImage(img, null, meta), param);
            }
            Files.move(tmp.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            writer.dispose();
        }
    }

    private static void setDensity(IIOMetadata meta, int ppi) {
        try {
            String format = "javax_imageio_jpeg_image_1.0";
            Element tree = (Element) meta.getAsTree(format);
            NodeList jfif = tree.getElementsByTagName("app0JFIF");
            if (jfif.getLength() == 0) {
                return;
            }
            Element e = (Element) jfif.item(0);
            e.setAttribute("resUnits", "1");
            e.setAttribute("Xdensity", Integer.toString(ppi));
            e.setAttribute("Ydensity", Integer.toString(ppi));
            meta.setFromTree(format, tree);
        } catch (Exception ex) {
            // without the resolution: still a valid JPEG
        }
    }
}
