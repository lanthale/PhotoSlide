package org.photoslide.datamodel.multiframe;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.photoslide.datamodel.customformats.tiffsupport.TIFFImageLoader;
import org.w3c.dom.Node;

/**
 * Multipage TIFF through the TIFF reader of ImageIO (TwelveMonkeys). Every
 * IFD of the main chain is a page, except reduced resolution versions of
 * another page (NewSubfileType bit 0, e.g. an embedded preview).
 */
final class TiffFrameSource implements FrameSource {

    private static final Logger LOG = Logger.getLogger(TiffFrameSource.class.getName());
    private static final String TIFF_METADATA = "com_sun_media_imageio_plugins_tiff_image_1.0";
    private static final int NEW_SUBFILE_TYPE = 254;

    private final ImageInputStream in;
    private final ImageReader reader;
    /** image index of the reader per page */
    private final List<Integer> pages;
    private final FrameInfo info;

    private TiffFrameSource(ImageInputStream in, ImageReader reader) throws IOException {
        this.in = in;
        this.reader = reader;
        // random access: the IFDs of a TIFF are often at the end of the file
        reader.setInput(in, false, false);
        int n = reader.getNumImages(true);
        pages = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            if (i == 0 || !isReducedResolution(i)) {
                pages.add(i);
            }
        }
        info = pages.size() > 1 ? new FrameInfo(FrameInfo.Kind.PAGES, pages.size()) : FrameInfo.SINGLE;
    }

    static TiffFrameSource open(Path path) throws IOException {
        ImageInputStream in = ImageIO.createImageInputStream(path.toFile());
        if (in == null) {
            throw new IOException("Cannot open " + path);
        }
        ImageReader reader = null;
        try {
            reader = TIFFImageLoader.selectReader(in);
            return new TiffFrameSource(in, reader);
        } catch (IOException | RuntimeException ex) {
            if (reader != null) {
                reader.dispose();
            }
            in.close();
            throw ex;
        }
    }

    @Override
    public FrameInfo info() {
        return info;
    }

    @Override
    public Frame read(int index, int maxSize) throws IOException {
        if (index < 0) {
            throw new IndexOutOfBoundsException(index);
        }
        if (index >= pages.size()) {
            return null;
        }
        int image = pages.get(index);
        ImageReadParam param = reader.getDefaultReadParam();
        if (maxSize > 0) {
            int longest = Math.max(reader.getWidth(image), reader.getHeight(image));
            // subsampling skips pixels: leave twice the size for the filtered scaling
            int sub = longest / (2 * maxSize);
            if (sub > 1) {
                param.setSourceSubsampling(sub, sub, 0, 0);
            }
        }
        return Frame.of(reader.read(image, param), 0).fit(maxSize);
    }

    /**
     * @return {width, height} of the page without decoding it, null if there
     * is no such page
     */
    int[] size(int index) throws IOException {
        if (index < 0 || index >= pages.size()) {
            return null;
        }
        int image = pages.get(index);
        return new int[]{reader.getWidth(image), reader.getHeight(image)};
    }

    /**
     * @return the page in full size and depth (16 bit stay 16 bit), null if
     * there is no such page
     */
    java.awt.image.BufferedImage readPage(int index, javax.imageio.event.IIOReadProgressListener progress) throws IOException {
        if (index < 0 || index >= pages.size()) {
            return null;
        }
        if (progress != null) {
            reader.addIIOReadProgressListener(progress);
        }
        try {
            return reader.read(pages.get(index));
        } finally {
            reader.removeAllIIOReadProgressListeners();
        }
    }

    /**
     * @return true if NewSubfileType says "reduced resolution version of
     * another image"
     */
    private boolean isReducedResolution(int image) {
        try {
            IIOMetadata md = reader.getImageMetadata(image);
            if (md == null) {
                return false;
            }
            Node root = md.getAsTree(TIFF_METADATA);
            Node field = findField(root, NEW_SUBFILE_TYPE);
            if (field == null) {
                return false;
            }
            Node value = firstValue(field);
            if (value == null) {
                return false;
            }
            Node attr = value.getAttributes().getNamedItem("value");
            return attr != null && (Long.parseLong(attr.getNodeValue().trim()) & 1) != 0;
        } catch (IOException | RuntimeException ex) {
            LOG.log(Level.FINE, "Cannot read the metadata of TIFF image " + image, ex);
            return false;
        }
    }

    private static Node findField(Node node, int number) {
        for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
            if ("TIFFField".equals(n.getNodeName())) {
                Node num = n.getAttributes().getNamedItem("number");
                if (num != null && String.valueOf(number).equals(num.getNodeValue())) {
                    return n;
                }
            }
            Node found = findField(n, number);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** First TIFFLong/TIFFShort below a TIFFField (inside TIFFLongs/TIFFShorts). */
    private static Node firstValue(Node node) {
        for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getAttributes() != null && n.getAttributes().getNamedItem("value") != null) {
                return n;
            }
            Node found = firstValue(n);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Override
    public void close() {
        reader.dispose();
        try {
            in.close();
        } catch (IOException ex) {
            LOG.log(Level.FINE, null, ex);
        }
    }
}
