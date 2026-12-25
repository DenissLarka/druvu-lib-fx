package com.druvu.lib.fx.internal;

import com.druvu.lib.fx.util.Debounce;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javafx.util.Duration;

/**
 * A save that waits for a burst of changes to end, so a window drag or a divider drag costs one write, and that a quit
 * does not lose: a save still waiting when the JVM ends is done then. {@link javafx.application.Platform#exit()} runs
 * no more timers and hides no window, so the wait alone lost the last change before every quit from a menu.
 *
 * <p>FX thread only, except the save on quit, which runs on the JVM's shutdown thread. The FX thread has ended by then,
 * or stands in {@code System.exit}. Only a kill from outside finds it still at work, so that save is best effort.
 *
 * @author Deniss Larka <br>
 *     on 25 Dec 2026
 */
public final class DelayedSave {

    private static final System.Logger LOG = System.getLogger(DelayedSave.class.getName());

    private static final Set<DelayedSave> WAITING = ConcurrentHashMap.newKeySet();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(DelayedSave::saveAllWaiting, "druvu-save-on-quit"));
    }

    private final Runnable save;
    private final Debounce delay;

    public DelayedSave(Duration delay, Runnable save) {
        this.save = Objects.requireNonNull(save, "save");
        this.delay = new Debounce(delay, this::saveNow);
    }

    /** Something changed: saves once the delay passes with no further change, or on the quit if that comes first. */
    public void changed() {
        WAITING.add(this);
        delay.trigger();
    }

    /** Saves at once; nothing is left waiting. */
    public void saveNow() {
        delay.cancel();
        WAITING.remove(this);
        save.run();
    }

    private static void saveAllWaiting() {
        for (DelayedSave waiting : WAITING) {
            try {
                waiting.save.run();
            } catch (RuntimeException failed) {
                // One save that fails must not cost the others theirs.
                LOG.log(System.Logger.Level.WARNING, "A last save on quit failed", failed);
            }
        }
    }
}
