package org.photoslide.browserlighttable;

import java.awt.Desktop;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Node;
import javax.imageio.IIOImage;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.photoslide.DiagnosticsMail;
import org.photoslide.I18n;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.editortools.ToolDialogs;
import org.photoslide.editpipeline.EditPipeline;

/**
 * LightZone's "Show in folder" and "Send" of the browser: show the marked
 * photos in the Finder / Explorer, and email them as JPEG copies of a
 * moderate size with all edits applied.
 */
final class SharePhotos {

    private static final Logger LOG = Logger.getLogger(SharePhotos.class.getName());
    /** long edge of the emailed copies */
    static final int MAIL_SIZE = 2048;
    private static final float MAIL_QUALITY = 0.85f;

    private SharePhotos() {
    }

    /**
     * Opens the folder of each photo in the file manager with the photo
     * selected (one window per folder).
     */
    static void reveal(List<MediaFile> files) {
        Map<Path, Path> firstPerFolder = new LinkedHashMap<>();
        for (MediaFile m : files) {
            Path p = m.getPathStorage();
            if (p != null && p.getParent() != null) {
                firstPerFolder.putIfAbsent(p.getParent(), p);
            }
        }
        Thread.ofVirtual().start(() -> firstPerFolder.values().forEach(SharePhotos::reveal));
    }

    private static void reveal(Path file) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("mac")) {
                new ProcessBuilder("open", "-R", file.toString()).start().waitFor();
                return;
            }
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", "/select,", file.toString()).start();
                return;
            }
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
                Desktop.getDesktop().browseFileDirectory(file.toFile());
                return;
            }
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file.getParent().toFile());   // Linux: the folder
            }
        } catch (IOException | UnsupportedOperationException ex) {
            LOG.log(Level.WARNING, "Cannot show " + file + " in the file manager", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Renders the photos (all edits, crop, rotation) as JPEGs with a long
     * edge of MAIL_SIZE into a temporary folder and opens a new email with
     * them attached. Runs in the background; done is called on the JavaFX
     * thread at the end.
     */
    static void mail(List<MediaFile> photos, Node owner, Runnable done) {
        Thread.ofVirtual().start(() -> {
            List<File> attachments = new ArrayList<>();
            Path folder = null;
            try {
                folder = Files.createTempDirectory("PhotoSlide-send-");
                folder.toFile().deleteOnExit();
                for (MediaFile m : photos) {
                    File out = folder.resolve(jpegName(m)).toFile();
                    BufferedImage img = rgb(SwingFXUtils.fromFXImage(EditPipeline.renderFinal(m, MAIL_SIZE), null));
                    writeJpeg(img, out);
                    out.deleteOnExit();
                    attachments.add(out);
                }
            } catch (IOException | RuntimeException ex) {
                LOG.log(Level.WARNING, "Cannot prepare the photos for the email", ex);
            }
            boolean ok = !attachments.isEmpty();
            boolean attached = ok && DiagnosticsMail.compose("", I18n.t("browserLighttable.mailSubject", attachments.size()),
                    I18n.t("browserLighttable.mailBody"), attachments, folder.toFile());
            Path shown = folder;
            Platform.runLater(() -> {
                if (done != null) {
                    done.run();
                }
                if (!ok) {
                    ToolDialogs.inform(owner, I18n.t("browserLighttable.mailFailed"));
                } else if (!attached) {
                    ToolDialogs.inform(owner, I18n.t("browserLighttable.mailManual", shown.toString()));
                }
            });
        });
    }

    /** "IMG_1234.CR2" -> "IMG_1234.jpg" */
    private static String jpegName(MediaFile m) {
        String name = m.getName();
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name) + ".jpg";
    }

    /** JPEG knows no alpha channel. */
    private static BufferedImage rgb(BufferedImage src) {
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, java.awt.Color.WHITE, null);
        g.dispose();
        return out;
    }

    private static void writeJpeg(BufferedImage img, File out) throws IOException {
        ImageWriter writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(MAIL_QUALITY);
        try (ImageOutputStream ios = javax.imageio.ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }
}
