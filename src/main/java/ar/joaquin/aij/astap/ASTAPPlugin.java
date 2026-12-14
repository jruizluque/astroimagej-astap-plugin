package ar.joaquin.aij.astap;

import ij.IJ;
import ij.Prefs;
import ij.plugin.PlugIn;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Comparator;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

public class ASTAPPlugin implements PlugIn {
    private static final String PLUGIN_PROPERTIES = "/ar/joaquin/aij/astap/plugin.properties";
    private static final String PREF_PREFIX = "astap.plugin.";
    private static final int DEFAULT_TIMEOUT = 60;
    private static final double DEFAULT_RADIUS = 30.0;
    private static final int DEFAULT_DOWNSAMPLE = 0;
    public static final String PLUGIN_NAME = "ASTAP Plate Solver";
    public static final String PLUGIN_VERSION = loadPluginVersion();
    private static final String PROJECT_URL = loadPluginUrl();

    private JTextField timeoutField;
    private JTextField programFolderField;
    private JTextField radiusField;
    private JTextField downsampleField;
    private JLabel solverExecutableLabel;
    private JLabel statusLabel;
    private JProgressBar progressBar;
    private JButton loadButton;
    private JButton importButton;
    private JButton advancedButton;
    private String selectedExecutable;

    @Override
    public void run(String arg) {
        SwingUtilities.invokeLater(this::showWindow);
    }

