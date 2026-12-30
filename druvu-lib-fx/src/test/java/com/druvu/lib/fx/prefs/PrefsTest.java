package com.druvu.lib.fx.prefs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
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

    /**
     * 400 holdings of four values each cost one write, not 1,600. The file is absent at the start, so a write before
     * the end would be seen at once.
     */
    @Test
    public void saveOnceWritesNothingBeforeItsEndAndEverythingThen() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);

            prefs.saveOnce(() -> {
                for (int holding = 0; holding < 400; holding++) {
                    prefs.put("assets." + holding + ".name", "Holding " + holding);
                    prefs.putInt("assets." + holding + ".units", holding);
                    prefs.putDouble("assets." + holding + ".price", 1.5);
                    prefs.putBoolean("assets." + holding + ".listed", true);
                    assertThat(file).as("the file after holding %d", holding).doesNotExist();
                }
                assertThat(prefs.getInt("assets.399.units", -1))
                        .as("a value put, read before the end")
                        .isEqualTo(399);
            });

            final Prefs reloaded = new Prefs(file);
            assertThat(reloaded.keys()).hasSize(1600);
            assertThat(reloaded.get("assets.399.name", "")).isEqualTo("Holding 399");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void saveOnceHoldsBackARemoveToo() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);
            prefs.put("kept", "1");
            prefs.put("removed", "2");

            prefs.saveOnce(() -> {
                prefs.remove("removed");
                assertThat(prefs.contains("removed")).isFalse();
                assertThat(new Prefs(file).contains("removed"))
                        .as("the file before the end")
                        .isTrue();
            });

            assertThat(new Prefs(file).keys()).containsExactly("kept");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * The file is taken away first: a write would bring it back. Reading, and removing what is not there, change
     * nothing.
     */
    @Test
    public void saveOnceWritesNothingWhenNothingChanged() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);
            prefs.put("theme", "DRACULA");
            Files.delete(file);

            prefs.saveOnce(() -> {
                prefs.get("theme", "");
                prefs.remove("never-there");
            });

            assertThat(file).doesNotExist();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    @Test
    public void afterSaveOnceEveryPutWritesAtOnceAgain() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);
            prefs.saveOnce(() -> prefs.put("together", "1"));

            prefs.put("alone", "2");

            assertThat(new Prefs(file).keys()).containsExactlyInAnyOrder("together", "alone");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /**
     * What was changed before the failure is saved, the failure reaches the caller, and the store goes on as before.
     */
    @Test
    public void saveOnceSavesWhatChangedBeforeAFailure() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);
            final IllegalStateException failure = new IllegalStateException("the third holding has no name");

            assertThatThrownBy(() -> prefs.saveOnce(() -> {
                        prefs.put("first", "1");
                        prefs.put("second", "2");
                        throw failure;
                    }))
                    .isSameAs(failure);

            assertThat(failure.getSuppressed()).isEmpty();
            assertThat(new Prefs(file).keys()).containsExactlyInAnyOrder("first", "second");
            prefs.put("after", "3");
            assertThat(new Prefs(file).contains("after")).isTrue();
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** A call inside another joins it: the file is written when the outermost one ends. */
    @Test
    public void aNestedSaveOnceWaitsForTheOutermost() throws IOException {
        final Path file = absentFile();
        try {
            final Prefs prefs = new Prefs(file);

            prefs.saveOnce(() -> {
                prefs.put("outer", "1");
                prefs.saveOnce(() -> prefs.put("inner", "2"));
                assertThat(file).as("the file after the inner call").doesNotExist();
                prefs.put("outer.after", "3");
                assertThat(file)
                        .as("the file after a put that follows the inner call")
                        .doesNotExist();
            });

            assertThat(new Prefs(file).keys()).containsExactlyInAnyOrder("outer", "inner", "outer.after");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    /** The values stay in memory, and the next save takes them along: here one that changes nothing itself. */
    @Test
    public void aSaveOnceThatCannotWriteThrowsAndKeepsTheValuesForTheNextSave() throws IOException {
        final Path inTheWay = Files.createTempFile("druvu-prefs", ".not-a-folder");
        final Path file = inTheWay.resolve("preferences.properties");
        try {
            final Prefs prefs = new Prefs(file);

            assertThatThrownBy(() -> prefs.saveOnce(() -> prefs.put("theme", "DRACULA")))
                    .isInstanceOf(UncheckedIOException.class)
                    .hasMessageContaining("Could not write preferences");
            assertThat(prefs.get("theme", "")).isEqualTo("DRACULA");

            Files.delete(inTheWay);
            prefs.saveOnce(() -> {});

            assertThat(new Prefs(file).get("theme", "")).isEqualTo("DRACULA");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(inTheWay);
        }
    }

    /** The caller hears of its own failure first; the save's rides along, as a close's does in try-with-resources. */
    @Test
    public void whenTheChangesAndTheSaveBothFailTheChangesFailureIsThrown() throws IOException {
        final Path inTheWay = Files.createTempFile("druvu-prefs", ".not-a-folder");
        try {
            final Prefs prefs = new Prefs(inTheWay.resolve("preferences.properties"));
            final IllegalStateException failure = new IllegalStateException("the second holding has no name");

            assertThatThrownBy(() -> prefs.saveOnce(() -> {
                        prefs.put("first", "1");
                        throw failure;
                    }))
                    .isSameAs(failure);

            assertThat(failure.getSuppressed()).singleElement().isInstanceOf(UncheckedIOException.class);
        } finally {
            Files.deleteIfExists(inTheWay);
        }
    }

    /** A file that is not there yet, as on a fresh install: its appearing shows a write. */
    private static Path absentFile() throws IOException {
        final Path file = Files.createTempFile("druvu-prefs", ".properties");
        Files.delete(file);
        return file;
    }
}
