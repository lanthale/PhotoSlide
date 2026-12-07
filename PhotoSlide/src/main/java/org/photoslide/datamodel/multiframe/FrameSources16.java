package org.photoslide.datamodel.multiframe;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import org.libheifjava.DecodedImage;
import org.libheifjava.HeifDecodingListener;
import org.libheifjava.HeifFile;
import org.libheifjava.HeifSequenceReader;
import org.photoslide.datamodel.AwtImage16;
import org.photoslide.datamodel.FxImage16;
import org.photoslide.datamodel.Image16;

/**
 * The image the editor works on and the export writes for files with
 * several frames: the frame/page the user chose (see
 * MediaFile.getSelectedFrame). HEIF is decoded with 16 bit per channel
 * (10/12 bit HEIC/AVIF keep their precision), TIFF pages keep their depth,
 * WebP frames are 8 bit.
 */
public final class FrameSources16 {

    private FrameSources16() {
    }

    /**
     * @param frame the frame/page, 0 = the first one; behind the last one
     * the first one is used (e.g. the file was replaced)
     * @return the image for editing, or null if this class does not handle
     * the file (the caller loads it the usual way)
     */
    public static Image16 readForEdit(Path path, int frame, DoubleConsumer progress) throws IOException {
        String name = path.getFileName().toString();
        if (FrameSource.isHeif(name)) {
            return readHeif(path, frame, progress);
        }
        String ending = ending(name);
        if (FrameSource.TIFF_ENDINGS.contains(ending)) {
            // page 0: the TIFF code of the pipeline (16 bit, memory friendly)
            return frame > 0 ? readTiffPage(path, frame, progress) : null;
        }
        if (!FrameSource.WEBP_ENDINGS.contains(ending)) {
            return null;
        }
        try (FrameSource source = FrameSource.open(path)) {
            if (source == null || !source.info().isAnimation()) {
                return null;
            }
            // the ANMF chunks can be smaller than the canvas: composited frame
            Frame f = source.read(frame, 0);
            if (f == null) {
                f = source.read(0, 0);
            }
            progress.accept(1);
            return f == null ? null : FxImage16.fromArgb(f.argb(), f.width(), f.height());
        }
    }

    private static Image16 readTiffPage(Path path, int page, DoubleConsumer progress) throws IOException {
        try (TiffFrameSource source = TiffFrameSource.open(path)) {
            BufferedImage img = source.readPage(page, null);
            if (img == null) {
                return null;            // no such page (any more): page 0 the usual way
            }
            progress.accept(1);
            return AwtImage16.fromBufferedImage(img);
        }
    }

    private static Image16 readHeif(Path path, int frame, DoubleConsumer progress) throws IOException {
        try (HeifFile file = HeifFile.open(path)) {
            file.setDecodingListener(new HeifDecodingListener() {
                @Override
                public void progress(int done, int total) {
                    if (total > 0) {
                        progress.accept((double) done / total);
                    }
                }

                @Override
                public boolean isCanceled() {
                    return Thread.currentThread().isInterrupted();
                }
            });
            DecodedImage<short[]> img = null;
            if (file.hasSequence()) {
                // frames are decoded one after the other: the earlier ones as 8 bit (faster)
                try (HeifSequenceReader frames = file.openSequence()) {
                    boolean exists = true;
                    for (int i = 0; i < frame && exists; i++) {
                        exists = frames.nextArgb() != null;
                    }
                    img = exists ? frames.next16() : null;
                }
                if (img == null && frame > 0) {
                    try (HeifSequenceReader frames = file.openSequence()) {
                        img = frames.next16();
                    }
                }
            } else {
                int n = file.getNumberOfImages();
                img = file.decode16(frame < n ? frame : 0);
            }
            if (img == null) {
                throw new IOException("No image in " + path);
            }
            return AwtImage16.fromSrgb16(img.pixels(), img.width(), img.height(), img.channels());
        }
    }

    /**
     * Width and height of a frame/page in full size without decoding it.
     * Frames of an animation all have the canvas size.
     *
     * @return {width, height} or null if it cannot be read
     */
    public static int[] frameSize(Path path, int frame) {
        String name = path.getFileName().toString();
        try {
            if (FrameSource.isHeif(name)) {
                try (HeifFile file = HeifFile.open(path)) {
                    if (file.hasSequence()) {
                        var info = file.sequenceInfo();
                        return new int[]{info.width(), info.height()};
                    }
                    var info = file.info(Math.min(frame, file.getNumberOfImages() - 1));
                    return new int[]{info.width(), info.height()};
                }
            }
            if (FrameSource.TIFF_ENDINGS.contains(ending(name))) {
                try (TiffFrameSource source = TiffFrameSource.open(path)) {
                    return source.size(frame);
                }
            }
            try (FrameSource source = FrameSource.open(path)) {
                Frame f = source == null ? null : source.read(0, 0);
                return f == null ? null : new int[]{f.width(), f.height()};
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static String ending(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
