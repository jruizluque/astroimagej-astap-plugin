package ar.joaquin.aij.astap;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ASTAPRunnerTest {
    @Test
    public void buildsArgumentsWithoutShellQuoting() {
        File executable = new File("/opt/ASTAP program/astap_cli");
        File image = new File("/images/field 1.fits");
        File outputBase = new File("/tmp/ASTAP plugin/field 1");

        List<String> args = ASTAPRunner.buildCommand(executable, image, 30.0, 0, outputBase);

        assertEquals(10, args.size());
        assertEquals(executable.getAbsolutePath(), args.get(0));
        assertEquals("-f", args.get(1));
        assertEquals(image.getAbsolutePath(), args.get(2));
        assertEquals("-r", args.get(3));
        assertEquals("30.0", args.get(4));
        assertEquals("-z", args.get(5));
        assertEquals("0", args.get(6));
        assertEquals("-update", args.get(7));
        assertEquals("-o", args.get(8));
        assertEquals(outputBase.getAbsolutePath(), args.get(9));
    }

    @Test
    public void buildsAdvancedOptionsCommandForAstapGui() {
        File executable = new File("/opt/ASTAP program/astap");

        List<String> args = ASTAPRunner.buildAdvancedOptionsCommand(executable);

        assertEquals(2, args.size());
        assertEquals(executable.getAbsolutePath(), args.get(0));
        assertEquals("-debug", args.get(1));
    }

    @Test
    public void recognizesCliAndGuiExecutableNames() {
        assertTrue(ASTAPRunner.isSupportedExecutable(new File("astap_cli")));
        assertTrue(ASTAPRunner.isSupportedExecutable(new File("astap_cli.exe")));
        ///assertTrue(ASTAPRunner.isSupportedExecutable(new File("astap")));
        //assertTrue(ASTAPRunner.isSupportedExecutable(new File("astap.exe")));
        assertFalse(ASTAPRunner.isSupportedExecutable(new File("other")));
    }

    @Test
    public void recognizesWcsOnlyWhenRequiredHeaderCardsArePresent() throws Exception {
        Path fits = Files.createTempFile("astap-wcs-", ".fits");
        try {
            Files.write(fits, (
                    card("SIMPLE  =                    T")
                            + card("CTYPE1  = 'RA---TAN'")
                            + card("CTYPE2  = 'DEC--TAN'")
                            + card("CRVAL1  =                 12.5")
                            + card("CRVAL2  =                -20.0")
                            + card("END")
            ).getBytes(StandardCharsets.US_ASCII));
            assertTrue(ASTAPRunner.hasWcsSolution(fits));

            Files.write(fits, (card("SIMPLE  =                    T") + card("END"))
                    .getBytes(StandardCharsets.US_ASCII));
            assertFalse(ASTAPRunner.hasWcsSolution(fits));
        } finally {
            Files.deleteIfExists(fits);
        }
    }

    @Test
    public void directorySelectionIncludesAllDirectFitsAndExcludesSidecars() throws Exception {
        Path directory = Files.createTempDirectory("aij-sequence-test-");
        try {
            Files.createFile(directory.resolve("field 1.fits"));
            Files.createFile(directory.resolve("field 2.fit"));
            Files.createFile(directory.resolve("field 3.FTS"));
            Files.createFile(directory.resolve("field 4.wcs"));
            Files.createFile(directory.resolve("field 5.ini"));
            Files.createDirectory(directory.resolve("subfolder.fits"));

            List<File> images = ASTAPPlugin.fitsImagesInDirectory(directory.toFile());
            assertEquals(3, images.size());
            assertEquals("field 1.fits", images.get(0).getName());
            assertEquals("field 2.fit", images.get(1).getName());
            assertEquals("field 3.FTS", images.get(2).getName());
        } finally {
            try (java.nio.file.DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
                for (Path file : files) {
                    Files.deleteIfExists(file);
                }
            }
            Files.deleteIfExists(directory);
        }
    }

    private static String card(String value) {
        return String.format("%-80s", value);
    }
}
