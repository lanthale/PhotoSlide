package org.photoslide.movie;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Writes an MP4 file: pictures (YUV 4:2:0, BT.709) with a fixed rate and, if
 * wanted, stereo sound with 48 kHz. Not thread safe.
 */
public final class MovieWriter implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(MovieWriter.class.getName());
    public static final int SAMPLE_RATE = 48000;

    private final Arena arena = Arena.ofShared();
    private final int width;
    private final int height;
    private MemorySegment format;
    private MemorySegment packet;
    private MemorySegment video;
    private MemorySegment videoStream;
    private MemorySegment audio;
    private MemorySegment audioStream;
    private MemorySegment audioFrame;
    /** the picture last set with {@link #setPicture} */
    private MemorySegment picture;
    private long frames;
    /** samples (per channel) in the audio frame that is being filled */
    private int filled;
    private int audioFrameSize;
    private long samples;
    private boolean headerWritten;
    private boolean finished;

    /** @param sound with a sound track */
    public MovieWriter(Path file, MovieCodec codec, int width, int height, int fps, boolean sound) throws IOException {
        this.width = width;
        this.height = height;
        try {
            MemorySegment pp = arena.allocate(ValueLayout.ADDRESS);
            FF.check("Cannot write MP4", FF.avformat_alloc_output_context2, pp, FF.NULL, arena.allocateFrom("mp4"), arena.allocateFrom(file.toString()));
            format = FF.getPointer(pp, 0, FF.Format.SIZE);
            packet = FF.pointer("No memory", FF.Packet.SIZE, FF.av_packet_alloc);

            video = openVideo(codec, width, height, fps);
            videoStream = addStream(video);
            if (sound) {
                audio = openAudio();
                audioStream = addStream(audio);
                audioFrameSize = FF.getInt(audio, FF.Codec.FRAME_SIZE);
                if (audioFrameSize <= 0) {
                    audioFrameSize = 1024;
                }
                audioFrame = FF.pointer("No memory", FF.Frame.SIZE, FF.av_frame_alloc);
                FF.setInt(audioFrame, FF.Frame.NB_SAMPLES, audioFrameSize);
                FF.setInt(audioFrame, FF.Frame.FORMAT, FF.SAMPLE_FMT_S16);
                FF.setInt(audioFrame, FF.Frame.SAMPLE_RATE, SAMPLE_RATE);
                FF.run(FF.av_channel_layout_default, audioFrame.asSlice(FF.Frame.CH_LAYOUT), 2);
                FF.check("No memory", FF.av_frame_get_buffer, audioFrame, 0);
            }
            picture = FF.pointer("No memory", FF.Frame.SIZE, FF.av_frame_alloc);
            FF.setInt(picture, FF.Frame.WIDTH, width);
            FF.setInt(picture, FF.Frame.HEIGHT, height);
            FF.setInt(picture, FF.Frame.FORMAT, FF.PIX_FMT_YUV420P);
            FF.setInt(picture, FF.Frame.COLOR_RANGE, FF.RANGE_TV);
            FF.setInt(picture, FF.Frame.COLOR_PRIMARIES, FF.COLOR_BT709);
            FF.setInt(picture, FF.Frame.COLOR_TRC, FF.COLOR_BT709);
            FF.setInt(picture, FF.Frame.COLORSPACE, FF.COLOR_BT709);
            FF.check("No memory", FF.av_frame_get_buffer, picture, 0);

            FF.check("Cannot write " + file.getFileName(), FF.avio_open, format.asSlice(FF.Format.PB), arena.allocateFrom(file.toString()), FF.AVIO_WRITE);
            // the index in front: plays while it is still loading
            withOptions(Map.of("movflags", "+faststart"), o
                    -> FF.check("Cannot write the movie", FF.avformat_write_header, format, o));
            headerWritten = true;
        } catch (IOException | RuntimeException | Error ex) {
            close();
            throw ex;
        }
    }

    /** True if the encoder exists and works on this computer. */
    static boolean canEncode(MovieCodec codec) {
        try {
            FF.free(FF.avcodec_free_context, openVideo(codec, 1920, 1080, 30));
            return true;
        } catch (IOException ex) {
            LOG.log(Level.INFO, "{0} cannot be encoded here: {1}", new Object[]{codec, ex.getMessage()});
            return false;
        }
    }

    private interface WithOptions {

        void run(MemorySegment options) throws IOException;
    }

    private static void withOptions(Map<String, String> options, WithOptions action) throws IOException {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment dict = a.allocate(ValueLayout.ADDRESS);
            options.forEach((k, v) -> FF.call(FF.av_dict_set, dict, a.allocateFrom(k), a.allocateFrom(v), 0));
            try {
                action.run(dict);
            } finally {
                FF.run(FF.av_dict_free, dict);
            }
        }
    }

    private static MemorySegment encoder(String name) throws IOException {
        try (Arena a = Arena.ofConfined()) {
            return FF.pointer("No encoder " + name, 8, FF.avcodec_find_encoder_by_name, a.allocateFrom(name));
        }
    }

    private static MemorySegment openVideo(MovieCodec codec, int width, int height, int fps) throws IOException {
        MemorySegment encoder = encoder(codec.encoder());
        MemorySegment c = FF.pointer("No memory", FF.Codec.SIZE, FF.avcodec_alloc_context3, encoder);
        try {
            FF.setInt(c, FF.Codec.WIDTH, width);
            FF.setInt(c, FF.Codec.HEIGHT, height);
            FF.setInt(c, FF.Codec.PIX_FMT, FF.PIX_FMT_YUV420P);
            FF.setRational(c, FF.Codec.TIME_BASE, 1, fps);
            FF.setRational(c, FF.Codec.FRAMERATE, fps, 1);
            FF.setInt(c, FF.Codec.GOP_SIZE, 2 * fps);
            FF.setInt(c, FF.Codec.COLOR_RANGE, FF.RANGE_TV);
            FF.setInt(c, FF.Codec.COLOR_PRIMARIES, FF.COLOR_BT709);
            FF.setInt(c, FF.Codec.COLOR_TRC, FF.COLOR_BT709);
            FF.setInt(c, FF.Codec.COLORSPACE, FF.COLOR_BT709);
            FF.setInt(c, FF.Codec.FLAGS, FF.getInt(c, FF.Codec.FLAGS) | FF.CODEC_FLAG_GLOBAL_HEADER);
            Map<String, String> options;
            if (codec == MovieCodec.AV1) {
                options = Map.of("preset", "8", "crf", "30");
            } else {
                FF.setLong(c, FF.Codec.BIT_RATE, codec.bitRate(width, height, fps));
                options = FF.isWindows() ? Map.of() : codec == MovieCodec.H264
                        ? Map.of("allow_sw", "1", "profile", "high") : Map.of("allow_sw", "1");
            }
            if (codec == MovieCodec.H265) {
                FF.setInt(c, FF.Codec.CODEC_TAG, 'h' | 'v' << 8 | 'c' << 16 | '1' << 24);  // else QuickTime does not play it
            }
            withOptions(options, o -> FF.check("Encoder " + codec, FF.avcodec_open2, c, encoder, o));
            return c;
        } catch (IOException | RuntimeException ex) {
            FF.free(FF.avcodec_free_context, c);
            throw ex;
        }
    }

    private static MemorySegment openAudio() throws IOException {
        MemorySegment encoder = encoder(MovieCodec.audioEncoder());
        MemorySegment c = FF.pointer("No memory", FF.Codec.SIZE, FF.avcodec_alloc_context3, encoder);
        try {
            FF.setInt(c, FF.Codec.SAMPLE_FMT, FF.SAMPLE_FMT_S16);
            FF.setInt(c, FF.Codec.SAMPLE_RATE, SAMPLE_RATE);
            FF.run(FF.av_channel_layout_default, c.asSlice(FF.Codec.CH_LAYOUT), 2);
            FF.setLong(c, FF.Codec.BIT_RATE, 192000);
            FF.setRational(c, FF.Codec.TIME_BASE, 1, SAMPLE_RATE);
            FF.setInt(c, FF.Codec.FLAGS, FF.getInt(c, FF.Codec.FLAGS) | FF.CODEC_FLAG_GLOBAL_HEADER);
            FF.check("Encoder of the sound", FF.avcodec_open2, c, encoder, FF.NULL);
            return c;
        } catch (IOException | RuntimeException ex) {
            FF.free(FF.avcodec_free_context, c);
            throw ex;
        }
    }

    private MemorySegment addStream(MemorySegment codec) throws IOException {
        MemorySegment s = FF.pointer("No memory", FF.Stream.SIZE, FF.avformat_new_stream, format, FF.NULL);
        FF.check("Stream", FF.avcodec_parameters_from_context, FF.getPointer(s, FF.Stream.CODECPAR, FF.Parameters.SIZE), codec);
        MemorySegment.copy(codec, FF.Codec.TIME_BASE, s, FF.Stream.TIME_BASE, 8);
        return s;
    }

    // ---------------------------------------------------------------- pictures and sound

    /** Sets the picture for {@link #writePicture()}. @param yuv the planes one after the other */
    public void setPicture(byte[] yuv) throws IOException {
        // the encoder may still read the one before
        FF.check("No memory", FF.av_frame_make_writable, picture);
        int from = 0;
        for (int p = 0; p < 3; p++) {
            int w = p == 0 ? width : width / 2;
            int h = p == 0 ? height : height / 2;
            int stride = FF.stride(picture, p);
            MemorySegment plane = FF.plane(picture, p, (long) stride * h);
            for (int y = 0; y < h; y++) {
                MemorySegment.copy(yuv, from, plane, ValueLayout.JAVA_BYTE, (long) y * stride, w);
                from += w;
            }
        }
    }

    /** Writes the picture that was set, again if it was written before. */
    public void writePicture() throws IOException {
        FF.setLong(picture, FF.Frame.PTS, frames++);
        encode(video, videoStream, picture);
    }

    /** Writes the frame a {@link MovieSource} returned. */
    void writeFrame(MemorySegment frame) throws IOException {
        FF.setLong(frame, FF.Frame.PTS, frames++);
        FF.setInt(frame, FF.Frame.PICT_TYPE, 0);          // the encoder chooses it
        encode(video, videoStream, frame);
    }

    /** @param stereo left and right in turn */
    public void writeSound(short[] stereo, int count) throws IOException {
        int done = 0;
        while (done < count) {
            if (filled == 0) {
                FF.check("No memory", FF.av_frame_make_writable, audioFrame);
            }
            int n = Math.min(count - done, audioFrameSize - filled);
            MemorySegment data = FF.plane(audioFrame, 0, audioFrameSize * 4L);
            MemorySegment.copy(stereo, done * 2, data, ValueLayout.JAVA_SHORT, filled * 4L, n * 2);
            filled += n;
            done += n;
            if (filled == audioFrameSize) {
                FF.setLong(audioFrame, FF.Frame.PTS, samples);
                samples += audioFrameSize;
                filled = 0;
                encode(audio, audioStream, audioFrame);
            }
        }
    }

    /** @param frame NULL: the end */
    private void encode(MemorySegment codec, MemorySegment stream, MemorySegment frame) throws IOException {
        FF.check("Encoding", FF.avcodec_send_frame, codec, frame);
        while (true) {
            int r = FF.call(FF.avcodec_receive_packet, codec, packet);
            if (r == FF.EAGAIN || r == FF.EOF) {
                return;
            }
            if (r < 0) {
                throw new IOException("Encoding: " + FF.error(r));
            }
            if (codec == video && FF.getLong(packet, FF.Packet.DURATION) == 0) {
                FF.setLong(packet, FF.Packet.DURATION, 1);
            }
            FF.run(FF.av_packet_rescale_ts, packet, FF.rational(codec, FF.Codec.TIME_BASE), FF.rational(stream, FF.Stream.TIME_BASE));
            FF.setInt(packet, FF.Packet.STREAM_INDEX, stream == videoStream ? 0 : 1);
            FF.check("Writing", FF.av_interleaved_write_frame, format, packet);
        }
    }

    /** Writes what is left and completes the file. */
    public void finish() throws IOException {
        if (audio != null && filled > 0) {
            writeSound(new short[(audioFrameSize - filled) * 2], audioFrameSize - filled);
        }
        encode(video, videoStream, FF.NULL);
        if (audio != null) {
            encode(audio, audioStream, FF.NULL);
        }
        FF.check("Completing the movie", FF.av_write_trailer, format);
        finished = true;
        close();
    }

    /** Without {@link #finish()} the file is not usable. */
    @Override
    public void close() {
        if (!arena.scope().isAlive()) {
            return;
        }
        if (headerWritten && !finished) {
            LOG.log(Level.FINE, "Movie not completed");
        }
        FF.free(FF.av_frame_free, picture);
        FF.free(FF.av_frame_free, audioFrame);
        FF.free(FF.avcodec_free_context, video);
        FF.free(FF.avcodec_free_context, audio);
        FF.free(FF.av_packet_free, packet);
        if (format != null) {
            FF.call(FF.avio_closep, format.asSlice(FF.Format.PB));
            FF.run(FF.avformat_free_context, format);
        }
        arena.close();
    }
}
