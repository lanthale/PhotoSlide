package org.photoslide.movie;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The pictures or the sound of a video, as they are needed for the movie:
 * upright, in its size on black, with its rate and in its colours (HDR is
 * converted), the sound as 48 kHz stereo. One object reads one of the two.
 */
public final class MovieSource implements AutoCloseable {

    /** the two parts of a video */
    private final int type;
    private final int width;
    private final int height;
    private final int fps;
    private final int turned;
    private final Arena arena = Arena.ofShared();
    private MemorySegment format;
    private int stream;
    private MemorySegment streamInfo;
    private MemorySegment decoder;
    private MemorySegment packet;
    private MemorySegment decoded;
    /** the frame returned last */
    private MemorySegment frame;
    private MemorySegment coming;
    private MemorySegment graph;
    private MemorySegment source;
    private MemorySegment sink;
    private boolean allRead;
    private boolean atEnd;
    // the sound that was read, but not returned yet
    private short[] rest = new short[0];
    private int restFrom;

    private MovieSource(int type, int width, int height, int fps, int turned) {
        this.type = type;
        this.width = width;
        this.height = height;
        this.fps = fps;
        this.turned = turned;
    }

    /** @param turned degrees the user turned the video clockwise */
    public static MovieSource pictures(Path file, int width, int height, int fps, int turned) throws IOException {
        MovieSource s = new MovieSource(FF.VIDEO, width, height, fps, turned);
        if (!s.open(file)) {
            throw new IOException("No video in " + file.getFileName());
        }
        return s;
    }

    /** Null if the video has no sound. */
    public static MovieSource sound(Path file) throws IOException {
        MovieSource s = new MovieSource(FF.AUDIO, 0, 0, 0, 0);
        return s.open(file) ? s : null;
    }

    private boolean open(Path file) throws IOException {
        try {
            MemorySegment pp = arena.allocate(ValueLayout.ADDRESS);
            FF.check("Cannot open " + file.getFileName(), FF.avformat_open_input, pp, arena.allocateFrom(file.toString()), FF.NULL, FF.NULL);
            format = FF.getPointer(pp, 0, FF.Format.SIZE);
            FF.check("Cannot read " + file.getFileName(), FF.avformat_find_stream_info, format, FF.NULL);
            stream = FF.call(FF.av_find_best_stream, format, type, -1, -1, FF.NULL, 0);
            if (stream < 0) {
                close();
                return false;
            }
            streamInfo = FF.getPointer(FF.getPointer(format, FF.Format.STREAMS, 8L * (stream + 1)), 8L * stream, FF.Stream.SIZE);
            MemorySegment par = FF.getPointer(streamInfo, FF.Stream.CODECPAR, FF.Parameters.SIZE);
            MemorySegment codec = FF.pointer("Unknown format: " + file.getFileName(), 8, FF.avcodec_find_decoder, FF.getInt(par, FF.Parameters.CODEC_ID));
            decoder = FF.pointer("No memory", FF.Codec.SIZE, FF.avcodec_alloc_context3, codec);
            FF.check("Decoder", FF.avcodec_parameters_to_context, decoder, par);
            MemorySegment.copy(streamInfo, FF.Stream.TIME_BASE, decoder, FF.Codec.PKT_TIMEBASE, 8);
            FF.setInt(decoder, FF.Codec.THREAD_COUNT, 0);
            FF.check("Decoder", FF.avcodec_open2, decoder, codec, FF.NULL);
            packet = FF.pointer("No memory", FF.Packet.SIZE, FF.av_packet_alloc);
            decoded = FF.pointer("No memory", FF.Frame.SIZE, FF.av_frame_alloc);
            frame = FF.pointer("No memory", FF.Frame.SIZE, FF.av_frame_alloc);
            coming = FF.pointer("No memory", FF.Frame.SIZE, FF.av_frame_alloc);
            return true;
        } catch (IOException | RuntimeException | Error ex) {
            close();
            throw ex;
        }
    }

    // ---------------------------------------------------------------- reading

    /** The next frame, valid until the next call; null at the end. */
    MemorySegment next() throws IOException {
        while (!atEnd) {
            if (graph != null) {
                // into the other frame: at the end the last picture is still there
                int r = FF.call(FF.av_buffersink_get_frame, sink, coming);
                if (r >= 0) {
                    FF.run(FF.av_frame_unref, frame);
                    MemorySegment f = frame;
                    frame = coming;
                    coming = f;
                    return frame;
                }
                if (r == FF.EOF) {
                    atEnd = true;
                    return null;
                }
                if (r != FF.EAGAIN) {
                    throw new IOException("Cannot convert the video: " + FF.error(r));
                }
            }
            feed();
        }
        return null;
    }

