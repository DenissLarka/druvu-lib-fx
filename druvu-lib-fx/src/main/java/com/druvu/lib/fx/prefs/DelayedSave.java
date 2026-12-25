package com.druvu.lib.fx.prefs;

import com.druvu.lib.fx.util.Debounce;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javafx.util.Duration;

/**
 * A save that waits for a burst of changes to end, so a window drag or a divider drag costs one write, and that a quit
 * does not lose. Call {@link #changed()} on every change:
 *
 * <pre>{@code
 * DelayedSave save = new DelayedSave(() -> prefs.putDouble("divider", pane.getDividerPosition()));
 * pane.dividerPositionProperty().addListener(observable -> save.changed());
 * }</pre>
 *
 * <p>A save still waiting when the app quits is done then: on {@link javafx.application.Platform#exit()} (the Quit
 * menu, Cmd+Q), on {@code System.exit}, after the last window closed. A timer alone, such as
 * {@link com.druvu.lib.fx.util.Debounce}, loses it: the quit stops all timers. A normal kill from outside may find the
 * FX thread still at work, so that save is best effort. A crash or a forced kill saves nothing.
 *
 * <p>The save on quit runs on the JVM's shutdown thread, and the quit waits for it. So the save must
 *
 * <ul>
 *   <li><b>never wait for the FX thread</b>, which has ended by then: the app would never end. Reading a control's
 *       value is fine;
 *   <li>be short.
 * </ul>
 *
 * <p>Several waiting saves run one after the other, and one that fails does not stop the next. Its warning may miss the
 * app's log file, which closes in the same moment.
 *
 * <p>Everything else is for the FX thread only.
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

    /** Long enough to fold a drag into one write, too short to notice. */
    private static final Duration DEFAULT_DELAY = Duration.millis(300);

    private final Runnable save;
    private final Debounce delay;

    /** A save that waits until nothing has changed for 300 ms. */
    public DelayedSave(Runnable save) {
        this(DEFAULT_DELAY, save);
    }

    /** As {@link #DelayedSave(Runnable)}, with a wait of its own. */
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
