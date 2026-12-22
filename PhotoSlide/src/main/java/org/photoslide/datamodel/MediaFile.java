/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.photoslide.datamodel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.StringTokenizer;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.media.Media;
import javafx.util.Callback;
import org.photoslide.browsermetadata.Coordinate;
import org.photoslide.browsermetadata.DMSCoordinate;
import org.photoslide.browsermetadata.DegreeCoordinate;
import org.photoslide.browsermetadata.Point;
import org.photoslide.editpipeline.EditPipeline;
import org.photoslide.imageops.Geometry;
import org.photoslide.imageops.ImageFilter;
import org.photoslide.imageops.ToolRegistry;

/**
 *
 * @author selfemp
 */
public class MediaFile implements Serializable {

    private static final long serialVersionUID = 2L;
    private static volatile Consumer<MediaFile> editsSavedListener;
    private String name;
    private transient String libraryName;
    private String pathStorage;
    private SimpleBooleanProperty loading;
    private SimpleBooleanProperty loadingError;

    private Image image;
    private Image unModifiyAbleImage;
    private Media media;

    private SimpleStringProperty title;
    /** author / photographer (IPTC By-line, XMP dc:creator) */
    private SimpleStringProperty creator;
    /** copyright notice (IPTC Copyright Notice, XMP dc:rights) */
    private SimpleStringProperty copyright;
    private SimpleStringProperty keywords;
    private SimpleStringProperty camera;
    private SimpleStringProperty comments;
    private SimpleDoubleProperty rotationAngle;
    private SimpleIntegerProperty rating;
    private SimpleStringProperty place;
    private SimpleStringProperty faces;
    /** Faces of the photo (from the XMP sidecar, MWG regions); "faces" holds their names. */
    private volatile java.util.List<FaceRegion> faceRegions = java.util.List.of();
    private volatile boolean facesScanned;
    private Rectangle2D cropView;
    /** Flip and straighten, applied after the tools (see Geometry). */
    private Geometry geometry;
    private Point2D orignalImageSize;
    private LocalDateTime recordTime;
    private SimpleBooleanProperty deleted;
    private SimpleBooleanProperty selected;
    private SimpleStringProperty stackName;
    private SimpleIntegerProperty stackPos;
    private SimpleBooleanProperty stacked;
    private FileTime creationTime;
    private FileTime lastModifyTime;
    private boolean subViewSelected;
    private ObservableList<ImageFilter> filterList;
    /** Assumed width of the original when only the thumbnail is known (for radii of filters). */
    private static final double TYPICAL_IMAGE_WIDTH = 6000;
    private Point gpsPosition;
    private LocalDateTime gpsDateTime;
    private double gpsHeight;
    private SimpleBooleanProperty bookmarked;
    /** Counts reloads of the edits from disk, so grid cells redraw their thumbnail. */
    private SimpleIntegerProperty editVersion;

    public static enum MediaTypes {
        IMAGE,
        VIDEO,
        NONE
    }

    public static enum VideoTypes {
        SUPPORTED,
        UNSUPPORTED
    }
    private VideoTypes videoSupported;
    private MediaTypes mediaType;
    /** animation / pages, set when the thumbnail is loaded (not persisted) */
    private volatile org.photoslide.datamodel.multiframe.FrameInfo frameInfo = org.photoslide.datamodel.multiframe.FrameInfo.SINGLE;
    /** the frame/page of an animation or multipage file that is edited and exported (sidecar) */
    private volatile int selectedFrame;
    /** the frame the thumbnail shows */
    private volatile int thumbnailFrame;

    private void writeObject(ObjectOutputStream oos)
            throws IOException {
        //oos.defaultWriteObject();
        MediaFile_Serializable convertToSerializable = MediaFile_Serializable.convertToSerializable(this);
        oos.writeObject(convertToSerializable);
    }

    private void readObject(ObjectInputStream ois)
            throws ClassNotFoundException, IOException {
        //ois.defaultReadObject();
        initData();
        MediaFile_Serializable mserial = (MediaFile_Serializable) ois.readObject();
        MediaFile_Serializable.convertToMediaFile(mserial, this);
    }

    public MediaFile() {
        editVersion = new SimpleIntegerProperty(0);
        bookmarked = new SimpleBooleanProperty(false);
        loading = new SimpleBooleanProperty(true);
        loadingError = new SimpleBooleanProperty(false);
        subViewSelected = false;
        deleted = new SimpleBooleanProperty(false);
        selected = new SimpleBooleanProperty(false);
        stackName = new SimpleStringProperty();
        stackPos = new SimpleIntegerProperty(-1);
        stacked = new SimpleBooleanProperty(false);
        place = new SimpleStringProperty();
        faces = new SimpleStringProperty();
        filterList = FXCollections.observableArrayList();

        mediaType = MediaTypes.NONE;
        title = new SimpleStringProperty();
        creator = new SimpleStringProperty();
        copyright = new SimpleStringProperty();
        keywords = new SimpleStringProperty();
        camera = new SimpleStringProperty();
        comments = new SimpleStringProperty();
        rotationAngle = new SimpleDoubleProperty(0.0);
        rating = new SimpleIntegerProperty(0);
        gpsHeight = -1;
        orignalImageSize = null;
        cropView = null;
        geometry = Geometry.NONE;
    }