    /** Decodes one more frame and gives it to the filters. */
    private void feed() throws IOException {
        while (true) {
            int r = FF.call(FF.avcodec_receive_frame, decoder, decoded);
            if (r >= 0) {
                FF.setLong(decoded, FF.Frame.PTS, FF.getLong(decoded, FF.Frame.BEST_EFFORT_TIMESTAMP));
                prepare();
                FF.check("Cannot convert the video", FF.av_buffersrc_add_frame_flags, source, decoded, 0);
                return;
            }
            if (r == FF.EOF || (allRead && r != FF.EAGAIN)) {
                if (graph == null) {
                    atEnd = true;                         // not a single frame
                } else {
                    FF.check("Cannot convert the video", FF.av_buffersrc_add_frame_flags, source, FF.NULL, 0);
                }
                return;
            }
            // EAGAIN: more data; a damaged part of the file is left out
            readPacket();
        }
    }

    private void readPacket() {
        while (true) {
            if (FF.call(FF.av_read_frame, format, packet) < 0) {
                allRead = true;
                FF.call(FF.avcodec_send_packet, decoder, FF.NULL);
                return;
            }
            boolean mine = FF.getInt(packet, FF.Packet.STREAM_INDEX) == stream;
            if (mine) {
                FF.call(FF.avcodec_send_packet, decoder, packet);
            }
            FF.run(FF.av_packet_unref, packet);
            if (mine) {
                return;
            }
        }
    }

    /** Fixes what a frame does not tell and builds the filters from the first one. */
    private void prepare() throws IOException {
        if (type == FF.VIDEO) {
            if (FF.getInt(decoded, FF.Frame.COLORSPACE) == FF.COLOR_UNSPECIFIED) {
                FF.setInt(decoded, FF.Frame.COLORSPACE,
                        FF.getInt(decoded, FF.Frame.HEIGHT) >= 720 ? FF.COLOR_BT709 : FF.COLOR_SMPTE170M);
            }
        } else if (FF.getInt(decoded, FF.Frame.CH_LAYOUT) == 0) {
            // only the number of the channels is known
            FF.run(FF.av_channel_layout_default, decoded.asSlice(FF.Frame.CH_LAYOUT), FF.getInt(decoded, FF.Frame.CH_LAYOUT + 4));
        }
        if (graph != null) {
            return;
        }
        String timeBase = FF.getInt(streamInfo, FF.Stream.TIME_BASE) + "/" + FF.getInt(streamInfo, FF.Stream.TIME_BASE + 4);
        long begin = FF.getLong(format, FF.Format.START_TIME);
        // pictures and sound start together, at the start of the file
        String start = String.format(Locale.ROOT, "PTS-(%.6f)/TB", begin == FF.NO_PTS ? 0 : begin / 1e6);
        String filters = type == FF.VIDEO ? videoFilters(timeBase, start) : audioFilters(timeBase, start);
        graph = FF.pointer("No memory", 8, FF.avfilter_graph_alloc);
        MemorySegment in = arena.allocate(ValueLayout.ADDRESS);
        MemorySegment out = arena.allocate(ValueLayout.ADDRESS);
        FF.check("Filter " + filters, FF.avfilter_graph_parse2, graph, arena.allocateFrom(filters), in, out);
        FF.check("Filter " + filters, FF.avfilter_graph_config, graph, FF.NULL);
        String prefix = type == FF.VIDEO ? "" : "a";
        source = FF.pointer("Filter", 8, FF.avfilter_graph_get_filter, graph, arena.allocateFrom(prefix + "buffer@in"));
        sink = FF.pointer("Filter", 8, FF.avfilter_graph_get_filter, graph, arena.allocateFrom(prefix + "buffersink@out"));
    }

    private String videoFilters(String timeBase, String start) {
        int sarNum = FF.getInt(decoded, FF.Frame.SAMPLE_ASPECT_RATIO);
        int sarDen = FF.getInt(decoded, FF.Frame.SAMPLE_ASPECT_RATIO + 4);
        boolean square = sarNum <= 0 || sarDen <= 0 || sarNum == sarDen;
        StringBuilder f = new StringBuilder(String.format(Locale.ROOT,
                "buffer@in=width=%d:height=%d:pix_fmt=%d:time_base=%s:sar=%s:colorspace=%d:range=%d,setpts=%s,fps=%d:start_time=0",
                FF.getInt(decoded, FF.Frame.WIDTH), FF.getInt(decoded, FF.Frame.HEIGHT), FF.getInt(decoded, FF.Frame.FORMAT),
                timeBase, square ? "1/1" : sarNum + "/" + sarDen,
                FF.getInt(decoded, FF.Frame.COLORSPACE), FF.getInt(decoded, FF.Frame.COLOR_RANGE), start, fps));
        if (!square) {
            f.append(",scale=trunc(iw*sar/2)*2:ih,setsar=1");
        }
        switch (Math.floorMod(Math.round(rotation() / 90) * 90 + turned, 360)) {
            case 90 -> f.append(",transpose=clock");
            case 180 -> f.append(",hflip,vflip");
            case 270 -> f.append(",transpose=cclock");
            default -> {
            }
        }
        int trc = FF.getInt(decoded, FF.Frame.COLOR_TRC);
        boolean hdr = trc == FF.TRC_PQ || trc == FF.TRC_HLG;
        f.append(String.format(Locale.ROOT, ",scale=%d:%d:force_original_aspect_ratio=decrease:force_divisible_by=2:flags=bicubic", width, height));
        if (hdr) {
            f.append(",zscale=t=linear:npl=203,format=gbrpf32le,zscale=p=bt709,tonemap=mobius:desat=0,zscale=t=bt709:m=bt709:r=limited");
        } else {
            f.append(":out_color_matrix=bt709:out_range=limited");
        }
        f.append(String.format(Locale.ROOT, ",format=yuv420p,pad=%d:%d:(ow-iw)/2:(oh-ih)/2:black,setsar=1,sidedata=delete,"
                + "setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709:range=limited,buffersink@out", width, height));
        return f.toString();
    }

