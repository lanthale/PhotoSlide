package org.photoslide.movie;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import org.photoslide.Utility;

/**
 * The part of FFmpeg 8 (libavformat 62, libavcodec 62, libavutil 60,
 * libavfilter 11) the movies need, called with the Java FFM API.
 *
 * The offsets of the struct fields were computed by a C compiler from the
 * headers of FFmpeg 8.1.2. They contain only types of the same size on all
 * 64 bit systems and are part of FFmpeg's ABI: they stay the same as long as
 * the major versions do (checked when the libraries are loaded).
 */
final class FF {

    /** the folder of the unpacked libraries; changes with the version in the pom.xml */
    private static final String FOLDER = "ffmpeg-8.1.2";
    private static final int AVCODEC_MAJOR = 62;

    // enums and macros
    static final int VIDEO = 0;
    static final int AUDIO = 1;
    static final int PIX_FMT_YUV420P = 0;
    static final int SAMPLE_FMT_S16 = 1;
    static final int CODEC_FLAG_GLOBAL_HEADER = 1 << 22;
    static final int SIDE_DATA_DISPLAYMATRIX = 5;
    static final int COLOR_BT709 = 1;
    static final int COLOR_UNSPECIFIED = 2;
    static final int COLOR_SMPTE170M = 6;
    static final int TRC_PQ = 16;
    static final int TRC_HLG = 18;
    static final int RANGE_TV = 1;
    static final long NO_PTS = Long.MIN_VALUE;
    static final int EOF = -541478725;
    static final int EAGAIN = isMac() ? -35 : -11;
    static final int AVIO_WRITE = 2;
    private static final int LOG_ERROR = 16;

    /** AVFrame */
    static final class Frame {

        static final long SIZE = 512;
        static final long DATA = 0;
        static final long LINESIZE = 64;
        static final long WIDTH = 104;
        static final long HEIGHT = 108;
        static final long NB_SAMPLES = 112;
        static final long FORMAT = 116;
        static final long PICT_TYPE = 120;
        static final long SAMPLE_ASPECT_RATIO = 124;
        static final long PTS = 136;
        static final long SAMPLE_RATE = 180;
        static final long COLOR_RANGE = 280;
        static final long COLOR_PRIMARIES = 284;
        static final long COLOR_TRC = 288;
        static final long COLORSPACE = 292;
        static final long BEST_EFFORT_TIMESTAMP = 304;
        static final long CH_LAYOUT = 384;
    }

    /** AVCodecContext */
    static final class Codec {

        static final long SIZE = 720;
        static final long CODEC_TAG = 28;
        static final long BIT_RATE = 56;
        static final long FLAGS = 64;
        static final long TIME_BASE = 84;
        static final long PKT_TIMEBASE = 92;
        static final long FRAMERATE = 100;
        static final long WIDTH = 112;
        static final long HEIGHT = 116;
        static final long PIX_FMT = 136;
        static final long COLOR_PRIMARIES = 144;
        static final long COLOR_TRC = 148;
        static final long COLORSPACE = 152;
        static final long COLOR_RANGE = 156;
        static final long GOP_SIZE = 332;
        static final long SAMPLE_RATE = 344;
        static final long SAMPLE_FMT = 348;
        static final long CH_LAYOUT = 352;
        static final long FRAME_SIZE = 376;
        static final long THREAD_COUNT = 656;
    }

    /** AVFormatContext */
    static final class Format {

        static final long SIZE = 128;
        static final long PB = 32;
        static final long STREAMS = 48;
        static final long START_TIME = 96;
    }

    /** AVStream */
    static final class Stream {

        static final long SIZE = 64;
        static final long CODECPAR = 16;
        static final long TIME_BASE = 32;
    }

    /** AVCodecParameters */
    static final class Parameters {

        static final long SIZE = 64;
        static final long CODEC_ID = 4;
        static final long CODED_SIDE_DATA = 32;
        static final long NB_CODED_SIDE_DATA = 40;
    }

