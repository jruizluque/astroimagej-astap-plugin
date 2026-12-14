package ar.joaquin.aij.astap;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class ASTAPRunner {
    private static final String[] EXECUTABLE_NAMES = {
            "astap_cli.exe", "astap_cli"
    };

    private ASTAPRunner() {
    }

    static List<String> buildCommand(File executable, File image, double radius, int downsample,
                                     File outputBase) {
        return Arrays.asList(
                executable.getAbsolutePath(),
                "-f", image.getAbsolutePath(),
                "-r", Double.toString(radius),
                "-z", Integer.toString(downsample),
                "-update",
                "-o", outputBase.getAbsolutePath()
        );
    }

    static List<String> buildAdvancedOptionsCommand(File executable) {
        return Arrays.asList(executable.getAbsolutePath(), "-debug");
    }

    static File findGuiExecutable(Path programFolder) {
        String executableName = isWindows() ? "astap.exe" : "astap";
        File candidate = programFolder.resolve(executableName).toFile();
        if (isExecutable(candidate)) {
            return candidate;
        }

        if (!isWindows()) {
            candidate = programFolder.resolve("ASTAP.app/Contents/MacOS/astap").toFile();
            if (isExecutable(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    static File findExecutable(Path programFolder, String preferredExecutable) {
        if (preferredExecutable != null && !preferredExecutable.trim().isEmpty()) {
            File preferred = new File(preferredExecutable);
            if (preferred.isFile() && isInside(preferred.toPath(), programFolder)) {
                return preferred;
            }
        }

        for (String name : EXECUTABLE_NAMES) {
            File candidate = programFolder.resolve(name).toFile();
            if (candidate.isFile() && (isWindows() || candidate.canExecute())) {
                return candidate;
            }
        }
        return null;
    }

    static void solve(File executable, File image, double radius, int downsample, int timeoutSeconds)
            throws IOException, InterruptedException, TimeoutException {
        Path tempDirectory = Files.createTempDirectory("astap-solver-");
        Path log = tempDirectory.resolve("astap.log");
        String fileName = image.getName();
        int extension = fileName.lastIndexOf('.');
        String outputName = extension > 0 ? fileName.substring(0, extension) : fileName;
        File outputBase = tempDirectory.resolve(outputName).toFile();
        try {
            ProcessBuilder builder = new ProcessBuilder(
                    buildCommand(executable, image, radius, downsample, outputBase));
            builder.directory(executable.getAbsoluteFile().getParentFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(log.toFile());
            Process process = builder.start();

            try {
                if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    process.waitFor();
                    throw new TimeoutException("ASTAP exceeded the " + timeoutSeconds + "-second timeout.");
                }
            } catch (InterruptedException exception) {
                process.destroyForcibly();
                throw exception;
            }
            if (process.exitValue() != 0) {
                throw new IOException("ASTAP exited with code " + process.exitValue() + ". "
                        + readLog(log));
            }
            if (!hasWcsSolution(image.toPath())) {
                throw new IOException("ASTAP finished, but the expected WCS keys were not found "
                        + "in the FITS header. " + readLog(log));
            }
        } finally {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(tempDirectory)) {
                for (Path file : files) {
                    Files.deleteIfExists(file);
                }
            }
            Files.deleteIfExists(tempDirectory);
        }
    }

    static boolean hasWcsSolution(Path fitsFile) throws IOException {
        Set<String> keys = new HashSet<String>();
        try (InputStream input = new BufferedInputStream(Files.newInputStream(fitsFile))) {
            byte[] card = new byte[80];
            while (readCard(input, card)) {
                String key = new String(card, 0, 8, StandardCharsets.US_ASCII).trim();
                if ("END".equals(key)) {
                    break;
                }
                if ("CTYPE1".equals(key) || "CTYPE2".equals(key)
                        || "CRVAL1".equals(key) || "CRVAL2".equals(key)) {
                    keys.add(key);
                }
            }
        }
        return keys.contains("CTYPE1") && keys.contains("CTYPE2")
                && keys.contains("CRVAL1") && keys.contains("CRVAL2");
    }

    static boolean isFitsFile(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".fits") || name.endsWith(".fit") || name.endsWith(".fts");
    }

    static boolean isSupportedExecutable(File file) {
        for (String name : EXECUTABLE_NAMES) {
            if (name.equals(file.getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean readCard(InputStream input, byte[] card) throws IOException {
        int offset = 0;
        while (offset < card.length) {
            int count = input.read(card, offset, card.length - offset);
            if (count < 0) {
                return false;
            }
            offset += count;
        }
        return true;
    }

    private static String readLog(Path log) throws IOException {
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = Files.newBufferedReader(log, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (text.length() > 0) {
                    text.append('\n');
                }
                text.append(line);
            }
        }
        return text.toString().trim();
    }

    private static boolean isInside(Path file, Path folder) {
        return file.toAbsolutePath().normalize().getParent()
                .equals(folder.toAbsolutePath().normalize());
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static boolean isExecutable(File file) {
        return file.isFile() && (isWindows() || file.canExecute());
    }
}