    /** How far the picture must be turned clockwise, as the camera noted it. */
    private double rotation() {
        MemorySegment par = FF.getPointer(streamInfo, FF.Stream.CODECPAR, FF.Parameters.SIZE);
        MemorySegment data = (MemorySegment) FF.run(FF.av_packet_side_data_get, par.get(ValueLayout.ADDRESS, FF.Parameters.CODED_SIDE_DATA),
                FF.getInt(par, FF.Parameters.NB_CODED_SIDE_DATA), FF.SIDE_DATA_DISPLAYMATRIX);
        if (data.address() == 0) {
            return 0;
        }
        double counterClockwise = (double) FF.run(FF.av_display_rotation_get, data.reinterpret(8).get(ValueLayout.ADDRESS, 0));
        return Double.isNaN(counterClockwise) ? 0 : -counterClockwise;
    }

    private String audioFilters(String timeBase, String start) throws IOException {
        MemorySegment name = arena.allocate(128);
        FF.check("Sound", FF.av_channel_layout_describe, decoded.asSlice(FF.Frame.CH_LAYOUT), name, 128L);
        String format = FF.pointer("Sound", 64, FF.av_get_sample_fmt_name, FF.getInt(decoded, FF.Frame.FORMAT)).getString(0);
        return String.format(Locale.ROOT, "abuffer@in=time_base=%s:sample_rate=%d:sample_fmt=%s:channel_layout='%s',asetpts=%s,"
                + "aresample=%d:async=1:first_pts=0,aformat=sample_fmts=s16:channel_layouts=stereo,abuffersink@out",
                timeBase, FF.getInt(decoded, FF.Frame.SAMPLE_RATE), format, name.getString(0), start, MovieWriter.SAMPLE_RATE);
    }

    // ---------------------------------------------------------------- for the movie

    /** Writes the next picture; false at the end of the video. */
    public boolean copyPicture(MovieWriter target) throws IOException {
        MemorySegment f = next();
        if (f == null) {
            return false;
        }
        target.writeFrame(f);
        return true;
    }

    /** The planes of the next picture one after the other, null at the end. */
    public byte[] nextPicture() throws IOException {
        return next() == null ? null : lastPicture();
    }

    /** The planes of the picture read last, also at the end. */
    public byte[] lastPicture() {
        byte[] yuv = new byte[width * height * 3 / 2];
        int to = 0;
        for (int p = 0; p < 3; p++) {
            int w = p == 0 ? width : width / 2;
            int h = p == 0 ? height : height / 2;
            int stride = FF.stride(frame, p);
            MemorySegment plane = FF.plane(frame, p, (long) stride * h);
            for (int y = 0; y < h; y++) {
                MemorySegment.copy(plane, ValueLayout.JAVA_BYTE, (long) y * stride, yuv, to, w);
                to += w;
            }
        }
        return yuv;
    }

    /** Fills the array with the next sound, with silence after its end. */
    public void nextSound(short[] stereo) throws IOException {
        int done = 0;
        while (done < stereo.length) {
            if (restFrom == rest.length) {
                MemorySegment f = next();
                if (f == null) {
                    java.util.Arrays.fill(stereo, done, stereo.length, (short) 0);
                    return;
                }
                rest = new short[FF.getInt(f, FF.Frame.NB_SAMPLES) * 2];
                MemorySegment.copy(FF.plane(f, 0, rest.length * 2L), ValueLayout.JAVA_SHORT, 0, rest, 0, rest.length);
                restFrom = 0;
            }
            int n = Math.min(stereo.length - done, rest.length - restFrom);
            System.arraycopy(rest, restFrom, stereo, done, n);
            restFrom += n;
            done += n;
        }
    }

    @Override
    public void close() {
        if (!arena.scope().isAlive()) {
            return;
        }
        FF.free(FF.avfilter_graph_free, graph);
        FF.free(FF.av_frame_free, frame);
        FF.free(FF.av_frame_free, coming);
        FF.free(FF.av_frame_free, decoded);
        FF.free(FF.av_packet_free, packet);
        FF.free(FF.avcodec_free_context, decoder);
        FF.free(FF.avformat_close_input, format);
        arena.close();
    }
}
