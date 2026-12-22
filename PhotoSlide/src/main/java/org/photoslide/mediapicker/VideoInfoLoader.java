package org.photoslide.mediapicker;

import java.net.MalformedURLException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.media.Media;
import javafx.scene.media.MediaException;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.util.Duration;
import org.photoslide.datamodel.MediaFile;

/**
 * Length and first frame of videos, read with the JavaFX player, one video
 * after the other. A video it cannot play is reported as such: it could not
 * be shown either. All methods on the JavaFX thread.
 */
public final class VideoInfoLoader {

    private static final Logger LOG = Logger.getLogger(VideoInfoLoader.class.getName());
    private static final double THUMBNAIL = 200;
    /** a video that does not start (network share gone, no codec) must not stop the others */
    private static final Duration TIMEOUT = Duration.seconds(20);

    private final Deque<MediaFile> queue = new ArrayDeque<>();
    /** by path: seconds of the videos read, NaN = cannot be played */
    private final Map<String, Double> seconds = new HashMap<>();
    private final Set<String> requested = new HashSet<>();
    private final Runnable onChange;
    private MediaPlayer player;
    private PauseTransition timeout;
    private MediaFile current;
    private boolean stopped;

    /** @param onChange called after each video */
    public VideoInfoLoader(Runnable onChange) {
        this.onChange = onChange;
    }

    private static String key(MediaFile m) {
        return m.getPathStorage().toString();
    }

    public void request(MediaFile m) {
        if (stopped || !requested.add(key(m))) {
            return;
        }
        queue.add(m);
        if (current == null) {
            next();
        }
    }

    /** False until the length of the video is known or it is clear that it cannot be played. */
    public boolean isKnown(MediaFile m) {
        return seconds.containsKey(key(m));
    }

    public boolean isUnplayable(MediaFile m) {
        Double s = seconds.get(key(m));
        return s != null && s.isNaN();
    }

    /** The length in seconds, 0 if it is not known. */
    public double seconds(MediaFile m) {
        Double s = seconds.get(key(m));
        return s == null || s.isNaN() ? 0 : s;
    }

    /** "1:05", empty if the length is not known. */
    public String lengthText(MediaFile m) {
        double s = seconds(m);
        return s <= 0 ? "" : String.format("%d:%02d", Math.round(s) / 60, Math.round(s) % 60);
    }

    /** Forgets the videos (another folder is shown). */
    public void clear() {
        queue.clear();
        requested.clear();
        seconds.clear();
        release();
    }

    /** Ends the reading for good. */
    public void shutdown() {
        stopped = true;
        clear();
    }

    private void release() {
        current = null;
        if (timeout != null) {
            timeout.stop();
            timeout = null;
        }
        if (player != null) {
            player.dispose();
            player = null;
        }
    }

    private void next() {
        release();
        MediaFile m = queue.poll();
        if (m == null || stopped) {
            return;
        }
        current = m;
        try {
            MediaPlayer p = new MediaPlayer(new Media(m.getPathStorage().toUri().toURL().toExternalForm()));
            player = p;
            p.setMute(true);
            MediaView view = new MediaView(p);
            view.setPreserveRatio(true);
            view.setFitWidth(THUMBNAIL);
            view.setFitHeight(THUMBNAIL);
            p.setOnError(() -> failed(p, p.getError()));
            p.setOnReady(p::play);
            // the first frame is there once the time moves
            p.currentTimeProperty().addListener((o, a, b) -> {
                if (b.toMillis() > 0) {
                    Platform.runLater(() -> read(p, view));
                }
            });
            p.setOnEndOfMedia(() -> read(p, view));
            timeout = new PauseTransition(TIMEOUT);
            timeout.setOnFinished(e -> failed(p, null));
            timeout.play();
        } catch (MediaException | MalformedURLException | IllegalArgumentException | UnsupportedOperationException ex) {
            failed(player, ex);
        }
    }

    private void read(MediaPlayer p, MediaView view) {
        if (p != player || current == null) {
            return;
        }
        MediaFile m = current;
        double length = p.getTotalDuration() == null ? Double.NaN : p.getTotalDuration().toSeconds();
        if (Double.isNaN(length) || Double.isInfinite(length) || length <= 0) {
            failed(p, null);
            return;
        }
        WritableImage frame = view.snapshot(new SnapshotParameters(), null);
        m.setImage(frame);
        done(m, length);
    }

    private void failed(MediaPlayer p, Exception ex) {
        if (p != player || current == null) {
            return;
        }
        LOG.log(Level.WARNING, "Cannot play the video " + current.getPathStorage(), ex);
        MediaFile m = current;
        m.setLoadingError(true);
        done(m, Double.NaN);
    }

    private void done(MediaFile m, double length) {
        seconds.put(key(m), length);
        m.setLoading(false);
        // not inside a callback of the player that is disposed now
        MediaPlayer finished = player;
        Platform.runLater(() -> {
            if (finished == player) {
                next();
            }
        });
        onChange.run();
    }
}
