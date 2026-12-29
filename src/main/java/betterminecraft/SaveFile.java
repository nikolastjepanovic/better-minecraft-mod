package betterminecraft;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Properties;

/**
 * The files of a world. Contains no Minecraft classes. A file that is empty or ends in the middle of a line, as after a power
 * cut, is an error, because everything in it would be lost if it was taken for a new one.
 */
public final class SaveFile {
    private SaveFile() {
    }

    private static String text(Path file, Charset charset) throws IOException {
        String text = new String(Files.readAllBytes(file), charset);
        if (text.isBlank() || !text.endsWith("\n")) {
            throw new IOException(file + " is " + (text.isBlank() ? "empty" : "cut off"));
        }
        return text;
    }

    public static Properties read(Path file) throws IOException {
        Properties p = new Properties();
        try {
            p.load(new StringReader(text(file, StandardCharsets.ISO_8859_1)));
        } catch (IllegalArgumentException e) {
            throw new IOException("Cannot read " + file, e);
        }
        return p;
    }

    /** For numbers that would let the game hang or crash later. */
    public static void require(boolean condition, String what) {
        if (!condition) {
            throw new IllegalArgumentException("Impossible value: " + what);
        }
    }

    public static List<String> lines(Path file) throws IOException {
        return text(file, StandardCharsets.UTF_8).lines().toList();
    }

    public static void write(Path file, Properties p, String comment) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        p.store(out, comment);
        write(file, out.toByteArray());
    }

    public static void write(Path file, List<String> lines) throws IOException {
        write(file, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** The old file stays as it is until the new one is on the disk as a whole. */
    private static void write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel out = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (ByteBuffer left = ByteBuffer.wrap(bytes); left.hasRemaining();) {
                out.write(left);
            }
            out.force(true);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