    public void initData() {
        editVersion = new SimpleIntegerProperty(0);
        bookmarked = new SimpleBooleanProperty(false);
        loading = new SimpleBooleanProperty(true);
        loadingError = new SimpleBooleanProperty(false);
        subViewSelected = false;
        deleted = new SimpleBooleanProperty(false);
        selected = new SimpleBooleanProperty(false);
        stackName = new SimpleStringProperty();
        stackPos = new SimpleIntegerProperty(-1);
        stacked = new SimpleBooleanProperty(false);
        place = new SimpleStringProperty();
        faces = new SimpleStringProperty();
        filterList = FXCollections.observableArrayList();
        title = new SimpleStringProperty();
        creator = new SimpleStringProperty();
        copyright = new SimpleStringProperty();
        keywords = new SimpleStringProperty();
        camera = new SimpleStringProperty();
        comments = new SimpleStringProperty();
        rotationAngle = new SimpleDoubleProperty(0.0);
        rating = new SimpleIntegerProperty(0);
        gpsHeight = -1;
        orignalImageSize = null;
        cropView = null;
        geometry = Geometry.NONE;
        // field initializers do not run when a cached MediaFile is deserialized
        frameInfo = org.photoslide.datamodel.multiframe.FrameInfo.SINGLE;
    }

    /**
     * This method steers on which properties a re-draw is occuring on the
     * visible cells. One of the most important functions to show in the UI any
     * changes inside of the mediafiles
     *
     * @return the list of mediafiles with the properties changed which is the
     * base for the re-draw happening
     */
    public static Callback<MediaFile, Observable[]> extractor() {
        return (MediaFile p) -> new Observable[]{p.loading, p.bookmarked, p.deleted, p.title, p.rotationAngle, p.rating, p.selected, p.editVersion};
    }

    public Image setFilters() {
        if (this.unModifiyAbleImage != null) {
            if (filterList.isEmpty() && geometry.isIdentity()) {
                return getClonedImage(unModifiyAbleImage);
            }
            // radii are given for the full image; its width is only known after a crop,
            // otherwise assume a typical camera width
            double fullWidth = orignalImageSize != null ? orignalImageSize.getX() : TYPICAL_IMAGE_WIDTH;
            return EditPipeline.applyTo(unModifiyAbleImage, getFilterListWithoutImageData(), geometry, fullWidth);
        } else {
            return this.image;
        }
    }

    public void setImage(Image image) {
        this.image = image;
    }

    public void setMedia(Media video, VideoTypes videoTypes) {
        this.media = video;
        this.videoSupported = videoTypes;
    }

    public Image getImage() {
        return image;
    }

    public URL getImageUrl() throws MalformedURLException {
        return this.getPathStorage().toUri().toURL();
    }

    public Media getMedia() {
        return media;
    }

    public String getName() {
        return name;
    }

    /**
     * The name shown to the user: for a file of a photo library its original
     * file name (the library stores it under an id), else {@link #getName()}.
     */
    public String getDisplayName() {
        return libraryName != null ? libraryName : name;
    }