    /** AVPacket */
    static final class Packet {

        static final long SIZE = 80;
        static final long STREAM_INDEX = 36;
        static final long DURATION = 64;
    }

    static final MemorySegment NULL = MemorySegment.NULL;

    private static final ValueLayout.OfInt I = ValueLayout.JAVA_INT;
    private static final ValueLayout.OfLong L = ValueLayout.JAVA_LONG;
    private static final MemoryLayout P = ValueLayout.ADDRESS;
    /** AVRational */
    private static final StructLayout R = MemoryLayout.structLayout(I.withName("num"), I.withName("den"));

    private static final SymbolLookup LIBRARY = load();

    // avformat
    static final MethodHandle avformat_alloc_output_context2 = f("avformat_alloc_output_context2", I, P, P, P, P);
    static final MethodHandle avformat_new_stream = f("avformat_new_stream", P, P, P);
    static final MethodHandle avformat_write_header = f("avformat_write_header", I, P, P);
    static final MethodHandle av_interleaved_write_frame = f("av_interleaved_write_frame", I, P, P);
    static final MethodHandle av_write_trailer = f("av_write_trailer", I, P);
    static final MethodHandle avformat_free_context = v("avformat_free_context", P);
    static final MethodHandle avio_open = f("avio_open", I, P, P, I);
    static final MethodHandle avio_closep = f("avio_closep", I, P);
    static final MethodHandle avformat_open_input = f("avformat_open_input", I, P, P, P, P);
    static final MethodHandle avformat_find_stream_info = f("avformat_find_stream_info", I, P, P);
    static final MethodHandle av_find_best_stream = f("av_find_best_stream", I, P, I, I, I, P, I);
    static final MethodHandle av_read_frame = f("av_read_frame", I, P, P);
    static final MethodHandle avformat_close_input = v("avformat_close_input", P);
    // avcodec
    static final MethodHandle avcodec_find_encoder_by_name = f("avcodec_find_encoder_by_name", P, P);
    static final MethodHandle avcodec_find_decoder = f("avcodec_find_decoder", P, I);
    static final MethodHandle avcodec_alloc_context3 = f("avcodec_alloc_context3", P, P);
    static final MethodHandle avcodec_open2 = f("avcodec_open2", I, P, P, P);
    static final MethodHandle avcodec_free_context = v("avcodec_free_context", P);
    static final MethodHandle avcodec_parameters_from_context = f("avcodec_parameters_from_context", I, P, P);
    static final MethodHandle avcodec_parameters_to_context = f("avcodec_parameters_to_context", I, P, P);
    static final MethodHandle avcodec_send_frame = f("avcodec_send_frame", I, P, P);
    static final MethodHandle avcodec_receive_packet = f("avcodec_receive_packet", I, P, P);
    static final MethodHandle avcodec_send_packet = f("avcodec_send_packet", I, P, P);
    static final MethodHandle avcodec_receive_frame = f("avcodec_receive_frame", I, P, P);
    static final MethodHandle av_packet_alloc = f("av_packet_alloc", P);
    static final MethodHandle av_packet_free = v("av_packet_free", P);
    static final MethodHandle av_packet_unref = v("av_packet_unref", P);
    static final MethodHandle av_packet_rescale_ts = v("av_packet_rescale_ts", P, R, R);
    static final MethodHandle av_packet_side_data_get = f("av_packet_side_data_get", P, P, I, I);
    // avutil
    static final MethodHandle av_frame_alloc = f("av_frame_alloc", P);
    static final MethodHandle av_frame_free = v("av_frame_free", P);
    static final MethodHandle av_frame_unref = v("av_frame_unref", P);
    static final MethodHandle av_frame_get_buffer = f("av_frame_get_buffer", I, P, I);
    static final MethodHandle av_frame_make_writable = f("av_frame_make_writable", I, P);
    static final MethodHandle av_dict_set = f("av_dict_set", I, P, P, P, I);
    static final MethodHandle av_dict_free = v("av_dict_free", P);
    static final MethodHandle av_channel_layout_default = v("av_channel_layout_default", P, I);
    static final MethodHandle av_channel_layout_describe = f("av_channel_layout_describe", I, P, P, L);
    static final MethodHandle av_display_rotation_get = f("av_display_rotation_get", ValueLayout.JAVA_DOUBLE, P);
    static final MethodHandle av_get_sample_fmt_name = f("av_get_sample_fmt_name", P, I);
    private static final MethodHandle av_strerror = f("av_strerror", I, I, P, L);
    // avfilter
    static final MethodHandle avfilter_graph_alloc = f("avfilter_graph_alloc", P);
    static final MethodHandle avfilter_graph_parse2 = f("avfilter_graph_parse2", I, P, P, P, P);
    static final MethodHandle avfilter_graph_config = f("avfilter_graph_config", I, P, P);
    static final MethodHandle avfilter_graph_get_filter = f("avfilter_graph_get_filter", P, P, P);
    static final MethodHandle avfilter_graph_free = v("avfilter_graph_free", P);
    static final MethodHandle av_buffersrc_add_frame_flags = f("av_buffersrc_add_frame_flags", I, P, P, I);
    static final MethodHandle av_buffersink_get_frame = f("av_buffersink_get_frame", I, P, P);

