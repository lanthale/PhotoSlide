package org.photoslide.datamodel;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads photos so that an interrupt of the thread ends the read at once
 * (ClosedByInterruptException). Files.newInputStream and Files.readAllBytes
 * ignore the interrupt: a photo nobody waits for any more is read to its end
 * and shares a network share with what the user looks at now.
 */
public final class InterruptibleRead {

    private InterruptibleRead() {
    }

    public static InputStream open(Path file) throws IOException {
        return new BufferedInputStream(Channels.newInputStream(Files.newByteChannel(file)), 1 << 16);
    }

    public static byte[] allBytes(Path file) throws IOException {
        try (InputStream in = Channels.newInputStream(Files.newByteChannel(file))) {
            return in.readAllBytes();
        }
    }
}