    /**
     * Sets the original file name of a file of a photo library (not stored in
     * the cache, set again on loading); null for other files.
     */
    public void setLibraryName(String libraryName) {
        this.libraryName = libraryName;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * Writes the edits and metadata into the XMP sidecar of the file (see
     * XmpSidecar). Properties of other programs in that file are kept.
     */
    public void saveEdits() {
        try {
            XmpSidecar.write(this);
        } catch (IOException ex) {
            Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot save edits to " + getEditFilePath(), ex);
            return;
        }
        Consumer<MediaFile> listener = editsSavedListener;
        if (listener != null) {
            listener.accept(this);
        }
        editsChanged();
    }

    /** views with their own MediaFile of a photo, see addEditsChangedListener */
    private static final java.util.List<Consumer<Path>> EDITS_CHANGED_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * Adds a listener called with the path of a photo after its edits were
     * saved, deleted or read again (changed by another program): views that
     * keep an own MediaFile of the photo read them again. Any thread.
     */
    public static void addEditsChangedListener(Consumer<Path> listener) {
        EDITS_CHANGED_LISTENERS.add(listener);
    }

    private void editsChanged() {
        EDITS_CHANGED_LISTENERS.forEach(l -> l.accept(getPathStorage()));
    }

    /**
     * Sets the listener called after the edits of any file were saved (the
     * search index).
     */
    public static void setEditsSavedListener(Consumer<MediaFile> listener) {
        editsSavedListener = listener;
    }

    /**
     * Reads the XMP sidecar, which is the reference for all edits. Without a
     * sidecar the former properties file ({@code Ω_<name>.edit}) is read and
     * converted (the sidecar is written and the old file is deleted); without
     * either, all edits are reset.
     */
    public void readEdits() {
        try {
            if (XmpSidecar.read(this)) {
                return;
            }
        } catch (IOException ex) {
            Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot read " + getEditFilePath(), ex);
            return;
        }
        if (readLegacyEditFile()) {
            try {
                XmpSidecar.write(this);
                Files.deleteIfExists(getLegacyEditFilePath());
            } catch (IOException ex) {
                Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot convert " + getLegacyEditFilePath() + " to XMP", ex);
            }
        } else {
            // no sidecar: the file has no edits (values e.g. from an old cache are dropped)
            resetEdits();
        }
    }

    /**
     * Like {@link #readEdits()}, but with the names of the edit files of the
     * folder from one directory listing: a file without sidecar or legacy edit
     * file needs no access to the file system (on a network share each check
     * takes milliseconds).
     *
     * @param editFileNames lower case names of the .xmp/.edit files in the folder
     */
    public void readEdits(Set<String> editFileNames) {
        String name = getPathStorage().getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = (dot > 0 ? name.substring(0, dot) : name).toLowerCase();
        // lower case: on a case insensitive file system IMG.XMP belongs to IMG.jpg,
        // on a case sensitive one a wrong match only reads the file system as before
        if (editFileNames.contains(base + ".xmp")
                || editFileNames.contains(base + ".edit")
                || editFileNames.contains("ω_" + base + ".edit")) {
            readEdits();
        } else {
            resetEdits();
        }
    }

    /** Counts saved changes of the edits: views showing the edited thumbnail listen to it. */
    public ReadOnlyIntegerProperty editVersionProperty() {
        return editVersion;
    }

    /** Lets grid cells redraw the thumbnail with the current edits. JavaFX thread. */
    public void thumbnailChanged() {
        editVersion.set(editVersion.get() + 1);
    }

    /**
     * Reads the edits again after the sidecar was changed or deleted by
     * another program, and lets grid cells redraw. JavaFX thread.
     */
    public void reloadEdits() {
        readEdits();
        thumbnailChanged();
        editsChanged();
    }

    /**
     * Like {@link #reloadEdits()} for a file that is shown: the sidecar is
     * read in a background thread (network share), the edits are set on
     * the FX thread, then {@code onReloaded} runs there.
     */
    public void reloadEditsAsync(Runnable onReloaded) {
        Thread.ofVirtual().start(() -> {
            com.adobe.internal.xmp.XMPMeta meta;
            try {
                meta = XmpSidecar.readSidecar(this);
            } catch (IOException ex) {
                Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot read " + getEditFilePath(), ex);
                return;
            }
            javafx.application.Platform.runLater(() -> {
                if (meta != null) {
                    try {
                        XmpSidecar.apply(meta, this);
                    } catch (IOException ex) {
                        Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, null, ex);
                        return;
                    }
                } else {
                    // sidecar deleted (rare): former edit file or no edits
                    readEdits();
                }
                editsChanged();
                thumbnailChanged();
                onReloaded.run();
            });
        });
    }

    /**
     * Sets everything that is stored in the sidecar back to the defaults.
     * Values that come from the image file itself (camera, dates) stay.
     */
    private void resetEdits() {
        filterList.clear();
        rating.set(0);
        title.set(null);
        comments.set(null);
        keywords.set(null);
        place.set(null);
        setFaceRegions(null);
        facesScanned = false;
        gpsPosition = null;
        gpsHeight = -1;
        gpsDateTime = null;
        rotationAngle.set(0.0);
        deleted.set(false);
        cropView = null;
        geometry = Geometry.NONE;
        selectedFrame = 0;
        orignalImageSize = null;
        stacked.set(false);
        stackName.set(null);
        stackPos.set(-1);
    }

    /**
     * Reads the former properties file. Kept to convert old edits.
     *
     * @return true if the file existed and was read
     */
    private boolean readLegacyEditFile() {
        String fileNameWithOutExt = pathStorage.toString().substring(0, pathStorage.toString().lastIndexOf("."));
        String fileNameWithExt = fileNameWithOutExt + ".edit";
        Path source = new File(fileNameWithExt).toPath();

        if (new File(fileNameWithExt).exists()) {
            try {
                Files.move(source, getLegacyEditFilePath());
            } catch (IOException ex) {
                Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, null, ex);
            }
        }

        fileNameWithExt = getLegacyEditFilePath().toString();
        if (!new File(fileNameWithExt).exists()) {
            return false;
        }

