package org.photoslide.slideshow;

import java.net.MalformedURLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaException;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.photoslide.BackgroundPause;
import org.photoslide.ThreadFactoryBuilder;
import org.photoslide.datamodel.MediaFile;

/**
 * Plays a slideshow in a window or on a whole screen, directly from the
 * photos and videos: only the next two slides are loaded ahead. Space pauses
 * and goes on, the right and left arrow (or page down and page up, as sent by
 * presentation remotes) go to the next and the previous slide,
 * Escape ends the show. All methods on the JavaFX thread.
 */
public final class SlideshowPlayer {

    private static final Logger LOG = Logger.getLogger(SlideshowPlayer.class.getName());
    /** slides loaded before they are shown */
    private static final int AHEAD = 2;
    /** a video that does not start or stops for this long is skipped */
    private static final double VIDEO_TIMEOUT = 20;
    /** the longest time that passes for the show between two pictures, in seconds */
    private static final double MAX_STEP = 0.25;

    /** @param title with the title of the show on it */
    public record Slide(MediaFile media, boolean title) {
    }

    private enum State {
        /** the next slide is not loaded yet, the current one stays */
        WAITING, TRANSITION, SHOWING
    }

    private final List<Slide> slides;
    private final SlideshowModel show;
    private final SlideCache cache;
    /** called once at the end with the number of slides shown */
    private final Consumer<Integer> onEnd;
    private final ExecutorService executor;
    private final Map<Integer, CompletableFuture<SlideNode>> prepared = new HashMap<>();
    private final Stage stage = new Stage();
    private final PictureArea area = new PictureArea();
    private final ProgressIndicator progress = new ProgressIndicator();
    private final Node pauseSign = pauseSign();
    private int imageSize;