    static {
        int major = call(f("avcodec_version", I)) >>> 16;
        if (major != AVCODEC_MAJOR) {
            throw new UnsatisfiedLinkError("FFmpeg with libavcodec " + major + " instead of " + AVCODEC_MAJOR);
        }
        run(v("av_log_set_level", I), LOG_ERROR);
    }

    private FF() {
    }

    // ---------------------------------------------------------------- the libraries

    private static boolean isMac() {
        return os().contains("mac");
    }

    static boolean isWindows() {
        return os().contains("win");
    }

    private static String os() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    }

    /** Unpacks the libraries into the app data folder (once) and loads them, each after those it needs. */
    private static SymbolLookup load() {
        boolean arm = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT).matches("aarch64|arm64");
        String platform = (isMac() ? "macosx" : isWindows() ? "windows" : "linux") + (arm ? "-arm64" : "-x86_64");
        List<String> names = isMac()
                ? List.of("libatomic.1.dylib", "libavutil.60.dylib", "libswresample.6.dylib", "libswscale.9.dylib",
                        "libavcodec.62.dylib", "libavformat.62.dylib", "libavfilter.11.dylib")
                : isWindows()
                        ? List.of("libwinpthread-1.dll", "avutil-60.dll", "swresample-6.dll", "swscale-9.dll",
                                "avcodec-62.dll", "avformat-62.dll", "avfilter-11.dll")
                        : List.of("libdrm.so.2", "libva.so.2", "libva-drm.so.2", "libavutil.so.60", "libswresample.so.6",
                                "libswscale.so.9", "libavcodec.so.62", "libavformat.so.62", "libavfilter.so.11");
        Path dir = Path.of(Utility.getAppData(), "native", FOLDER);
        SymbolLookup all = name -> java.util.Optional.empty();
        try {
            Files.createDirectories(dir);
            for (String name : names) {
                URL source = FF.class.getResource("/org/bytedeco/ffmpeg/" + platform + "/" + name);
                if (source == null) {
                    if (name.contains("av") && !name.contains("libva")) {
                        throw new UnsatisfiedLinkError("FFmpeg is not available for " + platform);
                    }
                    continue;                             // a helper library not every platform has
                }
                all = SymbolLookup.libraryLookup(unpack(source, dir.resolve(name)), Arena.global()).or(all);
            }
        } catch (IOException | IllegalArgumentException ex) {
            UnsatisfiedLinkError e = new UnsatisfiedLinkError("Cannot load FFmpeg: " + ex.getMessage());
            e.initCause(ex);
            throw e;
        }
        return all;
    }

    private static Path unpack(URL source, Path target) throws IOException {
        var c = source.openConnection();
        c.setUseCaches(false);
        try (InputStream in = c.getInputStream()) {
            if (!Files.isRegularFile(target) || Files.size(target) != c.getContentLengthLong()) {
                Path tmp = Files.createTempFile(target.getParent(), "ff", ".tmp");
                try {
                    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(tmp);
                }
            }
        }
        return target;
    }

    private static MethodHandle f(String name, MemoryLayout result, MemoryLayout... parameters) {
        return Linker.nativeLinker().downcallHandle(LIBRARY.findOrThrow(name), FunctionDescriptor.of(result, parameters));
    }

    private static MethodHandle v(String name, MemoryLayout... parameters) {
        return Linker.nativeLinker().downcallHandle(LIBRARY.findOrThrow(name), FunctionDescriptor.ofVoid(parameters));
    }

    // ---------------------------------------------------------------- calls

    static Object run(MethodHandle h, Object... args) {
        try {
            return h.invokeWithArguments(args);
        } catch (RuntimeException | Error ex) {
            throw ex;
        } catch (Throwable ex) {
            throw new IllegalStateException(ex);
        }
    }

    static int call(MethodHandle h, Object... args) {
        return (int) run(h, args);
    }

    /** Calls a function that returns an error code below 0. */
    static int check(String what, MethodHandle h, Object... args) throws IOException {
        int r = call(h, args);
        if (r < 0) {
            throw new IOException(what + ": " + error(r));
        }
        return r;
    }

    /** Calls a function that returns a pointer to a struct, null is an error. */
    static MemorySegment pointer(String what, long size, MethodHandle h, Object... args) throws IOException {
        MemorySegment p = (MemorySegment) run(h, args);
        if (p.address() == 0) {
            throw new IOException(what);
        }
        return p.reinterpret(size);
    }

    static String error(int code) {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment s = a.allocate(256);
            call(av_strerror, code, s, 256L);
            return s.getString(0);
        }
    }

    // ---------------------------------------------------------------- fields

    static int getInt(MemorySegment s, long offset) {
        return s.get(I, offset);
    }

    static void setInt(MemorySegment s, long offset, int value) {
        s.set(I, offset, value);
    }

    static long getLong(MemorySegment s, long offset) {
        return s.get(L, offset);
    }

    static void setLong(MemorySegment s, long offset, long value) {
        s.set(L, offset, value);
    }

    static MemorySegment getPointer(MemorySegment s, long offset, long size) {
        return s.get(ValueLayout.ADDRESS, offset).reinterpret(size);
    }

    static void setPointer(MemorySegment s, long offset, MemorySegment value) {
        s.set(ValueLayout.ADDRESS, offset, value);
    }

    static void setRational(MemorySegment s, long offset, int num, int den) {
        s.set(I, offset, num);
        s.set(I, offset + 4, den);
    }

    static MemorySegment rational(MemorySegment s, long offset) {
        return s.asSlice(offset, 8);
    }

    /** Frees something whose function takes a pointer to the pointer. */
    static void free(MethodHandle h, MemorySegment p) {
        if (p == null) {
            return;
        }
        try (Arena a = Arena.ofConfined()) {
            MemorySegment pp = a.allocate(ValueLayout.ADDRESS);
            pp.set(ValueLayout.ADDRESS, 0, p);
            run(h, pp);
        }
    }

    /** One plane of a picture or the samples of an audio frame. */
    static MemorySegment plane(MemorySegment frame, int index, long bytes) {
        return getPointer(frame, Frame.DATA + 8L * index, bytes);
    }

    static int stride(MemorySegment frame, int index) {
        return getInt(frame, Frame.LINESIZE + 4L * index);
    }
}
