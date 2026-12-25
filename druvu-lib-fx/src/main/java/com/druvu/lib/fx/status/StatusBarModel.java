package com.druvu.lib.fx.status;

import com.druvu.lib.fx.bus.Delivery;
import com.druvu.lib.fx.bus.FxBus;
import com.druvu.lib.fx.bus.Subscription;
import com.druvu.lib.fx.exec.TaskEvent;
import java.util.HashSet;
import java.util.Set;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;

/**
 * Observable status-bar state derived from {@link TaskEvent}s on the bus: how many tasks are running, whether any are,
 * and a one-line description of the latest activity. An app binds a status bar's labels/spinner to these properties -
 * no polling, no threading in the view.
 *
 * <p>Subscribes with {@link Delivery#FX}, so every update lands on the JavaFX thread and the properties are safe to
 * bind directly. Construct after the toolkit is started; {@link #close()} to detach from the bus (e.g. in
 * {@code Application.stop()}).
 */
public final class StatusBarModel implements AutoCloseable {

    private final ReadOnlyIntegerWrapper runningTasks = new ReadOnlyIntegerWrapper(this, "runningTasks", 0);
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper(this, "busy", false);
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper(this, "message", "");
    private final ReadOnlyBooleanWrapper progressing = new ReadOnlyBooleanWrapper(this, "progressing", false);
    private final ReadOnlyDoubleWrapper progress = new ReadOnlyDoubleWrapper(this, "progress", -1);
    /** The task whose progress is shown; the bar goes once it ends. */
    private long progressingTask = -1;

    /**
     * The tasks seen starting and not yet ending. An app that builds its status bar after kicking off a startup load
     * gets the end of a task this model never saw start: by id that end takes away nothing, where a bare count went
     * below zero or lost a task still running.
     */
    private final Set<Long> running = new HashSet<>();

    private final Subscription subscription;

    /**
     * Starts observing {@link TaskEvent}s published on the given bus.
     *
     * @param bus the event bus {@link com.druvu.lib.fx.exec.FxExec} publishes task events on
     */
    public StatusBarModel(FxBus bus) {
        this.subscription = bus.subscribe(TaskEvent.class, Delivery.FX, this::onEvent);
    }

    private void onEvent(TaskEvent event) {
        switch (event) {
            case TaskEvent.Started s -> {
                running.add(s.id());
                message.set("running: " + s.title());
            }
            case TaskEvent.Progressed p -> {
                progressingTask = p.id();
                progress.set(p.fraction());
                progressing.set(true);
            }
            case TaskEvent.Finished f -> {
                running.remove(f.id());
                endProgress(f.id());
                message.set("done: " + f.title());
            }
            case TaskEvent.Failed x -> {
                running.remove(x.id());
                endProgress(x.id());
                message.set("failed: " + x.title());
            }
        }
        runningTasks.set(running.size());
        busy.set(!running.isEmpty());
    }

    /** @return number of tasks currently running; never negative, even if the model was built mid-flight. */
    public ReadOnlyIntegerProperty runningTasksProperty() {
        return runningTasks.getReadOnlyProperty();
    }

    /** @return {@code true} while at least one task is running. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** @return one-line description of the most recent task transition. */
    public ReadOnlyStringProperty messageProperty() {
        return message.getReadOnlyProperty();
    }

    /**
     * @return {@code true} while a task reports its progress, from its first report until it ends; bind a progress
     *     bar's visibility to it
     */
    public ReadOnlyBooleanProperty progressingProperty() {
        return progressing.getReadOnlyProperty();
    }

    /**
     * @return the progress of the task that reports it, from 0 to 1, or {@code -1} while that task cannot tell -
     *     exactly what a {@code ProgressBar} shows as indeterminate; bind the bar's progress to it
     */
    public ReadOnlyDoubleProperty progressProperty() {
        return progress.getReadOnlyProperty();
    }

    private void endProgress(long taskId) {
        if (taskId == progressingTask) {
            progressingTask = -1;
            progressing.set(false);
            progress.set(-1);
        }
    }

    /** Detaches from the bus. Idempotent. */
    @Override
    public void close() {
        subscription.close();
    }
}