    private void showWindow() {
        JFrame frame = new JFrame(PLUGIN_NAME);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        JPanel settings = new JPanel(new GridBagLayout());
        settings.setBorder(BorderFactory.createTitledBorder("Settings"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 6, 4, 6);
        c.fill = GridBagConstraints.HORIZONTAL;

        timeoutField = addSetting(settings, c, 0, "Timeout (seconds)", Integer.toString(
                (int) Prefs.get(PREF_PREFIX + "timeout", DEFAULT_TIMEOUT)));
        programFolderField = addSetting(settings, c, 1, "Program folder", Prefs.get(
                PREF_PREFIX + "programFolder", ""));
        selectedExecutable = Prefs.get(PREF_PREFIX + "executable", "");
        JButton browseButton = new JButton("Browse for solver executable...");
        c.gridx = 3;
        c.gridy = 1;
        c.weightx = 0;
        settings.add(browseButton, c);
        browseButton.addActionListener(event -> chooseExecutable(frame));

        radiusField = addSetting(settings, c, 2, "Maximum search radius (degrees)", Double.toString(
                Prefs.get(PREF_PREFIX + "radius", DEFAULT_RADIUS)));
        downsampleField = addSetting(settings, c, 3, "Downsample", Integer.toString(
                (int) Prefs.get(PREF_PREFIX + "downsample", DEFAULT_DOWNSAMPLE)));
        solverExecutableLabel = new JLabel();
        c.gridx = 0;
        c.gridy = 4;
        c.gridwidth = 4;
        c.weightx = 1;
        settings.add(solverExecutableLabel, c);
        c.gridwidth = 1;

        JPanel actions = new JPanel();
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        JPanel imageActions = new JPanel();
        loadButton = new JButton("Solve image(s)");
        importButton = new JButton("Solve image sequence");
        imageActions.add(loadButton);
        imageActions.add(importButton);
        advancedButton = new JButton("Advanced Settings");
        JPanel advancedActions = new JPanel();
        advancedActions.add(advancedButton);
        actions.add(imageActions);
        actions.add(advancedActions);
        loadButton.addActionListener(event -> chooseImages(frame, false));
        importButton.addActionListener(event -> chooseImages(frame, true));
        advancedButton.addActionListener(event -> openAdvancedOptions(frame));

        statusLabel = new JLabel("Select one or more FITS images. ASTAP will solve them and update their headers.");
        progressBar = new JProgressBar();
        progressBar.setStringPainted(true);
        progressBar.setString("Ready");

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.setBorder(BorderFactory.createEmptyBorder(6, 8, 8, 8));
        bottom.add(statusLabel, BorderLayout.NORTH);
        bottom.add(progressBar, BorderLayout.CENTER);

        JLabel versionLabel = new JLabel("v" + PLUGIN_VERSION + " - ");
        versionLabel.setFont(versionLabel.getFont().deriveFont(versionLabel.getFont().getSize2D() - 2));
        JButton updatesButton = new JButton(linkText("Check for updates"));
        updatesButton.setFont(updatesButton.getFont().deriveFont(updatesButton.getFont().getSize2D() - 2));
        updatesButton.setBorderPainted(false);
        updatesButton.setContentAreaFilled(false);
        updatesButton.setFocusPainted(true);
        updatesButton.setMargin(new Insets(0, 0, 0, 0));
        Color linkColor = UIManager.getColor("Component.linkColor");
        updatesButton.setForeground(linkColor == null ? new Color(0, 0, 180) : linkColor);
        updatesButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        JPanel versionAndUpdates = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        versionAndUpdates.add(versionLabel);
        versionAndUpdates.add(updatesButton);

        JLabel projectUrlLabel = new JLabel("<html><u><a href='" + PROJECT_URL + "'>About</a></u></html>");
        projectUrlLabel.setFont(projectUrlLabel.getFont().deriveFont(projectUrlLabel.getFont().getSize2D() - 2));
        projectUrlLabel.setHorizontalAlignment(JLabel.CENTER);
        projectUrlLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        projectUrlLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                openProjectUrl();
            }
        });
        JPanel footer = new JPanel(new BorderLayout());
        footer.add(versionAndUpdates, BorderLayout.WEST);
        footer.add(projectUrlLabel, BorderLayout.EAST);
        bottom.add(footer, BorderLayout.SOUTH);

        PluginUpdateChecker.Result[] updateResult = {null};
        boolean[] checkingForUpdates = {false};
        updatesButton.addActionListener(event -> {
            PluginUpdateChecker.Result result = updateResult[0];
            if (result != null && result.status == PluginUpdateChecker.Status.UPDATE_AVAILABLE) {
                openUpdatePage(result.releaseUrl, frame);
                return;
            }
            if (checkingForUpdates[0]) {
                return;
            }

            checkingForUpdates[0] = true;
            updatesButton.setText(linkText("Checking for updates..."));
            updatesButton.setEnabled(false);
            new SwingWorker<PluginUpdateChecker.Result, Void>() {
                @Override
                protected PluginUpdateChecker.Result doInBackground() throws Exception {
                    return PluginUpdateChecker.checkForUpdates(PLUGIN_VERSION);
                }

                @Override
                protected void done() {
                    checkingForUpdates[0] = false;
                    updatesButton.setEnabled(true);
                    try {
                        updateResult[0] = get();
                        switch (updateResult[0].status) {
                            case NO_RELEASE:
                                updatesButton.setText(linkText("No releases yet"));
                                break;
                            case CURRENT:
                                updatesButton.setText(linkText("No new version available"));
                                break;
                            case UPDATE_AVAILABLE:
                                updatesButton.setText(linkText("Download new version"));
                                break;
                            default:
                                throw new IllegalStateException(
                                        "Unsupported update status: " + updateResult[0].status);
                        }
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        updatesButton.setText(linkText("Check for updates"));
                        JOptionPane.showMessageDialog(frame,
                                "The update check was interrupted.",
                                "Update check error", JOptionPane.ERROR_MESSAGE);
                    } catch (ExecutionException exception) {
                        Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                        updatesButton.setText(linkText("Check for updates"));
                        String message = cause instanceof PluginUpdateChecker.RateLimitException
                                ? "GitHub's hourly API request limit for update checks has been reached. "
                                        + "\nPlease try again later."
                                : "Could not check for updates: "
                                        + (cause.getMessage() == null ? cause.toString() : cause.getMessage());
                        JOptionPane.showMessageDialog(frame, message,
                                "Update check error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }.execute();
        });

        frame.add(settings, BorderLayout.NORTH);
        frame.add(actions, BorderLayout.CENTER);
        frame.add(bottom, BorderLayout.SOUTH);
        frame.pack();
        frame.setMinimumSize(frame.getSize());
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private JTextField addSetting(JPanel panel, GridBagConstraints c, int row, String label, String value) {
        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        panel.add(new JLabel(label), c);
        JTextField field = new JTextField(value, 16);
        c.gridx = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        panel.add(field, c);
        c.gridwidth = 1;
        return field;
    }

    private void chooseExecutable(JFrame frame) {
        JFileChooser chooser = new JFileChooser(programFolderField.getText().trim());
        chooser.setDialogTitle("Select the ASTAP executable");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileFilter() {
            @Override
            public boolean accept(File file) {
                return file.isDirectory() || ASTAPRunner.isSupportedExecutable(file);
            }

            @Override
            public String getDescription() {
                return "ASTAP executable (astap_cli)";
            }
        });
        if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
            File executable = chooser.getSelectedFile().getAbsoluteFile();
            programFolderField.setText(executable.getParent());
            selectedExecutable = executable.getAbsolutePath();
        }
    }

    private void openAdvancedOptions(JFrame frame) {
        String folderText = programFolderField.getText().trim();
        if (folderText.isEmpty()) {
            JOptionPane.showMessageDialog(frame, "Select the ASTAP installation folder first.",
                    "ASTAP not configured", JOptionPane.ERROR_MESSAGE);
            return;
        }

        File guiExecutable = ASTAPRunner.findGuiExecutable(Paths.get(folderText));
        if (guiExecutable == null) {
            JOptionPane.showMessageDialog(frame,
                    "The ASTAP graphical application (astap or astap.exe) was not found in the selected folder.",
                    "ASTAP GUI not found", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            ProcessBuilder builder = new ProcessBuilder(ASTAPRunner.buildAdvancedOptionsCommand(guiExecutable));
            builder.directory(guiExecutable.getAbsoluteFile().getParentFile());
            builder.redirectErrorStream(true);
            builder.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            builder.start();
        } catch (IOException exception) {
            JOptionPane.showMessageDialog(frame, "Could not start ASTAP: " + exception.getMessage(),
                    "ASTAP launch error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void chooseImages(JFrame frame, boolean importSequence) {
        if (!saveAndValidateSettings()) {
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(importSequence ? "Select a directory of FITS images" : "Open a FITS image");
        if (importSequence) {
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            File directory = chooser.getSelectedFile();
            try {
                List<File> files = fitsImagesInDirectory(directory);
                if (files.isEmpty()) {
                    JOptionPane.showMessageDialog(frame,
                            "The selected directory contains no FITS images (.fits, .fit, or .fts).",
                            "No images found", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                startSolving(files);
            } catch (IOException exception) {
                JOptionPane.showMessageDialog(frame, exception.getMessage(),
                        "Could not read directory", JOptionPane.ERROR_MESSAGE);
            }
            return;
        }

        chooser.setFileFilter(new FileNameExtensionFilter(
                "FITS images (*.fits, *.fit, *.fts)", "fits", "fit", "fts"));
        chooser.setMultiSelectionEnabled(true);
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        List<File> files = new ArrayList<File>(Arrays.asList(chooser.getSelectedFiles()));
        if (files.isEmpty() && chooser.getSelectedFile() != null) {
            files.add(chooser.getSelectedFile());
        }
        if (!files.isEmpty()) {
            startSolving(files);
        }
    }

    static List<File> fitsImagesInDirectory(File directory) throws IOException {
        if (!directory.isDirectory()) {
            throw new IOException("The selected path is not a directory: " + directory.getAbsolutePath());
        }
        File[] entries = directory.listFiles(file -> file.isFile() && ASTAPRunner.isFitsFile(file));
        if (entries == null) {
            throw new IOException("Could not read directory: " + directory.getAbsolutePath());
        }
        List<File> images = new ArrayList<File>(Arrays.asList(entries));
        images.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        return images;
    }

    private boolean saveAndValidateSettings() {
        int timeout;
        double radius;
        int downsample;
        try {
            timeout = Integer.parseInt(timeoutField.getText().trim());
            radius = Double.parseDouble(radiusField.getText().trim());
            downsample = Integer.parseInt(downsampleField.getText().trim());
            if (timeout <= 0 || !Double.isFinite(radius) || radius <= 0 || downsample < 0) {
                throw new NumberFormatException("Values are outside the allowed range.");
            }
        } catch (NumberFormatException exception) {
            JOptionPane.showMessageDialog(null,
                    "Timeout and downsample must be valid integers; radius must be a number greater than 0.",
                    "Invalid settings", JOptionPane.ERROR_MESSAGE);
            return false;
        }

        String folderText = programFolderField.getText().trim();
        if (folderText.isEmpty()) {
            JOptionPane.showMessageDialog(null, "Select the ASTAP folder or executable.",
                    "ASTAP not configured", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        Path folder = Paths.get(folderText);
        File executable = ASTAPRunner.findExecutable(folder, selectedExecutable);
        if (executable == null || (!executable.canExecute() && !isWindows())) {
            JOptionPane.showMessageDialog(null,
                    "No valid ASTAP executable was found in the selected folder.",
                    "Invalid executable", JOptionPane.ERROR_MESSAGE);
            return false;
        }

        selectedExecutable = executable.getAbsolutePath();
        Prefs.set(PREF_PREFIX + "timeout", timeout);
        Prefs.set(PREF_PREFIX + "programFolder", folder.toAbsolutePath().normalize().toString());
        Prefs.set(PREF_PREFIX + "executable", selectedExecutable);
        Prefs.set(PREF_PREFIX + "radius", radius);
        Prefs.set(PREF_PREFIX + "downsample", downsample);
        Prefs.savePreferences();
        return true;
    }

    private void startSolving(List<File> files) {
        final File executable = new File(selectedExecutable);
        final int timeout = Integer.parseInt(timeoutField.getText().trim());
        final double radius = Double.parseDouble(radiusField.getText().trim());
        final int downsample = Integer.parseInt(downsampleField.getText().trim());

        setBusy(true);
        progressBar.setMaximum(files.size());
        progressBar.setValue(0);
        progressBar.setString("0 / " + files.size());
        progressBar.setVisible(true);

        new SwingWorker<List<String>, Integer>() {
            private final List<File> solved = new ArrayList<File>();

            @Override
            protected List<String> doInBackground() {
                List<String> results = new ArrayList<String>();
                int index = 0;
                for (File file : files) {
                    setProgressText("Solving " + file.getName() + " (" + (index + 1) + "/" + files.size() + ")");
                    try {
                        if (!ASTAPRunner.isFitsFile(file)) {
                            throw new IOException("The file does not have a supported FITS extension.");
                        }
                        ASTAPRunner.solve(executable, file, radius, downsample, timeout);
                        solved.add(file);
                        results.add("OK: " + file.getName());
                    } catch (IOException | TimeoutException exception) {
                        results.add("Error solving " + file.getName() + ": " + exception.getMessage());
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        results.add("Processing interrupted at " + file.getName() + ".");
                        break;
                    }
                    index++;
                    publish(index);
                }
                return results;
            }

            @Override
            protected void process(List<Integer> progress) {
                int value = progress.get(progress.size() - 1);
                progressBar.setValue(value);
                progressBar.setString(value + " / " + files.size());
            }

            @Override
            protected void done() {
                List<String> results;
                try {
                    results = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    setBusy(false);
                    IJ.handleException(exception);
                    return;
                } catch (ExecutionException exception) {
                    setBusy(false);
                    IJ.handleException(exception.getCause());
                    return;
                }
                setBusy(false);
                statusLabel.setText("Finished solving " + solved.size() + " of " + files.size() + " image(s).");
                String summary = String.join("\n", results);
                IJ.log("ASTAP Plate Solver:\n" + summary);
                int failedCount = 0;
                for (String result : results) {
                    if (!result.startsWith("OK: ")) {
                        failedCount++;
                    }
                }
                if (failedCount > 0) {
                    String imageLabel = failedCount == 1 ? "image" : "images";
                    JOptionPane.showMessageDialog(null,
                            "Could not solve " + failedCount + " " + imageLabel
                                    + ". See the ImageJ log for details.",
                            "ASTAP plate solving failed", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void setProgressText(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    private void openProjectUrl() {
        if (!Desktop.isDesktopSupported()) {
            JOptionPane.showMessageDialog(null, PROJECT_URL, "Project URL", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            Desktop.getDesktop().browse(new URI(PROJECT_URL));
        } catch (Exception exception) {
            JOptionPane.showMessageDialog(null,
                    "Could not open the project URL:\n" + PROJECT_URL,
                    "Project URL",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private static String linkText(String text) {
        return "<html><u>" + text + "</u></html>";
    }

    private static void openUpdatePage(String releaseUrl, JFrame frame) {
        if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            JOptionPane.showMessageDialog(frame,
                    "This system cannot open the release page in a browser.",
                    "Update check error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        try {
            Desktop.getDesktop().browse(URI.create(releaseUrl));
        } catch (IOException | IllegalArgumentException | UnsupportedOperationException
                 | SecurityException exception) {
            JOptionPane.showMessageDialog(frame,
                    "Could not open the release page: "
                            + (exception.getMessage() == null ? exception.toString() : exception.getMessage()),
                    "Update check error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String loadPluginVersion() {
        String version = ASTAPPlugin.class.getPackage().getImplementationVersion();
        if (version != null && !version.isBlank()) {
            return version;
        }

        Properties properties = new Properties();
        InputStream input = ASTAPPlugin.class.getResourceAsStream(
                PLUGIN_PROPERTIES);
        if (input == null) {
            throw new IllegalStateException("Could not find plugin version metadata");
        }
        try (InputStream resource = input) {
            properties.load(resource);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load the plugin version", exception);
        }
        version = properties.getProperty("plugin.version");
        if (version == null || version.isBlank()) {
            throw new IllegalStateException("The plugin version is missing");
        }
        return version;
    }

    private static String loadPluginUrl() {
        Properties properties = new Properties();
        InputStream input = ASTAPPlugin.class.getResourceAsStream(
                PLUGIN_PROPERTIES);
        if (input == null) {
            throw new IllegalStateException("Could not find plugin URL metadata");
        }
        try (InputStream resource = input) {
            properties.load(resource);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load the plugin URL", exception);
        }
        String url = properties.getProperty("plugin.url");
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("The plugin URL is missing");
        }
        return url;
    }

    private void setBusy(boolean busy) {
        loadButton.setEnabled(!busy);
        importButton.setEnabled(!busy);
        if (!busy) {
            progressBar.setValue(0);
            progressBar.setString("Ready");
        }
    }

    private boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }
}
