package com.pdftransformer;

import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.ArrayList;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;

public class HtmlToPdfSwingApp extends JFrame{


/**
 * HtmlToPdfSwingApp
 * -----------------
 * A Swing desktop app that lets the user choose:
 *   1) A SINGLE .html file, or
 *   2) MULTIPLE .html files
 * ...then choose a destination folder, and converts each HTML file
 * to an individual PDF (same base filename, .pdf extension) in that folder.
 *
 * Libraries used (add to your Maven pom.xml):
 *
 * <dependency>
 *     <groupId>com.openhtmltopdf</groupId>
 *     <artifactId>openhtmltopdf-pdfbox</artifactId>
 *     <version>1.0.10</version>
 * </dependency>
 * <dependency>
 *     <groupId>org.jsoup</groupId>
 *     <artifactId>jsoup</artifactId>
 *     <version>1.17.2</version>
 * </dependency>
 */


    private final JTextArea logArea = new JTextArea();
    private final JButton selectSingleBtn = new JButton("Convert Single HTML File");
    private final JButton selectMultipleBtn = new JButton("Convert Multiple HTML Files");
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel statusLabel = new JLabel("Ready.");

    public HtmlToPdfSwingApp() {
        super("HTML to PDF Converter - NexGen Prints");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(650, 450);
        setLocationRelativeTo(null);
        initUI();
    }

    private void initUI() {
        JPanel topPanel = new JPanel(new FlowLayout());
        selectSingleBtn.addActionListener(e -> onSelectSingle());
        selectMultipleBtn.addActionListener(e -> onSelectMultiple());
        topPanel.add(selectSingleBtn);
        topPanel.add(selectMultipleBtn);

        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scrollPane = new JScrollPane(logArea);

        progressBar.setStringPainted(true);

        JPanel bottomPanel = new JPanel(new BorderLayout());
        bottomPanel.add(progressBar, BorderLayout.NORTH);
        bottomPanel.add(statusLabel, BorderLayout.SOUTH);

        setLayout(new BorderLayout());
        add(topPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);
    }

    // ---------------------------------------------------------------
    // Single file selection flow
    // ---------------------------------------------------------------
    private void onSelectSingle() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select HTML File");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("HTML Files (*.html, *.htm)", "html", "htm"));
        chooser.setMultiSelectionEnabled(false);

        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File selectedFile = chooser.getSelectedFile();
        File destFolder = chooseDestinationFolder();
        if (destFolder == null) {
            return;
        }

        List<File> files = new ArrayList<>();
        files.add(selectedFile);
        runConversion(files, destFolder);
    }

    // ---------------------------------------------------------------
    // Multiple file selection flow
    // ---------------------------------------------------------------
    private void onSelectMultiple() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select HTML Files (Ctrl/Shift Click for multiple)");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("HTML Files (*.html, *.htm)", "html", "htm"));
        chooser.setMultiSelectionEnabled(true);

        int result = chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File[] selectedFiles = chooser.getSelectedFiles();
        if (selectedFiles == null || selectedFiles.length == 0) {
            return;
        }

        File destFolder = chooseDestinationFolder();
        if (destFolder == null) {
            return;
        }

        List<File> files = new ArrayList<>();
        for (File f : selectedFiles) {
            files.add(f);
        }
        runConversion(files, destFolder);
    }

    // ---------------------------------------------------------------
    // Destination folder chooser
    // ---------------------------------------------------------------
    private File chooseDestinationFolder() {
        JFileChooser folderChooser = new JFileChooser();
        folderChooser.setDialogTitle("Select Destination Folder for PDFs");
        folderChooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        folderChooser.setAcceptAllFileFilterUsed(false);

        int result = folderChooser.showSaveDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        return folderChooser.getSelectedFile();
    }

    // ---------------------------------------------------------------
    // Runs conversion in background thread (keeps UI responsive)
    // ---------------------------------------------------------------
    private void runConversion(List<File> htmlFiles, File destFolder) {
        selectSingleBtn.setEnabled(false);
        selectMultipleBtn.setEnabled(false);
        logArea.setText("");
        progressBar.setMinimum(0);
        progressBar.setMaximum(htmlFiles.size());
        progressBar.setValue(0);

        SwingWorker<Void, String> worker = new SwingWorker<Void, String>() {
            int successCount = 0;
            int failCount = 0;

            @Override
            protected Void doInBackground() {
                int index = 0;
                for (File htmlFile : htmlFiles) {
                    index++;
                    String baseName = stripExtension(htmlFile.getName());
                    File outputPdf = new File(destFolder, baseName + ".pdf");

                    publish("Converting: " + htmlFile.getName() + " -> " + outputPdf.getName());
                    try {
                        convertHtmlToPdf(htmlFile, outputPdf);
                        publish("  SUCCESS: " + outputPdf.getAbsolutePath());
                        successCount++;
                    } catch (Exception ex) {
                        publish("  FAILED: " + htmlFile.getName() + " -> " + ex.getMessage());
                        failCount++;
                    }
                    setProgress((index * 100) / htmlFiles.size());
                    final int currentIndex = index;
                    SwingUtilities.invokeLater(() -> progressBar.setValue(currentIndex));
                }
                return null;
            }

            @Override
            protected void process(List<String> chunks) {
                for (String line : chunks) {
                    logArea.append(line + "\n");
                }
            }

            @Override
            protected void done() {
                selectSingleBtn.setEnabled(true);
                selectMultipleBtn.setEnabled(true);
                statusLabel.setText("Done. Success: " + successCount + ", Failed: " + failCount);
                JOptionPane.showMessageDialog(HtmlToPdfSwingApp.this,
                        "Conversion complete.\nSuccess: " + successCount + "\nFailed: " + failCount +
                                "\nDestination: " + destFolder.getAbsolutePath(),
                        "Conversion Result",
                        failCount == 0 ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
            }
        };

        worker.execute();
    }

    // ---------------------------------------------------------------
    // Core conversion logic: HTML file -> PDF file
    // ---------------------------------------------------------------
    private static void convertHtmlToPdf(File htmlFile, File outputPdf) throws Exception {
        // Read raw HTML (handles fragments too, e.g. files with only <p> tags, no <html>/<body>)
        String rawHtml = new String(Files.readAllBytes(htmlFile.toPath()), StandardCharsets.UTF_8);

        // Use Jsoup to fix malformed markup, resolve named entities (&nbsp;, &rsquo;, etc.)
        // and convert to strict XHTML, which openhtmltopdf's XML parser requires.
        Document doc = Jsoup.parse(rawHtml);
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml);
        doc.outputSettings().escapeMode(Entities.EscapeMode.xhtml);
        doc.outputSettings().prettyPrint(false);

        // Ensure a proper <html><head><meta charset></head><body>...</body></html> structure
        // Jsoup.parse already wraps fragments in <html><head></head><body>...</body></html>
        String xhtml = doc.html();

        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outputPdf))) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            // Base URI lets relative links/images resolve against the source file's folder
            builder.withHtmlContent(xhtml, htmlFile.getParentFile() != null
                    ? htmlFile.getParentFile().toURI().toString()
                    : null);
            builder.toStream(os);
            builder.run();
        }
    }

    private static String stripExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return (dotIndex == -1) ? fileName : fileName.substring(0, dotIndex);
    }

    // ---------------------------------------------------------------
    // Entry point
    // ---------------------------------------------------------------
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            HtmlToPdfSwingApp app = new HtmlToPdfSwingApp();
            app.setVisible(true);
        });
    }
}