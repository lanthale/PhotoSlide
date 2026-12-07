package org.photoslide.datamodel.multiframe;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Animated WebP. The TwelveMonkeys reader decodes every ANMF chunk as its
 * own (often smaller) image, but neither tells where it is placed nor how
 * long it is shown. So the chunks are read here (RIFF: VP8X, ANIM, ANMF)
 * and the frames are composited on the canvas as the WebP container
 * specification says (offset, alpha blending, dispose to background).
 */
final class WebpFrameSource implements FrameSource {

    private static final Logger LOG = Logger.getLogger(WebpFrameSource.class.getName());

    /** Independent of the IIORegistry, like the JavaFX loader of PhotoSlide. */
    private static final WebPImageReaderSpi WEBP_SPI = new WebPImageReaderSpi();

    /** position, size and play options of one ANMF chunk */
    private record AnimFrame(int x, int y, int width, int height, int duration, boolean blend, boolean dispose) {
    }

    private final ImageInputStream in;
    private final ImageReader reader;
    private final int canvasWidth;
    private final int canvasHeight;
    private final int loopCount;
    private final List<AnimFrame> anim;
    private final FrameInfo info;

    // composition state: the canvas after frame nextFrame - 1
    private int[] canvas;
    private int nextFrame;

    private WebpFrameSource(Path path) throws IOException {
        int[] size = new int[2];
        int[] loops = {0};
        anim = readChunks(path, size, loops);
        canvasWidth = size[0];
        canvasHeight = size[1];
        loopCount = loops[0];
        info = anim.size() > 1 ? new FrameInfo(FrameInfo.Kind.ANIMATION, anim.size()) : FrameInfo.SINGLE;
        in = ImageIO.createImageInputStream(path.toFile());
        if (in == null) {
            throw new IOException("Cannot open " + path);
        }
        reader = WEBP_SPI.createReaderInstance();
        reader.setInput(in, false, true);
    }

    static WebpFrameSource open(Path path) throws IOException {
        return new WebpFrameSource(path);
    }

    @Override
    public FrameInfo info() {
        return info;
    }

    @Override
    public int loopCount() {
        return info.isAnimation() ? loopCount : 1;
    }

    @Override
    public Frame read(int index, int maxSize) throws IOException {
        if (index < 0) {
            throw new IndexOutOfBoundsException(index);
        }
        if (!info.isAnimation()) {
            return index == 0 ? Frame.of(reader.read(0), 0).fit(maxSize) : null;
        }
        if (index >= anim.size()) {
            return null;
        }
        // every frame builds on the canvas of the previous ones
        if (canvas == null || index < nextFrame) {
            canvas = new int[canvasWidth * canvasHeight];     // transparent, as browsers do
            nextFrame = 0;
        }
        while (nextFrame <= index) {
            if (nextFrame > 0 && anim.get(nextFrame - 1).dispose()) {
                fill(anim.get(nextFrame - 1), 0);
            }
            draw(anim.get(nextFrame), Frame.of(reader.read(nextFrame), 0));
            nextFrame++;
        }
        AnimFrame a = anim.get(index);
        return new Frame(Arrays.copyOf(canvas, canvas.length), canvasWidth, canvasHeight, a.duration()).fit(maxSize);
    }

    private void fill(AnimFrame a, int argb) {
        for (int y = a.y(); y < Math.min(canvasHeight, a.y() + a.height()); y++) {
            int from = y * canvasWidth + a.x();
            Arrays.fill(canvas, from, from + Math.max(0, Math.min(a.width(), canvasWidth - a.x())), argb);
        }
    }

    private void draw(AnimFrame a, Frame f) {
        int w = Math.min(f.width(), canvasWidth - a.x());
        int h = Math.min(f.height(), canvasHeight - a.y());
        for (int y = 0; y < h; y++) {
            int src = y * f.width();
            int dst = (a.y() + y) * canvasWidth + a.x();
            for (int x = 0; x < w; x++) {
                int s = f.argb()[src + x];
                canvas[dst + x] = a.blend() ? over(s, canvas[dst + x]) : s;
            }
        }
    }

    /** Source over destination, non-premultiplied ARGB. */
    private static int over(int s, int d) {
        int sa = s >>> 24;
        if (sa == 255) {
            return s;
        }
        if (sa == 0) {
            return d;
        }
        int da = d >>> 24;
        int outA = sa + da * (255 - sa) / 255;
        if (outA == 0) {
            return 0;
        }
        int r = channel(s >> 16, sa, d >> 16, da, outA);
        int g = channel(s >> 8, sa, d >> 8, da, outA);
        int b = channel(s, sa, d, da, outA);
        return (outA << 24) | (r << 16) | (g << 8) | b;
    }

    private static int channel(int s, int sa, int d, int da, int outA) {
        return ((s & 0xFF) * sa + (d & 0xFF) * da * (255 - sa) / 255) / outA;
    }

    /**
     * Reads the chunk headers of the RIFF container.
     *
     * @param size receives the canvas width and height (VP8X)
     * @param loops receives the loop count (ANIM, 0 = endless)
     * @return the ANMF chunks in file order
     */
    private static List<AnimFrame> readChunks(Path path, int[] size, int[] loops) throws IOException {
        List<AnimFrame> frames = new ArrayList<>();
        try (RandomAccessFile f = new RandomAccessFile(path.toFile(), "r")) {
            byte[] header = new byte[12];
            f.readFully(header);
            if (!"RIFF".equals(fourCC(header, 0)) || !"WEBP".equals(fourCC(header, 8))) {
                throw new IOException("Not a WebP file: " + path);
            }
            long end = Math.min(f.length(), 8 + u32(header, 4));
            long pos = 12;
            byte[] chunk = new byte[8];
            byte[] payload = new byte[16];
            while (pos + 8 <= end) {
                f.seek(pos);
                f.readFully(chunk);
                String id = fourCC(chunk, 0);
                long len = u32(chunk, 4);
                int need = switch (id) {
                    case "VP8X" -> 10;
                    case "ANIM" -> 6;
                    case "ANMF" -> 16;
                    default -> 0;
                };
                if (need > 0 && len >= need) {
                    f.readFully(payload, 0, need);
                    switch (id) {
                        case "VP8X" -> {
                            size[0] = u24(payload, 4) + 1;
                            size[1] = u24(payload, 7) + 1;
                        }
                        case "ANIM" -> loops[0] = (payload[4] & 0xFF) | (payload[5] & 0xFF) << 8;
                        default -> {
                            int flags = payload[15];
                            frames.add(new AnimFrame(u24(payload, 0) * 2, u24(payload, 3) * 2,
                                    u24(payload, 6) + 1, u24(payload, 9) + 1, u24(payload, 12),
                                    (flags & 2) == 0, (flags & 1) != 0));
                        }
                    }
                }
                pos += 8 + len + (len & 1);         // chunks are padded to an even size
            }
        }
        if (!frames.isEmpty() && (size[0] <= 0 || size[1] <= 0)) {
            LOG.log(Level.WARNING, "Animated WebP without canvas size: {0}", path);
            frames.clear();
        }
        return frames;
    }

    private static String fourCC(byte[] b, int o) {
        return new String(b, o, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static long u32(byte[] b, int o) {
        return (b[o] & 0xFFL) | (b[o + 1] & 0xFFL) << 8 | (b[o + 2] & 0xFFL) << 16 | (b[o + 3] & 0xFFL) << 24;
    }

    private static int u24(byte[] b, int o) {
        return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16;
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
