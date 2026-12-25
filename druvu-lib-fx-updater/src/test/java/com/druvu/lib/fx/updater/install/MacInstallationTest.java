package com.druvu.lib.fx.updater.install;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.updater.Installed;
import java.io.IOException;
import java.lang.module.ModuleDescriptor.Version;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.testng.SkipException;
import org.testng.annotations.Test;

/**
 * The macOS step on a real disk image: the downloaded image is mounted once, and the user sees it in Finder.
 *
 * <p>Opt-in with {@code -Ddruvu.test.diskImages=true}: it mounts an image and Finder opens a window on it, which a
 * routine build should not do on a developer's desktop.
 */
public class MacInstallationTest {

    private static final String OPT_IN = "druvu.test.diskImages";
    private static final Pattern WHOLE_DISK = Pattern.compile("^(/dev/disk\\d+)\\s", Pattern.MULTILINE);
    private static final Duration SETTLE = Duration.ofSeconds(5);
    private static final Duration POLL = Duration.ofMillis(250);

    @Test
    public void theDownloadedImageIsMountedOnce() throws IOException {
        requireMacAndOptIn();
        Path folder = Files.createTempDirectory("mac-installation-test");
        Path image = diskImage(folder);
        try {
            Installed installed = new MacInstallation(Path.of("/Applications/Letterblade.app"), 7)
                    .apply(image, Version.parse("1.2.0"));

            assertThat(installed).isInstanceOf(Installed.ManualSteps.class);
            assertThat(mostAttachmentsWithin(SETTLE, folder))
                    .as("disks attached from the image")
                    .isEqualTo(1);
        } finally {
            for (String disk : attachmentsOf(folder)) {
                Shell.run(List.of("hdiutil", "detach", "-force", disk));
            }
        }
    }

    /** A small read-only image, as the installers publish, with a volume name no real app uses. */
    private static Path diskImage(Path folder) throws IOException {
        Path content = Files.createDirectory(folder.resolve("content"));
        Files.writeString(content.resolve("readme.txt"), "a test volume");
        Path image = folder.resolve("druvu-update-Test.dmg");
        Shell.run(List.of(
                "hdiutil",
                "create",
                "-quiet",
                "-volname",
                "DruvuUpdaterTest",
                "-srcfolder",
                content.toString(),
                "-format",
                "UDZO",
                image.toString()));
        return image;
    }

    /**
     * Watches the attachments for a while and returns the most seen at once. A mount started through {@code open}
     * happens after the command returns, about a second later, so a count taken right away would miss it.
     */
    private static int mostAttachmentsWithin(Duration watch, Path folder) throws IOException {
        int most = 0;
        Instant end = Instant.now().plus(watch);
        while (Instant.now().isBefore(end)) {
            most = Math.max(most, attachmentsOf(folder).size());
            pause();
        }
        return most;
    }

    private static void pause() throws IOException {
        try {
            Thread.sleep(POLL.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while watching the attachments", e);
        }
    }

    /**
     * The whole-disk device of every image attached from a file in the folder. {@code hdiutil info} prints one section
     * per attached image, each with its file's path and its devices.
     */
    private static List<String> attachmentsOf(Path folder) throws IOException {
        String marker = folder.getFileName().toString();
        List<String> disks = new ArrayList<>();
        for (String section : Shell.run(List.of("hdiutil", "info")).split("=+\n")) {
            Matcher disk = WHOLE_DISK.matcher(section);
            if (section.contains("image-path") && section.contains(marker) && disk.find()) {
                disks.add(disk.group(1));
            }
        }
        return disks;
    }

    private static void requireMacAndOptIn() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
            throw new SkipException("needs macOS");
        }
        if (!Boolean.getBoolean(OPT_IN)) {
            throw new SkipException("mounts a disk image and opens Finder: run with -D" + OPT_IN + "=true");
        }
    }
}
