package com.druvu.lib.fx.prefs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;

/**
 * A small, human-editable key/value preference store backed by a {@code .properties} file - the same plain-text spirit
 * as JConsole Booster's config files, no JSON or database. Values are written through to disk on every mutation, so a
 * set value is a saved value; {@link #saveOnce} writes many together. Each save replaces the file in one step: a
 * reader, or a crash in the middle of a save, finds the old file or the new one, never an emptied or half-written one.
 *
 * <p>Not thread-safe: use from a single thread (typically the JavaFX thread).
 */
public final class Prefs {

    private final Path file;
    private final Properties properties = new Properties();

    /** Whether a {@link #saveOnce} is running, which holds every save back until it ends. */
    private boolean savingOnce;

    /** Whether a value was put or removed since the last save that succeeded. */
    private boolean unsaved;

    /**
     * Opens (and loads, if present) a preference file at the given path.
     *
     * @param file the {@code .properties} file to back this store
     */
    public Prefs(Path file) {
        this.file = Objects.requireNonNull(file, "file");
        load();
    }

    /** Opens {@code preferences.properties} inside the given app home. */
    public static Prefs in(AppHome home) {
        return new Prefs(home.file("preferences.properties"));
    }

    public String get(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }

    public void put(String key, String value) {
        properties.setProperty(key, value);
        changed();
    }

    public int getInt(String key, int defaultValue) {
        return parseOr(properties.getProperty(key), defaultValue, Integer::parseInt);
    }

    public void putInt(String key, int value) {
        put(key, Integer.toString(value));
    }

    public double getDouble(String key, double defaultValue) {
        return parseOr(properties.getProperty(key), defaultValue, Double::parseDouble);
    }

    public void putDouble(String key, double value) {
        put(key, Double.toString(value));
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        final String value = properties.getProperty(key);
        return value == null ? defaultValue : Boolean.parseBoolean(value);
    }

    public void putBoolean(String key, boolean value) {
        put(key, Boolean.toString(value));
    }

    public boolean contains(String key) {
        return properties.containsKey(key);
    }

    /** @return every stored key, as a snapshot - removing keys while iterating it is safe */
    public Set<String> keys() {
        return properties.stringPropertyNames();
    }

    public void remove(String key) {
        if (properties.remove(key) != null) {
            changed();
        }
    }

    /**
     * Runs several changes and writes the file once, when they are done. Every {@code put} and {@code remove} in
     * {@code changes} changes memory only, and a {@code get} reads what they left there. Use it where many values
     * change together: a thousand writes of the file take seconds.
     *
     * <ul>
     *   <li>Nothing is written when nothing was put or removed since the last write that succeeded.
     *   <li>When {@code changes} throws, what was changed until then is written, and the exception goes on to the
     *       caller.
     *   <li>A call inside {@code changes} joins it: the file is written when the outermost call ends.
     *   <li>When the write fails, its {@link UncheckedIOException} is thrown as from {@code put}; where {@code changes}
     *       threw too, that exception is thrown and carries the write's as suppressed. The values stay in memory, and
     *       the next save takes them along.
     *   <li>Until the write the file keeps what it had: a crash on the way loses these changes and no others.
     * </ul>
     *
     * @param changes what to put and remove, through this store
     */
    public void saveOnce(Runnable changes) {
        if (savingOnce) {
            changes.run(); // the outermost call saves
            return;
        }
        savingOnce = true;
        try {
            changes.run();
        } catch (RuntimeException | Error failed) {
            try {
                endSavingOnce();
            } catch (UncheckedIOException notSaved) {
                failed.addSuppressed(notSaved); // the caller hears of its own failure first
            }
            throw failed;
        }
        endSavingOnce();
    }

    private void endSavingOnce() {
        savingOnce = false;
        if (unsaved) {
            save();
        }
    }

    private void changed() {
        unsaved = true;
        if (!savingOnce) {
            save();
        }
    }

    private interface Parser<T> {
        T parse(String s);
    }

    private static <T> T parseOr(String value, T defaultValue, Parser<T> parser) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return parser.parse(value.trim());
        } catch (NumberFormatException malformed) {
            return defaultValue;
        }
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try (var reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read preferences: " + file, e);
        }
    }

    private void save() {
        try {
            // A linked file is saved where it really is; moving over the link would cut it.
            final Path target = Files.exists(file) ? file.toRealPath() : file.toAbsolutePath();
            final Path folder = Objects.requireNonNull(target.getParent(), () -> "No folder for preferences: " + file);
            final Path name =
                    Objects.requireNonNull(target.getFileName(), () -> "No file name for preferences: " + file);
            Files.createDirectories(folder);
            // Written beside the file, then moved over it: writing in place would empty the file first.
            final Path next = Files.createTempFile(folder, name.toString(), ".tmp");
            try {
                try (var writer = Files.newBufferedWriter(next)) {
                    properties.store(writer, "druvu-lib-fx preferences");
                }
                moveOver(next, target);
            } finally {
                Files.deleteIfExists(next); // left only when the write or the move failed
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write preferences: " + file, e);
        }
        unsaved = false;
    }

    /** Replaces the target in one step where the file system can, else with a plain replacing move. */
    private static void moveOver(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException notOnThisFileSystem) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
