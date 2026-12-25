package com.druvu.lib.fx.prefs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import org.testng.SkipException;
import org.testng.annotations.Test;

public class PrefsTest {

    @Test
    public void writesThroughAndReloadsTypedValues() throws IOException {
        final Path file = Files.createTempFile("druvu-prefs", ".properties");
        Files.delete(file); // start from absent, as a fresh install would
        try {
            final Prefs prefs = new Prefs(file);
            prefs.put("app", "market-watch");
            prefs.putInt("count", 42);
            prefs.putDouble("ratio", 0.65);
            prefs.putBoolean("dark", true);

            assertThat(Files.exists(file)).isTrue(); // write-through persisted immediately

            final Prefs reloaded = new Prefs(file); // a fresh store over the same file
            assertThat(reloaded.get("app", "")).isEqualTo("market-watch");
            assertThat(reloaded.getInt("count", 0)).isEqualTo(42);
            assertThat(reloaded.getDouble("ratio", 0)).isEqualTo(0.65);
            assertThat(reloaded.getBoolean("dark", false)).isTrue();
            assertThat(reloaded.contains("app")).isTrue();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void returnsDefaultsForMissingOrMalformedAndRemoves() throws IOException {
        final Path file = Files.createTempFile("druvu-prefs", ".properties");
        try {
            final Prefs prefs = new Prefs(file);
            assertThat(prefs.get("missing", "fallback")).isEqualTo("fallback");
            assertThat(prefs.getInt("missing", 7)).isEqualTo(7);

            prefs.put("bad", "not-a-number");
            assertThat(prefs.getInt("bad", 7)).isEqualTo(7); // malformed -> default
            assertThat(prefs.getDouble("bad", 1.5)).isEqualTo(1.5);

            prefs.remove("bad");
            assertThat(prefs.contains("bad")).isFalse();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void keysAreASnapshotSafeToRemoveFrom() throws IOException {
        final Path file = Files.createTempFile("druvu-prefs", ".properties");
        try {
            final Prefs prefs = new Prefs(file);
            prefs.put("profiles.a.name", "A");
            prefs.put("profiles.a.provider", "simulation");
            prefs.put("theme", "DRACULA");

            prefs.keys().stream().filter(key -> key.startsWith("profiles.a.")).forEach(prefs::remove);

            assertThat(prefs.keys()).containsExactly("theme");
            assertThat(new Prefs(file).keys()).containsExactly("theme");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * A reader - the next run of the app, or the window-geometry check in CI - finds the old file or the new one, never
     * an emptied or half-written one, however often the store saves. An in-place write empties the file first: CI read
     * it in that gap (2026-12-25), and a crash there would lose every preference.
     */
    @Test
    public void aReaderNeverSeesAHalfWrittenFile() throws Exception {
        final Path file = Files.createTempFile("druvu-prefs", ".properties");
        try {
            final Prefs writer = new Prefs(file);
            writer.put("window.x", "210");
            final AtomicBoolean stop = new AtomicBoolean();
            final Thread saver = Thread.ofPlatform().start(() -> {
                int save = 0;
                while (!stop.get()) {
                    writer.putInt("saves", save++);
                }
            });
            try {
                for (int read = 0; read < 2000; read++) {
                    assertThat(new Prefs(file).get("window.x", "missing"))
                            .as("read %d", read)
                            .isEqualTo("210");
                }
            } finally {
                stop.set(true);
                saver.join();
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** Preferences kept elsewhere (a synced folder) and linked here: a save goes to that file, not over the link. */
    @Test
    public void aLinkedFileStaysALink() throws IOException {
        final Path folder = Files.createTempDirectory("druvu-prefs");
        final Path real = Files.writeString(folder.resolve("real.properties"), "theme=NORD_DARK\n");
        final Path link = folder.resolve("preferences.properties");
        try {
            Files.createSymbolicLink(link, real);
        } catch (IOException | UnsupportedOperationException notHere) {
            throw new SkipException("no symbolic links here: " + notHere);
        }

        new Prefs(link).put("theme", "DRACULA");

        assertThat(link).isSymbolicLink();
        assertThat(new Prefs(real).get("theme", "")).isEqualTo("DRACULA");
    }
}