        try (InputStream input = new FileInputStream(fileNameWithExt)) {

            Properties prop = new Properties();

            // load a properties file
            prop.load(input);

            if (prop.getProperty("title") != null) {
                title.setValue(prop.getProperty("title"));
            }
            if (prop.getProperty("keywords") != null) {
                keywords.setValue(prop.getProperty("keywords"));
            }
            if (prop.getProperty("comments") != null) {
                comments.setValue(prop.getProperty("comments"));
            }
            if (prop.getProperty("camera") != null) {
                camera.setValue(prop.getProperty("camera"));
            }
            if (prop.getProperty("rotation") != null) {
                rotationAngle.setValue(Double.parseDouble(prop.getProperty("rotation")));
            }
            if (prop.getProperty("rating") != null) {
                rating.setValue(Integer.parseInt(prop.getProperty("rating")));
            }
            if (prop.getProperty("deleted") != null) {
                deleted.setValue(Boolean.parseBoolean(prop.getProperty("deleted")));
            }
            if (prop.getProperty("stacked") != null) {
                stacked.setValue(Boolean.parseBoolean(prop.getProperty("stacked")));
            }
            if (prop.getProperty("stackPos") != null) {
                stackPos.setValue(Integer.parseInt(prop.getProperty("stackPos")));
            }
            if (prop.getProperty("stackName") != null) {
                stackName.setValue(prop.getProperty("stackName"));
            }
            String cropValue = prop.getProperty("crop");
            if (cropValue != null) {
                StringTokenizer defaultTokenizer = new StringTokenizer(cropValue, ";");
                double[] rectValues = new double[4];
                int i = 0;
                while (defaultTokenizer.hasMoreTokens()) {
                    String nextToken = defaultTokenizer.nextToken();
                    rectValues[i] = Double.parseDouble(nextToken);
                    i++;
                }
                cropView = new Rectangle2D(rectValues[0], rectValues[1], rectValues[2], rectValues[3]);
            }
            String sizeValue = prop.getProperty("orgImgSize");
            if (sizeValue != null) {
                StringTokenizer defaultTokenizer = new StringTokenizer(sizeValue, ";");
                double[] pointValues = new double[2];
                int i = 0;
                while (defaultTokenizer.hasMoreTokens()) {
                    String nextToken = defaultTokenizer.nextToken();
                    pointValues[i] = Double.parseDouble(nextToken);
                    i++;
                }
                orignalImageSize = new Point2D(pointValues[0], pointValues[1]);
            }
            ObjectMapper mapper = new ObjectMapper();
            ArrayList<ImageFilter> rawList = new ArrayList<>();
            for (Enumeration<?> names = prop.propertyNames(); names.hasMoreElements();) {
                String key = (String) names.nextElement();
                if (key.contains("ImageFilter:") == true) {
                    ImageFilter ifm = null;
                    try {
                        String cname = key.substring(12);
                        ifm = (ImageFilter) mapper.readValue(prop.getProperty(key), filterClass(cname));
                    } catch (JsonProcessingException | ClassNotFoundException ex) {
                        Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot find class name in config file", ex);
                    }
                    if (ifm != null) {
                        if (rawList.contains(ifm) == false) {
                            rawList.add(ifm);
                        }
                    }
                }
            }
            if (rawList.isEmpty() == false) {
                rawList.sort(Comparator.comparing(imageFilter -> imageFilter.getPosition()));
                for (ImageFilter imageFilter : rawList) {
                    if (filterList.contains(imageFilter) == false) {
                        filterList.add(imageFilter);
                    }
                }
            }
            if (prop.getProperty("gpsDateTime") != null) {
                String propStr = prop.getProperty("gpsDateTime", null);
                if (propStr != null) {
                    try {
                        gpsDateTime = LocalDateTime.parse(propStr);
                    } catch (DateTimeParseException e) {
                        Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot convert GPS date/time!", e);
                    }
                }
            }
            if (prop.getProperty("place") != null) {
                place.setValue(prop.getProperty("place"));
            }
            if (prop.getProperty("gpsHeight", null) != null) {
                gpsHeight = Double.parseDouble(prop.getProperty("gpsHeight", "-1"));
            }
            if (prop.getProperty("gpsPosition") != null && prop.getProperty("gpsPosition").length() > 2) {
                String property = prop.getProperty("gpsPosition");
                if (property.contains("°")) {
                    setGpsPositionFromDMS(property);
                } else {
                    setGpsPositionFromDegree(property);
                }
            }
            return true;
        } catch (IOException ex) {
            Logger.getLogger(MediaFile.class.getName()).log(Level.WARNING, "Cannot read " + fileNameWithExt, ex);
            return false;
        }
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 23 * hash + Objects.hashCode(this.name);
        hash = 23 * hash + Objects.hashCode(this.pathStorage);
        hash = 23 * hash + Objects.hashCode(this.videoSupported);
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final MediaFile other = (MediaFile) obj;
        if (!Objects.equals(this.name, other.name)) {
            return false;
        }
        if (!Objects.equals(this.pathStorage, other.pathStorage)) {
            return false;
        }
        if (this.videoSupported != other.videoSupported) {
            return false;
        }
        return true;
    }

    public MediaTypes getMediaType() {
        return mediaType;
    }

    public void setMediaType(MediaTypes mediaType) {
        this.mediaType = mediaType;
    }

    public Path getPathStorage() {
        return Path.of(pathStorage);
    }

    public void setPathStorage(Path pathStorage) {
        this.pathStorage = pathStorage.toString();
        this.sortKey = null;
    }

    /**
     * Sort key of the filename, computed by the comparator that sorts the
     * lighttable. Kept here: the lists sort all items again on every change of
     * an item, a lookup per comparison is too slow for large folders.
     */
    public Object getSortKey() {
        return sortKey;
    }

    public void setSortKey(Object sortKey) {
        this.sortKey = sortKey;
    }

    public VideoTypes getVideoSupported() {
        return videoSupported;
    }

    /**
     * @return kind and number of frames (animation, pages), SINGLE until the
     * thumbnail is loaded
     */
    public org.photoslide.datamodel.multiframe.FrameInfo getFrameInfo() {
        org.photoslide.datamodel.multiframe.FrameInfo fi = frameInfo;
        return fi == null ? org.photoslide.datamodel.multiframe.FrameInfo.SINGLE : fi;
    }

    public void setFrameInfo(org.photoslide.datamodel.multiframe.FrameInfo frameInfo) {
        this.frameInfo = frameInfo == null ? org.photoslide.datamodel.multiframe.FrameInfo.SINGLE : frameInfo;
    }

    /**
     * @return the frame/page (0..) of an animation or multipage file that
     * the editor edits and the export writes; 0 for other files
     */
    public int getSelectedFrame() {
        return selectedFrame;
    }

    public void setSelectedFrame(int frame) {
        this.selectedFrame = Math.max(0, frame);
    }

    /** @return the frame/page the thumbnail shows */
    public int getThumbnailFrame() {
        return thumbnailFrame;
    }

    public void setThumbnailFrame(int frame) {
        this.thumbnailFrame = frame;
    }

    public void setVideoSupported(VideoTypes videoSupported) {
        this.videoSupported = videoSupported;
    }

    public SimpleDoubleProperty getRotationAngleProperty() {
        return rotationAngle;
    }

    public void setRotationAngle(double rotation) {
        this.rotationAngle.set(rotation);
    }

    public SimpleIntegerProperty getRatingProperty() {
        return rating;
    }

    public void setRating(int rating) {
        this.rating.set(rating);
    }

    public Rectangle2D getCropView() {
        return cropView;
    }

    public void setCropView(Rectangle2D cropView) {
        this.cropView = cropView;
    }

    /** Flip and straighten of the image (never null). */
    public Geometry getGeometry() {
        return geometry;
    }

    public void setGeometry(Geometry geometry) {
        this.geometry = geometry == null ? Geometry.NONE : geometry;
    }

    public Point2D getOrignalImageSize() {
        return orignalImageSize;
    }

    public void setOrignalImageSize(Point2D orignalImageSize) {
        this.orignalImageSize = orignalImageSize;
    }

    public SimpleStringProperty titleProperty() {
        return title;
    }

    public SimpleStringProperty creatorProperty() {
        return creator;
    }

    public SimpleStringProperty copyrightProperty() {
        return copyright;
    }

    /** Sets the author (any thread). */
    public void setCreator(String value) {
        if (Platform.isFxApplicationThread()) {
            creator.set(value);
        } else {
            Platform.runLater(() -> creator.set(value));
        }
    }

    /** Sets the copyright notice (any thread). */
    public void setCopyright(String value) {
        if (Platform.isFxApplicationThread()) {
            copyright.set(value);
        } else {
            Platform.runLater(() -> copyright.set(value));
        }
    }

    /**
     * Sets the values read from the cache. The media file is not shown yet, so
     * they are set directly: the setters would post one runLater each, for
     * every file of a folder.
     */
    void restoreFromCache(boolean bookmarked, boolean deleted, String place, String faces,
            String title, String keywords, String camera, String comments) {
        this.loading.set(true);
        this.loadingError.set(false);
        this.bookmarked.set(bookmarked);
        this.deleted.set(deleted);
        this.place.set(place);
        this.faces.set(faces);
        this.title.set(title);
        this.keywords.set(keywords);
        this.camera.set(camera);
        this.comments.set(comments);
    }

    private transient volatile Object sortKey;

    public void setTitle(String title) {
        if (Platform.isFxApplicationThread()) {
            this.title.set(title);
        } else {
            Platform.runLater(() -> {
                this.title.set(title);
            });
        }
    }

    public SimpleStringProperty cameraProperty() {
        return camera;
    }

    public void setCamera(String camera) {
        if (Platform.isFxApplicationThread()) {
            this.camera.set(camera);
        } else {
            Platform.runLater(() -> {
                this.camera.set(camera);
            });
        }
    }

    public SimpleBooleanProperty deletedProperty() {
        return deleted;
    }

    public boolean isDeleted() {
        return deleted.get();
    }

    public void setDeleted(boolean deleted) {
        if (Platform.isFxApplicationThread()) {
            this.deleted.set(deleted);
        } else {
            Platform.runLater(() -> {
                this.deleted.set(deleted);
            });
        }
    }

    public LocalDateTime getRecordTime() {
        return recordTime;
    }

    public void setRecordTime(LocalDateTime recordTime) {
        this.recordTime = recordTime;
    }

    public SimpleBooleanProperty selectedProperty() {
        return selected;
    }

    public boolean isSelected() {
        return selected.get();
    }

    public void setSelected(boolean selected) {
        this.selected.set(selected);
    }

    public FileTime getCreationTime() throws IOException {
        if (creationTime == null) {
            readFileTimes();
        }
        return creationTime;
    }

    /**
     * Reads creation and modification time with one access: on a network share
     * each access takes milliseconds, the cache of a folder needs both times.
     */
    private void readFileTimes() throws IOException {
        BasicFileAttributes attr = Files.readAttributes(Path.of(pathStorage), BasicFileAttributes.class);
        creationTime = attr.creationTime();
        lastModifyTime = attr.lastModifiedTime();
    }

    /** Sets creation and modification time from attributes already read, e.g. by the directory listing. */
    public void setFileTimes(BasicFileAttributes attr) {
        creationTime = attr.creationTime();
        lastModifyTime = attr.lastModifiedTime();
    }

    public void setCreationTime(FileTime creationTime) {
        this.creationTime = creationTime;
    }

    public FileTime getLastModifyTime() throws IOException {
        if (lastModifyTime == null) {
            readFileTimes();
        }
        return lastModifyTime;
    }

    public void setLastModifyTime(FileTime lastModifyTime) {
        this.lastModifyTime = lastModifyTime;
    }

    /**
     * @return the XMP sidecar that holds the edits ({@code <name>.xmp})
     */
    public Path getEditFilePath() {
        return XmpSidecar.sidecarPath(this);
    }

    /**
     * @return the former properties file {@code Ω_<name>.edit}
     */
    public Path getLegacyEditFilePath() {
        String fileNameWithOutExt = pathStorage.toString().substring(0, pathStorage.toString().lastIndexOf("."));
        String fileNameWithExt = fileNameWithOutExt + ".edit";
        Path source = new File(fileNameWithExt).toPath();
        return source.resolveSibling("Ω_" + source.toFile().getName());
    }

    public String getStackName() {
        if (stackName.get() == null) {
            return "";
        } else {
            return stackName.get();
        }
    }

    public void setStackName(String name) {
        this.stackName.set(name);
    }

    public int getStackPos() {
        return stackPos.get();
    }

    public void setStackPos(int pos) {
        this.stackPos.set(pos);
    }

    public boolean isStacked() {
        return stacked.get();
    }

    public void setStacked(boolean stValue) {
        this.stacked.set(stValue);
    }

    public boolean isSubViewSelected() {
        return subViewSelected;
    }

    public void setSubViewSelected(boolean subViewSelected) {
        this.subViewSelected = subViewSelected;
    }

    public void setKeywords(String keywords) {
        if (Platform.isFxApplicationThread()) {
            this.keywords.set(keywords);
        } else {
            Platform.runLater(() -> {
                this.keywords.set(keywords);
            });
        }
    }

    public String getKeywords() {
        return this.keywords.get();
    }

    public SimpleStringProperty keywordsProperty() {
        return keywords;
    }

    public ObservableList<ImageFilter> getFilterList() {
        return filterList;
    }

    public void addImageFilter(ImageFilter ifm) {
        filterList.add(ifm);
        System.out.println("size filter:" + filterList.size());
        ifm.setPosition(filterList.indexOf(ifm));
    }

    public void removeImageFilter(ImageFilter ifm) {
        filterList.remove(ifm);
    }

    public ObservableList<ImageFilter> getFilterListWithoutImageData() {
        ObservableList<ImageFilter> newFilterList = FXCollections.observableArrayList();
        filterList.forEach(imageFilter -> {
            try {
                Object o = imageFilter.clone();
                newFilterList.add((ImageFilter) o);
            } catch (CloneNotSupportedException ex) {
                Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, null, ex);
            }
        });
        return newFilterList;
    }

    public ImageFilter getFilterForName(String s) {
        ImageFilter retVal = null;
        for (ImageFilter imageFilter : filterList) {
            if (imageFilter.getName().equalsIgnoreCase(s)) {
                retVal = imageFilter;
                break;
            }
        }
        return retVal;
    }

    public void setFilterList(ObservableList<ImageFilter> filterList) {
        this.filterList = filterList;
    }

    public Image getClonedImage(Image img) {
        if (img == null) {
            return null;
        }
        image = img;
        PixelReader pixelReader = image.getPixelReader();
        int height = (int) image.getHeight();
        int width = (int) image.getWidth();
        try {
            // the WritableImage copies the pixels itself
            Image filteredImage = new WritableImage(pixelReader, width, height);
            return filteredImage;
        } catch (Exception e) {
            return null;
        }
    }

    public Image getUnModifiyAbleImage() {
        return unModifiyAbleImage;
    }

    public void setUnModifiyAbleImage(Image unModifiyAbleImage) {
        this.unModifiyAbleImage = unModifiyAbleImage;
    }

    public SimpleStringProperty placeProperty() {
        return place;
    }

    public SimpleStringProperty facesProperty() {
        return faces;
    }

    public SimpleStringProperty commentsProperty() {
        return comments;
    }

    public String getGpsPosition() {
        String latRef, lonRef;
        if (gpsPosition == null) {
            return "";
        }
        DegreeCoordinate fromDegreesLat = Coordinate.fromDegrees(gpsPosition.latitude);
        DegreeCoordinate fromDegreesLon = Coordinate.fromDegrees(gpsPosition.longitude);
        if (gpsPosition.latitude < 0) {
            latRef = "S";
        } else {
            latRef = "N";
        }
        if (gpsPosition.longitude < 0) {
            lonRef = "W";
        } else {
            lonRef = "E";
        }
        DMSCoordinate toDMSCoordinateLat = fromDegreesLat.toDMSCoordinate();
        DMSCoordinate toDMSCoordinateLon = fromDegreesLon.toDMSCoordinate();
        String ret = toDMSCoordinateLat.wholeDegrees + "°" + toDMSCoordinateLat.minutes + "'" + toDMSCoordinateLat.seconds + "''" + latRef;
        ret = ret + ";" + toDMSCoordinateLon.wholeDegrees + "°" + toDMSCoordinateLon.minutes + "'" + toDMSCoordinateLon.seconds + "''" + lonRef;
        return ret;
    }

    public boolean hasGpsPosition() {
        return gpsPosition != null;
    }

    public double getGpsLatPosAsDouble() {
        return gpsPosition.latitude;

    }

    public double getGpsLonPosAsDouble() {
        return gpsPosition.longitude;

    }

    public double parseGPSString(String source) {
        if (source == null || source.equalsIgnoreCase(";")) {
            return -1;
        }
        String degree = source.substring(0, source.indexOf("°"));
        String minutes = source.substring(source.indexOf("°") + 1, source.indexOf("'"));
        String seconds = source.substring(source.indexOf("'") + 1, source.indexOf("\""));
        if (seconds.contains(",")) {
            seconds = seconds.replace(",", ".");
        }
        if (minutes.contains(",")) {
            minutes = minutes.replace(",", ".");
        }
        double d = Double.parseDouble(degree);
        double m = Double.parseDouble(minutes);
        double s = Double.parseDouble(seconds);
        double dd = Math.signum(d) * (Math.abs(d) + (m / 60.0) + (s / 3600.0));
        DMSCoordinate dms = new DMSCoordinate(d, m, s);
        return dms.toDegreeCoordinate().decimalDegrees;
    }

    public int[] getGpsLatPosAsRational() {
        int[] rat1 = new int[6];
        DegreeCoordinate fromDegreesLat = Coordinate.fromDegrees(gpsPosition.latitude);
        DMSCoordinate toDMSCoordinate = fromDegreesLat.toDMSCoordinate();
        double d = toDMSCoordinate.wholeDegrees;
        double m = toDMSCoordinate.minutes;
        double s = toDMSCoordinate.seconds;
        rat1[0] = (int) d;
        rat1[1] = 1;
        rat1[2] = (int) m;
        rat1[3] = 1;
        rat1[4] = (int) s;
        rat1[5] = 100;
        return rat1;
    }

    public String getGpsLatPosRef() {
        String latRef;
        if (gpsPosition.latitude < 0) {
            latRef = "S";
        } else {
            latRef = "N";
        }
        return latRef;
    }

    public int[] getGpsLonPosAsRational() {
        int[] rat1 = new int[6];
        DegreeCoordinate fromDegrees = Coordinate.fromDegrees(gpsPosition.longitude);
        DMSCoordinate toDMSCoordinate = fromDegrees.toDMSCoordinate();
        double d = toDMSCoordinate.wholeDegrees;
        double m = toDMSCoordinate.minutes;
        double s = toDMSCoordinate.seconds;
        rat1[0] = (int) d;
        rat1[1] = 1;
        rat1[2] = (int) m;
        rat1[3] = 1;
        rat1[4] = (int) s;
        rat1[5] = 100;
        return rat1;
    }

    public int[] getGpsHeightAsRational() {
        int[] rat1 = new int[2];
        rat1[0] = (int) gpsHeight * 10000;
        rat1[1] = 10000;
        return rat1;
    }

    public String getGpsLonPosRef() {
        String lonRef;
        if (gpsPosition.latitude < 0) {
            lonRef = "W";
        } else {
            lonRef = "E";
        }
        return lonRef;
    }

    public void setGpsPositionFromDMS(String gpsPosition) {
        if (gpsPosition.length() < 2) {
            return;
        }
        StringTokenizer token = new StringTokenizer(gpsPosition, ";");
        double lat = parseGPSString(token.nextToken());
        double lon = parseGPSString(token.nextToken());
        this.gpsPosition = new Point(lat, lon);
    }

    public void setGpsPositionFromDegree(String gpsPosition) {
        StringTokenizer token = new StringTokenizer(gpsPosition, ";");
        double lat = Double.parseDouble(token.nextToken());
        double lon = Double.parseDouble(token.nextToken());
        this.gpsPosition = new Point(lat, lon);
    }

    public LocalDateTime getGpsDateTime() {
        return gpsDateTime;
    }

    public void setGpsDateTime(String dateTimeStr) {
        LocalDateTime parse = null;
        if (dateTimeStr.contains(":") == false) {
            return;
        }
        if (dateTimeStr.contains(".") == false) {
            return;
        }
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd'T'HH:mm:ss','SS");
        try {
            parse = LocalDateTime.parse(dateTimeStr, formatter);
        } catch (DateTimeParseException e) {
            try {
                formatter = DateTimeFormatter.ofPattern("yyyy.MM.dd'T'HH:mm:ss");
                parse = LocalDateTime.parse(dateTimeStr, formatter);
            } catch (DateTimeParseException e2) {
                Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot parse date/time: " + dateTimeStr, e);
            }
        }
        this.gpsDateTime = parse;
    }

    public void setGpsDateTime(LocalDateTime dateTime) {
        this.gpsDateTime = dateTime;
    }

    public double getGpsHeight() {
        return gpsHeight;
    }

    public void setGpsHeight(double gpsHeight) {
        if (gpsHeight != -1) {
            this.gpsHeight = gpsHeight;
        }
    }

    public boolean isLoading() {
        return loading.get();
    }

    public void setLoading(boolean value) {
        if (Platform.isFxApplicationThread()) {
            this.loading.set(value);
        } else {
            Platform.runLater(() -> {
                this.loading.set(value);
            });
        }
    }

    public boolean getLoadingError() {
        return loadingError.get();
    }

    public void setLoadingError(boolean loadingError) {
        if (Platform.isFxApplicationThread()) {
            this.loadingError.set(loadingError);
        } else {
            Platform.runLater(() -> {
                this.loadingError.set(loadingError);
            });
        }
    }

    public boolean isBookmarked() {
        return bookmarked.get();
    }

    public void setBookmarked(boolean bookmarked) {
        if (Platform.isFxApplicationThread()) {
            this.bookmarked.set(bookmarked);
        } else {
            Platform.runLater(() -> {
                this.bookmarked.set(bookmarked);
            });
        }
    }

    public SimpleBooleanProperty loadingProperty() {
        return loading;
    }

    public SimpleBooleanProperty bookmarkedProperty() {
        return bookmarked;
    }

    public SimpleStringProperty getPlace() {
        return place;
    }

    public void setPlace(String place) {
        if (Platform.isFxApplicationThread()) {
            this.place.set(place);
        } else {
            Platform.runLater(() -> {
                this.place.set(place);
            });
        }
    }

    public SimpleStringProperty getFaces() {
        return faces;
    }

    public void setFaces(String faces) {
        if (Platform.isFxApplicationThread()) {
            this.faces.set(faces);
        } else {
            Platform.runLater(() -> {
                this.faces.set(faces);
            });
        }
    }

    /** The faces found or named in this photo (immutable, never null). */
    public java.util.List<FaceRegion> getFaceRegions() {
        return faceRegions;
    }

    /**
     * Sets the faces and the searchable names in {@link #facesProperty()}
     * ("; " separated, each confirmed name once; suggestions are not
     * searchable). Sets the property directly like the sidecar reader, so the
     * search index sees it right away.
     */
    public void setFaceRegions(java.util.List<FaceRegion> regions) {
        faceRegions = regions == null ? java.util.List.of() : java.util.List.copyOf(regions);
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        for (FaceRegion r : faceRegions) {
            if (r.confirmed() && !r.isUnknown()) {
                names.add(r.name());
            }
        }
        faces.set(names.isEmpty() ? null : String.join("; ", names));
    }

    /** true = the face detection already ran on this photo (also if it found nothing). */
    public boolean isFacesScanned() {
        return facesScanned;
    }

    public void setFacesScanned(boolean facesScanned) {
        this.facesScanned = facesScanned;
    }

    public SimpleStringProperty getTitle() {
        return title;
    }

    public SimpleStringProperty getCamera() {
        return camera;
    }

    public SimpleStringProperty getComments() {
        return comments;
    }

    public void setComments(String comments) {
        if (Platform.isFxApplicationThread()) {
            this.comments.set(comments);
        } else {
            Platform.runLater(() -> {
                this.comments.set(comments);
            });
        }
    }

    /**
     * Removes all edits: the XMP sidecar (and a former .edit file) is
     * deleted and everything stored there is reset. The stack the file
     * belongs to is not an edit and stays (else the other photos of the stack
     * would stay hidden behind a stack that no longer has a first photo); it
     * is written into a new sidecar.
     */
    public void removeAllEdits() {
        deleteEditFiles();
        if (resetAllEdits()) {
            saveEdits();
        }
    }

    /**
     * File part of {@link #removeAllEdits()}: deletes the sidecars. May
     * block (network share): not on the FX thread.
     */
    public void deleteEditFiles() {
        try {
            XmpSidecar.delete(this);
            Files.deleteIfExists(getLegacyEditFilePath());
        } catch (IOException ex) {
            Logger.getLogger(MediaFile.class.getName()).log(Level.SEVERE, "Cannot remove edits of " + name, ex);
        }
        editsChanged();
    }

    /**
     * In-memory part of {@link #removeAllEdits()} (FX thread): resets the
     * edits, the stack is kept.
     *
     * @return true if the file is stacked: the stack must be saved again
     * ({@link #saveEdits()}, not on the FX thread)
     */
    public boolean resetAllEdits() {
        boolean wasStacked = stacked.get();
        String oldStackName = stackName.get();
        int oldStackPos = stackPos.get();
        resetEdits();
        faces.set("");
        if (wasStacked) {
            stacked.set(true);
            stackName.set(oldStackName);
            stackPos.set(oldStackPos);
        }
        return wasStacked;
    }

    /**
     * checks if the mediafile is a raw image format e.g. NEF, CR2, X3F, ...
     *
     * @return true if file is a raw file
     */
    public boolean isRawImage() {
        if (mediaType == MediaTypes.IMAGE) {
            String ext = name.substring(name.lastIndexOf("."));
            if (ext.toLowerCase().contains("jpg")) {
                return false;
            }
            if (ext.toLowerCase().contains("jpeg")) {
                return false;
            }
            if (ext.toLowerCase().contains("png")) {
                return false;
            }
            if (ext.toLowerCase().contains("tif")) {
                return false;
            }
            if (ext.toLowerCase().contains("tiff")) {
                return false;
            }
        }
        return true;
    }

    /**
     * checks if the mediafile is a HEIF image (HEIC, HEIF, HIF, AVIF incl.
     * their sequence endings)
     *
     * @return true if file is a HEIF/AVIF file
     */
    public boolean isHEIFImage() {
        return mediaType == MediaTypes.IMAGE && org.photoslide.datamodel.multiframe.FrameSource.isHeif(name);
    }

    public boolean isVideoFile() {
        if (mediaType == MediaTypes.VIDEO) {
            return true;
        } else {
            return false;
        }
    }


    /** Class of a tool by its stored name (see ToolRegistry). */
    private static Class<? extends ImageFilter> filterClass(String name) throws ClassNotFoundException {
        ToolRegistry.Tool tool = ToolRegistry.find(name);
        if (tool == null) {
            throw new ClassNotFoundException("Unknown filter " + name);
        }
        return tool.type();
    }
}
