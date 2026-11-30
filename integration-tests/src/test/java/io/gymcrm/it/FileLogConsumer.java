package io.gymcrm.it;

import org.testcontainers.containers.output.OutputFrame;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Writes a container's output to a file, line by line. */
final class FileLogConsumer implements Consumer<OutputFrame> {

    private final Writer writer;

    FileLogConsumer(File file) {
        try {
            this.writer = new FileWriter(file, StandardCharsets.UTF_8, false);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't write " + file, e);
        }
    }

    @Override
    public synchronized void accept(OutputFrame frame) {
        try {
            writer.write(frame.getUtf8String());
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