    private State state = State.WAITING;
    /** the slide to be shown next; also read by the loading threads */
    private volatile int next;
    /** the slide in {@link #current} */
    private int currentIndex = -1;
    /** the user went to the slide {@link #next}: shown as soon as it is loaded, without transition */
    private boolean jumping;
    /** the jump goes back: slides that cannot be shown are left out backwards */
    private boolean back;
    private int shown;
    private SlideNode current;
    private SlideNode coming;
    private int comingIndex;
    private SlideTransition transition;
    /** seconds in the current state */
    private double time;
    private long lastNanos;
    private boolean paused;
    private boolean ended;
    private boolean wasFullScreen;
    private final ChangeListener<Boolean> fullScreenListener = (o, was, is) -> {
        if (is) {
            wasFullScreen = true;
        } else if (wasFullScreen) {
            stop();                                       // left with the means of the system
        }
    };
    private final AnimationTimer timer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            // after a hitch the slides go on where they were: none is skipped unseen
            double dt = lastNanos == 0 ? 0 : Math.min((now - lastNanos) / 1e9, MAX_STEP);
            lastNanos = now;
            if (!ended && (!paused || jumping)) {
                step(dt);
            }
        }
    };

    SlideshowPlayer(List<Slide> slides, SlideshowModel show, SlideCache cache, Consumer<Integer> onEnd) {
        this.slides = List.copyOf(slides);
        this.show = show;
        this.cache = cache;
        this.onEnd = onEnd;
        this.executor = Executors.newFixedThreadPool(AHEAD,
                new ThreadFactoryBuilder().setNamePrefix("slideshowPlayer").setDaemon(true).build());
    }

    /** The preview: a window in the shape of the show. */
    void playInWindow(Window owner, String title) {
        Rectangle2D screen = screenOf(owner).getVisualBounds();
        double[] size = show.format.fit(screen.getWidth() * 0.6, screen.getHeight() * 0.7);
        stage.initOwner(owner);
        stage.setTitle(title);
        open(screenOf(owner), size[0], size[1]);
        stage.setX(screen.getMinX() + (screen.getWidth() - stage.getWidth()) / 2);
        stage.setY(screen.getMinY() + (screen.getHeight() - stage.getHeight()) / 2);
    }

    /** The show, on the whole screen. */
    void playOnScreen(Screen screen, String title) {
        Rectangle2D b = screen.getBounds();
        stage.setTitle(title);
        stage.setX(b.getMinX());
        stage.setY(b.getMinY());
        stage.setFullScreenExitHint("");
        stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
        stage.fullScreenProperty().addListener(fullScreenListener);
        open(screen, b.getWidth(), b.getHeight());
        stage.getScene().setCursor(Cursor.NONE);
        stage.setFullScreen(true);
    }

    static Screen screenOf(Window w) {
        return Screen.getScreensForRectangle(w.getX(), w.getY(), Math.max(1, w.getWidth()), Math.max(1, w.getHeight()))
                .stream().findFirst().orElse(Screen.getPrimary());
    }

    private void open(Screen screen, double width, double height) {
        double[] biggest = show.format.fit(screen.getBounds().getWidth(), screen.getBounds().getHeight());
        imageSize = (int) Math.ceil(Math.max(biggest[0], biggest[1]) * screen.getOutputScaleX());
        progress.setMaxSize(48, 48);
        StackPane root = new StackPane(area, progress, pauseSign);
        root.setStyle("-fx-background-color: black;");
        StackPane.setAlignment(pauseSign, Pos.BOTTOM_RIGHT);
        pauseSign.setVisible(false);
        Scene scene = new Scene(root, width, height, Color.BLACK);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (handleKey(e.getCode())) {
                e.consume();
            }
        });
        stage.setScene(scene);
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/org/photoslide/img/Installericon.png")));
        stage.setOnHidden(e -> stop());
        BackgroundPause.pause(this);
        cache.setPaused(true);
        stage.show();
        stage.toFront();
        prepareAhead();
        timer.start();
    }

    /**
     * The keys of the show. Presentation remotes (e.g. Logitech) are keyboards
     * for the system; their next and back buttons send page down and page up.
     */
    private boolean handleKey(KeyCode key) {
        switch (key) {
            case RIGHT, PAGE_DOWN -> jump(1);
            case LEFT, PAGE_UP -> jump(-1);
            case SPACE -> setPaused(!paused);
            case ESCAPE -> stop();
            default -> {
                return false;
            }
        }
        return true;
    }

    boolean isEnded() {
        return ended;
    }

    void setPaused(boolean pause) {
        if (ended || paused == pause) {
            return;
        }
        paused = pause;
        pauseSign.setVisible(pause);
        if (current != null && current.player != null && state == State.SHOWING) {
            if (pause) {
                current.player.pause();
            } else {
                current.player.play();
            }
        }
    }

    /**
     * Goes to the next (1) or previous (-1) slide at once; a paused show stays
     * paused. Before the first and after the last slide nothing happens.
     */
    void jump(int direction) {
        if (ended) {
            return;
        }
        // during a transition the coming slide counts as the one shown
        int target = (jumping ? next : next - 1) + direction;
        if (target < 0 || target >= slides.size()) {
            return;
        }
        if (coming != null) {
            area.getChildren().remove(coming);
            coming.dispose();
            coming = null;
            current.apply(SlideTransition.Look.FULL);
            if (direction < 0 && current.player == null) {
                // back to the slide that was just leaving
                next = currentIndex + 1;
                state = State.SHOWING;
                time = 0;
                prepareAhead();
                return;
            }
        }
        if (current != null && current.player != null) {
            current.player.pause();
        }
        next = target;
        jumping = true;
        back = direction < 0;
        state = State.WAITING;
        time = 0;
        prepareAhead();
        tryNext();
    }

    /** Ends the show at once; twice does no harm. */
    void stop() {
        if (ended) {
            return;
        }
        ended = true;
        timer.stop();
        executor.shutdownNow();
        prepared.values().forEach(SlideshowPlayer::drop);
        prepared.clear();
        if (current != null) {
            current.dispose();
        }
        if (coming != null) {
            coming.dispose();
        }
        area.getChildren().clear();
        BackgroundPause.resume(this);
        cache.setPaused(false);
        // JavaFX keeps the last full screen window: it must not hold the show and the module
        stage.setOnHidden(null);
        stage.fullScreenProperty().removeListener(fullScreenListener);
        stage.close();
        stage.setScene(new Scene(new Pane()));
        onEnd.accept(shown);
    }

    private static void drop(CompletableFuture<SlideNode> f) {
        f.thenAccept(SlideNode::dispose);
        f.cancel(false);
    }

    // ---------------------------------------------------------------- the course of the show

    private void step(double dt) {
        time += dt;
        switch (state) {
            case WAITING -> tryNext();
            case TRANSITION -> {
                double length = transition.seconds();
                apply(transition.at(time / length));
                if (time >= length) {
                    begin(time - length);
                }
            }
            case SHOWING -> {
                if (current.isOver(time, dt)) {
                    double rest = current.player != null ? 0 : time - show.seconds;
                    state = State.WAITING;
                    time = Math.max(0, rest);
                    tryNext();
                }
            }
        }
    }

    private void tryNext() {
        while (next < slides.size()) {
            CompletableFuture<SlideNode> f = prepared.get(next);
            if (f == null) {
                prepareAhead();
                f = prepared.get(next);
            }
            if (!f.isDone()) {
                time = 0;                                 // late: the show takes longer
                progress.setVisible(jumping || current == null);
                return;
            }
            prepared.remove(next);
            int index = next;
            Slide slide = slides.get(index);
            try {
                SlideNode node = f.join();
                next = index + 1;
                prepareAhead();
                show(node, index);
                return;
            } catch (CompletionException | java.util.concurrent.CancellationException ex) {
                LOG.log(Level.WARNING, "Slide left out: " + slide.media().getPathStorage(), ex.getCause());
                if (index == 0) {
                    back = false;                         // nothing before: forward again
                }
                next = back ? index - 1 : index + 1;
                prepareAhead();
            }
        }
        stop();
    }

    private void show(SlideNode slide, int index) {
        progress.setVisible(false);
        boolean cut = jumping || current == null;
        jumping = false;
        back = false;
        comingIndex = index;
        coming = slide;
        area.getChildren().add(slide);
        area.layout();
        transition = show.transition.pick();
        if (cut || transition.seconds() == 0) {
            begin(cut ? 0 : time);
        } else {
            state = State.TRANSITION;
            apply(transition.at(time / transition.seconds()));
        }
    }

    /** The coming slide is the current one now. */
    private void begin(double alreadyShown) {
        if (current != null) {
            area.getChildren().remove(current);
            current.dispose();
        }
        current = coming;
        currentIndex = comingIndex;
        coming = null;
        current.apply(SlideTransition.Look.FULL);
        shown++;
        state = State.SHOWING;
        time = alreadyShown;
        if (current.player != null && !paused) {
            current.player.play();
        }
    }

    private void apply(SlideTransition.Frame f) {
        if (current != null) {
            current.apply(f.out());
        }
        coming.apply(f.in());
    }

    // ---------------------------------------------------------------- loading ahead

    private void prepareAhead() {
        prepared.entrySet().removeIf(e -> {
            if (isAhead(e.getKey())) {
                return false;
            }
            drop(e.getValue());                           // the user went elsewhere
            return true;
        });
        for (int i = next; i < Math.min(slides.size(), next + AHEAD); i++) {
            if (!prepared.containsKey(i)) {
                Slide s = slides.get(i);
                prepared.put(i, s.media().isVideoFile() ? prepareVideo(s) : preparePhoto(s, i));
            }
        }
    }

    private boolean isAhead(int index) {
        int n = next;
        return index >= n && index < n + AHEAD;
    }

    private CompletableFuture<SlideNode> preparePhoto(Slide s, int index) {
        return CompletableFuture.supplyAsync(() -> {
            if (!isAhead(index)) {
                throw new java.util.concurrent.CancellationException(); // passed over meanwhile
            }
            try {
                return cache.load(s.media(), imageSize);
            } catch (java.io.IOException ex) {
                throw new CompletionException(ex);
            }
        }, executor).thenApply(img -> new SlideNode(new ImageView(img), null, 0, s.title() ? titleText() : null));
    }

    private CompletableFuture<SlideNode> prepareVideo(Slide s) {
        CompletableFuture<SlideNode> f = new CompletableFuture<>();
        try {
            MediaPlayer p = new MediaPlayer(new Media(s.media().getPathStorage().toUri().toURL().toExternalForm()));
            SlideNode node = new SlideNode(new MediaView(p), p, s.media().getRotationAngleProperty().get(), null);
            p.setOnError(() -> {
                LOG.log(Level.WARNING, "Cannot play " + s.media().getPathStorage(), p.getError());
                node.over = true;
                f.completeExceptionally(p.getError());
            });
            p.setOnReady(() -> {
                p.pause();                                // shows the first frame
                f.complete(node);
            });
            p.setOnEndOfMedia(() -> node.over = true);
            f.orTimeout((long) VIDEO_TIMEOUT, TimeUnit.SECONDS);
            // not ready in time, broken, or the show was ended before
            f.whenComplete((n, ex) -> {
                if (ex != null) {
                    Platform.runLater(p::dispose);
                }
            });
        } catch (MediaException | MalformedURLException | IllegalArgumentException | UnsupportedOperationException ex) {
            f.completeExceptionally(ex);
        }
        return f;
    }

    private Text titleText() {
        Text t = new Text(show.titleText);
        t.setTextAlignment(TextAlignment.CENTER);
        t.setFill(Color.web(show.titleColor));
        DropShadow shadow = new DropShadow(12, 0, 2, Color.rgb(0, 0, 0, 0.75));
        shadow.setSpread(0.25);
        t.setEffect(shadow);
        return t;
    }

    private static Node pauseSign() {
        Rectangle a = new Rectangle(8, 28, Color.WHITE);
        Rectangle b = new Rectangle(8, 28, Color.WHITE);
        b.setX(16);
        javafx.scene.Group g = new javafx.scene.Group(a, b);
        g.setOpacity(0.7);
        g.setEffect(new DropShadow(6, Color.BLACK));
        StackPane.setMargin(g, new javafx.geometry.Insets(0, 28, 28, 0));
        return g;
    }

    /** The picture area in the format of the show, in the middle of the window. */
    private final class PictureArea extends Pane {

        private final Rectangle clip = new Rectangle();

        PictureArea() {
            setClip(clip);
        }

        @Override
        protected void layoutChildren() {
            double[] s = show.format.fit(getWidth(), getHeight());
            double x = (getWidth() - s[0]) / 2;
            double y = (getHeight() - s[1]) / 2;
            clip.setX(x);
            clip.setY(y);
            clip.setWidth(s[0]);
            clip.setHeight(s[1]);
            for (Node n : getChildren()) {
                n.resizeRelocate(x, y, s[0], s[1]);
            }
        }
    }

    /** A photo or video, wholly visible on black. */
    private final class SlideNode extends Pane {

        private final Node content;
        private final MediaPlayer player;
        private final boolean turned;
        private final Text text;
        private final Rectangle clip = new Rectangle();
        private SlideTransition.Look look = SlideTransition.Look.FULL;
        private boolean over;
        private double lastVideoTime = -1;
        private double still;

        SlideNode(Node content, MediaPlayer player, double rotation, Text text) {
            this.content = content;
            this.player = player;
            this.text = text;
            this.turned = Math.round(rotation / 90) % 2 != 0;
            content.setRotate(rotation);
            if (content instanceof ImageView v) {
                v.setPreserveRatio(true);
                v.setSmooth(true);
            } else if (content instanceof MediaView v) {
                v.setPreserveRatio(true);
                v.setSmooth(true);
            }
            setStyle("-fx-background-color: black;");
            getChildren().add(content);
            if (text != null) {
                getChildren().add(text);
            }
        }

        @Override
        protected void layoutChildren() {
            double w = getWidth();
            double h = getHeight();
            double fw = turned ? h : w;
            double fh = turned ? w : h;
            if (content instanceof ImageView v) {
                v.setFitWidth(fw);
                v.setFitHeight(fh);
            } else if (content instanceof MediaView v) {
                v.setFitWidth(fw);
                v.setFitHeight(fh);
            }
            center(content, w, h);
            if (text != null) {
                text.setWrappingWidth(w * 0.9);
                text.setFont(Font.font(Font.getDefault().getFamily(), FontWeight.BOLD, Math.max(1, h * show.titleSize / 100)));
                center(text, w, h);
            }
            apply(look);
        }

        private void center(Node n, double w, double h) {
            var b = n.getLayoutBounds();
            n.relocate((w - b.getWidth()) / 2, (h - b.getHeight()) / 2);
        }

        void apply(SlideTransition.Look l) {
            look = l;
            setOpacity(l.opacity());
            setTranslateX(l.x() * getWidth());
            setScaleX(l.scale());
            setScaleY(l.scale());
            if (l.visible() < 1) {
                clip.setWidth(l.visible() * getWidth());
                clip.setHeight(getHeight());
                setClip(clip);
            } else {
                setClip(null);
            }
        }

        /** The slide was shown long enough; a video: it is at its end, or does not go on. */
        boolean isOver(double shownFor, double dt) {
            if (player == null) {
                return shownFor >= show.seconds;
            }
            double t = player.getCurrentTime().toSeconds();
            still = t == lastVideoTime ? still + dt : 0;
            lastVideoTime = t;
            return over || still > VIDEO_TIMEOUT;
        }

        void dispose() {
            if (player != null) {
                player.dispose();
            }
            if (content instanceof ImageView v) {
                v.setImage(null);
            }
        }
    }
}
