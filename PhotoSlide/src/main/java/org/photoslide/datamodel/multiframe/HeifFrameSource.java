package org.photoslide.datamodel.multiframe;

import java.io.IOException;
import java.nio.file.Path;
import org.libheifjava.DecodedImage;
import org.libheifjava.HeifFile;
import org.libheifjava.HeifImageInfo;
import org.libheifjava.HeifSequenceReader;

/**
 * HEIF/HEIC/AVIF through LibHeifFX (since 1.5.0):
 * <ul>
 * <li>a file with an image sequence (.heics, animated AVIF, HEIF with video
 * track) is an animation; like the JavaFX loader of LibHeifFX and like iOS
 * the sequence wins over a still primary image</li>
 * <li>a file with several still images (burst, collection) has pages, page 0
 * is the primary image</li>
 * </ul>
 */
final class HeifFrameSource implements FrameSource {

    private final HeifFile file;
    private final FrameInfo info;
    private final int loopCount;
    private HeifSequenceReader frames;
    private int nextFrame;

    private HeifFrameSource(HeifFile file) throws IOException {
        this.file = file;
        if (file.hasSequence()) {
            info = new FrameInfo(FrameInfo.Kind.ANIMATION, -1);
            loopCount = file.sequenceInfo().loopCount();
        } else {
            int n = file.getNumberOfImages();
            info = n > 1 ? new FrameInfo(FrameInfo.Kind.PAGES, n) : FrameInfo.SINGLE;
            loopCount = 1;
        }
    }

    static HeifFrameSource open(Path path) throws IOException {
        HeifFile file = HeifFile.open(path);
        try {
            return new HeifFrameSource(file);
        } catch (IOException | RuntimeException ex) {
            file.close();
            throw ex;
        }
    }

    @Override
    public FrameInfo info() {
        return info;
    }

    @Override
    public int loopCount() {
        return loopCount;
    }

    @Override
    public Frame read(int index, int maxSize) throws IOException {
        if (index < 0) {
            throw new IndexOutOfBoundsException(index);
        }
        if (info.isAnimation()) {
            return readSequenceFrame(index, maxSize);
        }
        if (index >= Math.max(1, info.count())) {
            return null;
        }
        // a thumbnail embedded in the file is used if it is large enough
        int minW = 0;
        int minH = 0;
        if (maxSize > 0) {
            HeifImageInfo ii = file.info(index);
            if (ii.width() >= ii.height()) {
                minW = maxSize;
            } else {
                minH = maxSize;
            }
        }
        DecodedImage<byte[]> img = file.decodeBytes(index, minW, minH);
        return toFrame(img.pixels(), img.width(), img.height(), img.channels(), 0).fit(maxSize);
    }

    /** Frames are decoded one after the other: going back restarts the track. */
    private Frame readSequenceFrame(int index, int maxSize) throws IOException {
        if (frames == null || index < nextFrame) {
            if (frames != null) {
                frames.close();
            }
            frames = file.openSequence();
            nextFrame = 0;
        }
        DecodedImage<int[]> img;
        do {
            img = frames.nextArgb();
            nextFrame++;
        } while (img != null && nextFrame <= index);
        if (img == null) {
            return null;
        }
        return new Frame(img.pixels(), img.width(), img.height(), img.durationMillis()).fit(maxSize);
    }

    /** RGB or RGBA bytes (or gray) to ARGB. */
    private static Frame toFrame(byte[] px, int w, int h, int channels, int duration) {
        int[] argb = new int[w * h];
        for (int i = 0, p = 0; i < argb.length; i++, p += channels) {
            int r = px[p] & 0xFF;
            int g = channels >= 3 ? px[p + 1] & 0xFF : r;
            int b = channels >= 3 ? px[p + 2] & 0xFF : r;
            int a = channels == 4 ? px[p + 3] & 0xFF : (channels == 2 ? px[p + 1] & 0xFF : 0xFF);
            argb[i] = (a << 24) | (r << 16) | (g << 8) | b;
        }
        return new Frame(argb, w, h, duration);
    }

    /**
     * @return the file, e.g. for 16 bit decoding of the primary image
     */
    HeifFile file() {
        return file;
    }

    @Override
    public void close() {
        file.close();       // also closes the sequence reader
    }
}
