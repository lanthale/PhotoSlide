package org.photoslide.editormedia;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;
import org.photoslide.I18n;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.datamodel.MediaFile;
import org.photoslide.datamodel.multiframe.Frame;
import org.photoslide.datamodel.multiframe.FrameInfo;
import org.photoslide.datamodel.multiframe.FrameSource;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.editpipeline.ImagePreview16;

/**
 * Shows the other images of a file with several frames in the editor:
 * plays animations (HEIF/AVIF sequences, animated WebP) like the iPhone
 * does and pages through multipage TIFFs and HEIF bursts.
 * <p>
 * The edit pipeline works on frame 0. Frame 0 is therefore always shown by
 * the editor's own image view (with all edits); the other frames are shown
 * unedited in an image view on top of it.
 */
public final class FramePlayer {

    private static final Logger LOG = Logger.getLogger(FramePlayer.class.getName());

    /** longest side of the frames in the viewer */
    private static final int MAX_SIZE = 2048;
    /** memory for the decoded frames of one animation (ARGB) */
    private static final long FRAME_BUDGET = 512L * 1024 * 1024;
    private static final int MAX_FRAMES = 1000;

    private final ImageView editorView;
    private final ImagePreview16 preview;
    private final ImageView frameView = new ImageView();
    private final HBox bar = new HBox();
    private final Button prevButton = iconButton("fa-step-backward", "frames.previous");
    private final Button playButton = iconButton("fa-play", "frames.play");
    private final Button nextButton = iconButton("fa-step-forward", "frames.next");
    private final Button chooseButton = iconButton("fa-check", "frames.choose");
    private final Label label = new Label();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            new ThreadFactoryBuilder().setNamePrefix("framePlayer").build());

    private MediaFile file;
    private FrameInfo info = FrameInfo.SINGLE;
    /** frames read so far (index = frame); null = not read yet */
    private final List<Image> frames = new ArrayList<>();
    private final List<Integer> durations = new ArrayList<>();
    /** all frames of the animation are read */
    private boolean complete;
    private int loopCount = 1;
    private int index;
    private int loopsPlayed;
    private boolean playing;
    private boolean loading;
    private PauseTransition timer;
    /** increased with every file: results of older tasks are dropped */
    private volatile long generation;
    private Consumer<MediaFile> onChosen;
    /** a frame was chosen and the view does not show it edited yet: keep it on top */
    private boolean awaitingRender;

    /**
     * @param stack the pane that contains the image view (directly or in
     * a container)
     * @param editorView the view the edited image is shown in
     * @param preview the pipeline that fills editorView
     */
    public FramePlayer(StackPane stack, ImageView editorView, ImagePreview16 preview) {
        this.editorView = editorView;
        this.preview = preview;
        frameView.setPreserveRatio(true);
        frameView.setSmooth(true);
        // same place, size and quarter turn as the edited image
        frameView.fitWidthProperty().bind(editorView.fitWidthProperty());
        frameView.fitHeightProperty().bind(editorView.fitHeightProperty());
        frameView.rotateProperty().bind(editorView.rotateProperty());
        frameView.setVisible(false);
        frameView.setMouseTransparent(true);
        // directly above the edited image
        Node above = editorView;
        while (above.getParent() != null && above.getParent() != stack) {
            above = above.getParent();
        }
        stack.getChildren().add(stack.getChildren().indexOf(above) + 1, frameView);

        bar.setId("frame-bar");
        bar.setAlignment(Pos.CENTER);
        bar.setMaxSize(HBox.USE_PREF_SIZE, HBox.USE_PREF_SIZE);
        bar.setPickOnBounds(false);
        bar.getChildren().addAll(prevButton, playButton, label, nextButton, chooseButton);
        Tooltip.install(label, new Tooltip(I18n.t("frames.edited")));
        bar.setVisible(false);
        StackPane.setAlignment(bar, Pos.TOP_CENTER);
        stack.getChildren().add(bar);

        prevButton.setOnAction(e -> step(-1));
        nextButton.setOnAction(e -> step(1));
        playButton.setOnAction(e -> togglePlay());
        chooseButton.setOnAction(e -> choose());
        // undo/redo or a changed sidecar can change the chosen frame
        EditPipeline.addReloadListener(f -> {
            if (f == file && !playing) {
                showFrame(index);
            }
        });
        stack.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!info.isMulti()) {
                return;
            }
            if (e.getCode() == KeyCode.PAGE_DOWN) {
                step(1);
                e.consume();
            } else if (e.getCode() == KeyCode.PAGE_UP) {
                step(-1);
                e.consume();
            } else if (e.getCode() == KeyCode.SPACE && info.isAnimation()) {
                togglePlay();
                e.consume();
            }
        });
    }

    /** Shows the controls for the file (or hides them). JavaFX thread. */
    public void setFile(MediaFile f) {
        stop();
        file = f;
        info = f == null || f.getMediaType() != MediaFile.MediaTypes.IMAGE || f.getFrameInfo() == null ? FrameInfo.SINGLE : f.getFrameInfo();
        bar.setVisible(info.isMulti());
        playButton.setVisible(info.isAnimation());
        playButton.setManaged(info.isAnimation());
        index = info.isMulti() ? f.getSelectedFrame() : 0;
        showFrame(index);
    }

    /** Runs after another frame was chosen for editing (JavaFX thread). */
    public void setOnChosen(Consumer<MediaFile> onChosen) {
        this.onChosen = onChosen;
    }

    /** The frame/page that is edited and exported (the edited view shows it). */
    private int chosen() {
        return file == null ? 0 : file.getSelectedFrame();
    }

    /**
     * Uses the shown frame for editing and export. The unedited frame stays
     * on top until the editor's view got the edited one.
     */
    private void choose() {
        MediaFile f = file;
        if (f == null || index == chosen()) {
            return;
        }
        pause();
        int target = index;
        chooseButton.setDisable(true);
        awaitingRender = true;
        EditPipeline.chooseFrame(f, target, () -> {
            if (f != file) {
                return;
            }
            preview.runWhenShown(() -> {
                awaitingRender = false;
                if (f == file && !playing) {
                    showFrame(index);
                }
            });
            updateLabel();
            if (onChosen != null) {
                onChosen.accept(f);
            }
        });
    }

    /** Stops playing, forgets the frames and shows the edited image. JavaFX thread. */
    public void stop() {
        generation++;
        awaitingRender = false;
        pause();
        frames.clear();
        durations.clear();
        complete = false;
        loading = false;
        index = 0;
        loopsPlayed = 0;
        loopCount = 1;
        showFrame(0);
        file = null;
        info = FrameInfo.SINGLE;
        bar.setVisible(false);
    }

    public void shutdown() {
        stop();
        executor.shutdownNow();
    }

    private void togglePlay() {
        if (playing) {
            pause();
        } else {
            play();
        }
    }

    private void play() {
        if (!info.isAnimation()) {
            return;
        }
        playing = true;
        loopsPlayed = 0;
        playButton.setGraphic(new FontIcon("fa-pause"));
        updateLabel();
        if (!complete) {
            loadAll(() -> {
                if (playing) {
                    scheduleNext();
                }
            });
        } else {
            scheduleNext();
        }
    }

    private void pause() {
        playing = false;
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        playButton.setGraphic(new FontIcon("fa-play"));
        updateLabel();
        if (file != null) {
            showFrame(index);       // the chosen frame: edited view again
        }
    }

    private void scheduleNext() {
        if (!playing || frames.isEmpty()) {
            return;
        }
        int shown = index < durations.size() ? durations.get(index) : 100;
        timer = new PauseTransition(Duration.millis(shown));
        timer.setOnFinished(e -> {
            if (!playing) {
                return;
            }
            int next = index + 1;
            if (next >= frames.size()) {
                loopsPlayed++;
                if (loopCount > 0 && loopsPlayed >= loopCount) {
                    pause();
                    showFrame(chosen());
                    return;
                }
                next = 0;
            }
            showFrame(next);
            scheduleNext();
        });
        timer.play();
    }

    private void step(int delta) {
        pause();
        if (info.isAnimation()) {
            // frames of an animation build on each other: read them all once
            if (!complete) {
                loadAll(() -> showFrame(Math.floorMod(index + delta, frames.size())));
            } else {
                showFrame(Math.floorMod(index + delta, frames.size()));
            }
            return;
        }
        int t = Math.floorMod(index + delta, Math.max(1, info.count()));
        if (t == chosen() || (t < frames.size() && frames.get(t) != null)) {
            showFrame(t);
        } else {
            loadOne(t);
        }
    }

    /** number of frames, -1 if not known yet */
    private int total() {
        return complete ? frames.size() : info.count();
    }

    /** Reads one frame/page in the background (pages are read on demand). */
    private void loadOne(int target) {
        MediaFile f = file;
        if (f == null || loading) {
            return;
        }
        long gen = generation;
        loading = true;
        updateLabel();
        executor.submit(() -> {
            Image img = null;
            int duration = 0;
            Throwable error = null;
            try (FrameSource source = FrameSource.open(f.getPathStorage())) {
                Frame fr = source == null ? null : source.read(target, MAX_SIZE);
                if (fr != null) {
                    img = fr.toFxImage();
                    duration = fr.playMillis();
                }
            } catch (IOException | RuntimeException ex) {
                error = ex;
            }
            final Image result = img;
            final int d = duration;
            final Throwable err = error;
            Platform.runLater(() -> {
                if (gen != generation) {
                    return;
                }
                loading = false;
                if (err != null) {
                    LOG.log(Level.WARNING, "Cannot read frame " + target + " of " + f.getPathStorage(), err);
                    updateLabel();
                    return;
                }
                if (result == null) {
                    showFrame(chosen());
                    return;
                }
                put(target, result, d);
                showFrame(target);
            });
        });
    }

    /** Reads all frames of the animation (within the memory budget). */
    private void loadAll(Runnable then) {
        MediaFile f = file;
        if (f == null || loading) {
            return;
        }
        long gen = generation;
        loading = true;
        updateLabel();
        executor.submit(() -> {
            List<Image> images = new ArrayList<>();
            List<Integer> times = new ArrayList<>();
            int loops = 0;
            Throwable error = null;
            try (FrameSource source = FrameSource.open(f.getPathStorage())) {
                if (source != null) {
                    loops = source.loopCount();
                    long bytes = 0;
                    Frame fr;
                    while (images.size() < MAX_FRAMES && (fr = source.read(images.size(), MAX_SIZE)) != null) {
                        if (gen != generation) {
                            return;                 // another file was selected
                        }
                        bytes += 4L * fr.width() * fr.height();
                        if (bytes > FRAME_BUDGET && !images.isEmpty()) {
                            LOG.log(Level.INFO, "Animation {0}: only the first {1} frames fit into memory",
                                    new Object[]{f.getPathStorage(), images.size()});
                            break;
                        }
                        images.add(fr.toFxImage());
                        times.add(fr.playMillis());
                    }
                }
            } catch (IOException | RuntimeException ex) {
                error = ex;
            }
            final int l = loops;
            final Throwable err = error;
            Platform.runLater(() -> {
                if (gen != generation) {
                    return;
                }
                loading = false;
                if (err != null) {
                    LOG.log(Level.WARNING, "Cannot read the frames of " + f.getPathStorage(), err);
                }
                if (images.isEmpty()) {
                    pause();
                    updateLabel();
                    return;
                }
                frames.clear();
                durations.clear();
                frames.addAll(images);
                durations.addAll(times);
                complete = true;
                loopCount = l;
                then.run();
                updateLabel();
            });
        });
    }

    private void put(int target, Image img, int duration) {
        while (frames.size() <= target) {
            frames.add(null);
            durations.add(100);
        }
        frames.set(target, img);
        durations.set(target, duration);
    }

    /**
     * The chosen frame is the edited image of the view; the others (and all
     * frames while an animation plays) are shown unedited on top.
     */
    private void showFrame(int i) {
        index = Math.max(0, i);
        boolean loaded = index < frames.size() && frames.get(index) != null;
        boolean other = loaded && (playing || awaitingRender || index != chosen());
        frameView.setImage(other ? frames.get(index) : null);
        frameView.setVisible(other);
        editorView.setOpacity(other ? 0 : 1);
        updateLabel();
    }

    private void updateLabel() {
        // while an animation plays only the pause button is shown; frame number,
        // paging and choosing come back on pause (and while the frames load)
        boolean controls = !(playing && !loading);
        for (javafx.scene.Node n : new javafx.scene.Node[]{prevButton, label, nextButton, chooseButton}) {
            n.setVisible(controls);
            n.setManaged(controls);
        }
        if (!controls) {
            return;
        }
        if (info == null) {
            info = FrameInfo.SINGLE;
        }
        if (!info.isMulti()) {
            label.setText("");
            return;
        }
        if (loading) {
            label.setText(I18n.t("frames.loading"));
            return;
        }
        int n = total();
        String text;
        if (info.isAnimation()) {
            text = n > 0 ? I18n.t("frames.frame", index + 1, n) : I18n.t("frames.frameUnknown", index + 1);
        } else {
            text = I18n.t("frames.page", index + 1, n);
        }
        boolean isChosen = index == chosen();
        label.setText(isChosen ? text + " " + I18n.t("frames.chosen") : text);
        chooseButton.setDisable(isChosen || playing);
    }

    private static Button iconButton(String icon, String tooltipKey) {
        Button b = new Button();
        b.setGraphic(new FontIcon(icon));
        b.setFocusTraversable(false);
        b.setTooltip(new Tooltip(I18n.t(tooltipKey)));
        return b;
    }
}
