package com.druvu.lib.fx.dock;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.FxTestToolkit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.animation.Animation;
import javafx.event.Event;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.testng.SkipException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** Covers a panel dragged by its title bar: which panes take part, and what the drop marker does meanwhile. */
public class DockDragTest {

    private final DockWindows windows = new DockWindows();

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @AfterMethod
    public void closeWindows() throws InterruptedException {
        windows.close();
    }

    /**
     * The marker's dashed border moves. Upstream started that animation with the pane and never stopped it, so a window
     * with a dock drew 120 frames a second for as long as it was open (2 % of a core on the mac, measured 2026-12-25).
     */
    @Test
    public void theDropMarkerIsAnimatedOnlyWhileItShows() throws InterruptedException {
        final DockWorkspace w = shownWorkspace();
        try {
            assertThat(markerAnimation(w)).as("no drag yet").isEqualTo(Animation.Status.STOPPED);

            final TitleBarDrag drag = TitleBarDrag.start(w.orders).to(TitleBarDrag.on(w.pane, 0.5, 0.5));
            assertThat(markerAnimation(w)).as("over the pane").isEqualTo(Animation.Status.RUNNING);

            drag.drop(TitleBarDrag.on(w.pane, 0.5, 0.5));
            assertThat(markerAnimation(w)).as("after the drop").isEqualTo(Animation.Status.STOPPED);
        } finally {
            FxTestToolkit.runOnFx(w::dispose);
        }
    }

    /** A sign-out and sign-in builds a new pane; a drag there died on the old one, which has no window any more. */
    @Test
    public void aPaneTakenOutOfItsWindowDoesNotBreakTheNextDrag() throws InterruptedException {
        final DockWorkspace old = shownWorkspace();
        final DockWorkspace current = shownWorkspace();
        try {
            FxTestToolkit.runOnFx(() -> old.stage.setScene(new Scene(new StackPane())));

            TitleBarDrag.start(current.orders).drop(TitleBarDrag.on(current.pane, 0.5, 0.03));

            assertThat(FxTestToolkit.call(current.orders::isDocked)).isTrue();
        } finally {
            FxTestToolkit.runOnFx(old::dispose);
            FxTestToolkit.runOnFx(current::dispose);
        }
    }

    /** The list is static: a pane that stayed in it would never be freed, and a hidden window takes no drop. */
    @Test
    public void aPaneIsListedForDragsOnlyWhileItsWindowShows() throws InterruptedException {
        final DockWorkspace w = FxTestToolkit.call(DockWorkspace::new);
        try {
            assertThat(DockPane.dockPanes).as("built").doesNotContain(w.pane);
            FxTestToolkit.runOnFx(w::show);
            assertThat(DockPane.dockPanes).as("shown").containsOnlyOnce(w.pane);
            FxTestToolkit.runOnFx(w.stage::hide);
            assertThat(DockPane.dockPanes).as("window closed").doesNotContain(w.pane);
            FxTestToolkit.runOnFx(w.stage::show);
            assertThat(DockPane.dockPanes).as("shown again").containsOnlyOnce(w.pane);
            FxTestToolkit.runOnFx(() -> w.stage.setScene(new Scene(new StackPane())));
            assertThat(DockPane.dockPanes).as("another scene in its window").doesNotContain(w.pane);
        } finally {
            FxTestToolkit.runOnFx(w::dispose);
        }
    }

    /** Upstream asked every window: both showed their marker, and the panel ended up docked in both. */
    @Test
    public void ofTwoWindowsOnTopOfEachOtherTheFrontOneTakesTheDrop() throws InterruptedException {
        final DockPane back = windows.shownPane("a", "b");
        final DockPane front = windows.shownPane("c", "d");
        final DockNode a = windows.panel(0);
        TitleBarDrag.start(a).drop(TitleBarDrag.on(front, 0.5, 0.03));
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(front))).containsExactly("a", "c", "d");
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(back))).containsExactly("b");
        assertThat(TitleBarDrag.popupsShowing()).isZero();
    }

    /** JavaFX does not say which window is in front; the one focused last is the best it offers. */
    @Test
    public void theFocusedWindowCountsAsTheFrontOne() throws InterruptedException {
        final DockPane first = windows.shownPane("a", "b");
        final DockPane second = windows.shownPane("c", "d");
        FxTestToolkit.runOnFx(() -> windows.stages.get(0).requestFocus());
        Thread.sleep(300);
        if (!FxTestToolkit.call(() -> windows.stages.get(0).isFocused())) {
            throw new SkipException("this desktop gave the window no focus");
        }
        TitleBarDrag.start(windows.panel(2)).drop(TitleBarDrag.on(first, 0.5, 0.03));
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(first))).containsExactly("c", "a", "b");
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(second))).containsExactly("d");
    }

    /** The one thing about the front that is certain, whatever was focused last. */
    @Test
    public void aWindowIsInFrontOfItsOwner() throws InterruptedException {
        final DockPane child = windows.pane("c", "d");
        final DockPane main = windows.shownPane("a", "b");
        FxTestToolkit.runOnFx(() -> {
            final Stage stage = new Stage();
            windows.stages.add(stage);
            stage.initOwner(windows.stages.get(0));
            stage.setScene(new Scene(child, 400, 300));
            stage.setX(500);
            stage.setY(300);
            stage.show();
            // The main window got the focus last; the one it owns still lies on top of it.
            DockPane.dockPanes.remove(main);
            DockPane.dockPanes.add(0, main);
        });
        TitleBarDrag.start(windows.panel(2)).drop(TitleBarDrag.on(child, 0.5, 0.03));
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(child))).containsExactly("a", "c", "d");
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(main))).containsExactly("b");
    }

    /** A release somewhere the drag was never reported at: the pane it left still has to put its marker away. */
    @Test
    public void theMarkerGoesWhenTheMouseIsReleasedElsewhere() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b");
        TitleBarDrag.start(windows.panel(0)).to(TitleBarDrag.on(pane, 0.5, 0.5)).release(new Point2D(5000, 5000));
        assertThat(TitleBarDrag.popupsShowing()).isZero();
    }

    /**
     * The pane a panel is dragged out of passes the mouse on to it; upstream took that off the pane it was dropped on.
     */
    @Test
    public void aPanelDroppedOnAnotherPaneLeavesNothingBehind() throws InterruptedException {
        final DockPane first = windows.shownPane("a", "b");
        final DockPane second = windows.shownPane(900, 300, "c", "d");
        final DockNode a = windows.panel(0);
        TitleBarDrag.start(a).drop(TitleBarDrag.on(second, 0.5, 0.03));
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(second))).containsExactly("a", "c", "d");
        assertThat(FxTestToolkit.call(a::getDockPane)).isSameAs(second);

        final AtomicInteger dockEvents = new AtomicInteger();
        FxTestToolkit.runOnFx(() -> {
            first.addEventHandler(DockEvent.ANY, event -> dockEvents.incrementAndGet());
            final Point2D at = first.localToScreen(100, 100);
            Event.fireEvent(first, TitleBarDrag.mouse(MouseEvent.MOUSE_RELEASED, at));
        });
        assertThat(dockEvents).as("a click in the first pane is no drop").hasValue(0);
    }

    /** A press and a release without a drag between them used to announce a drop. */
    @Test
    public void aClickOnTheTitleBarIsNoDrop() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b");
        final AtomicInteger drops = new AtomicInteger();
        FxTestToolkit.runOnFx(() -> pane.addEventHandler(DockEvent.ANY, event -> drops.incrementAndGet()));
        TitleBarDrag.click(windows.panel(0));
        assertThat(drops).hasValue(0);
    }

    /** Upstream took the first child under the mouse, which is the one furthest back: the pane saw no drag at all. */
    @Test
    public void aPaneOverABackgroundTakesTheDrop() throws InterruptedException {
        final DockPane pane = windows.pane("a", "b");
        windows.show(new StackPane(new Region(), pane), 500, 300);
        TitleBarDrag.start(windows.panel(0)).drop(TitleBarDrag.on(pane, 0.5, 0.03));
        assertThat(FxTestToolkit.call(windows.panel(0)::isDocked)).isTrue();
    }

    /** As above, with a page the app has switched off. */
    @Test
    public void aPaneOverAHiddenPageTakesTheDrop() throws InterruptedException {
        final DockPane pane = windows.pane("a", "b");
        final StackPane hidden = new StackPane();
        hidden.setVisible(false);
        windows.show(new StackPane(hidden, pane), 500, 300);
        TitleBarDrag.start(windows.panel(0)).drop(TitleBarDrag.on(pane, 0.5, 0.03));
        assertThat(FxTestToolkit.call(windows.panel(0)::isDocked)).isTrue();
    }

    /** The other way round: what is not on screen takes nothing. */
    @Test
    public void aPaneOnAHiddenPageTakesNoDrop() throws InterruptedException {
        final DockPane onScreen = windows.pane("a", "b");
        final DockPane onHiddenPage = windows.pane("c", "d");
        final StackPane hidden = new StackPane(onHiddenPage);
        hidden.setVisible(false);
        windows.show(new StackPane(onScreen, hidden), 500, 300);
        TitleBarDrag.start(windows.panel(0)).drop(TitleBarDrag.on(onScreen, 0.5, 0.03));
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(onScreen))).containsExactly("a", "b");
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(onHiddenPage))).containsExactly("c", "d");
    }

    /** Both panes used to show their markers, one over the other. */
    @Test
    public void aPaneInsideAPanelTakesTheDropAlone() throws InterruptedException {
        final DockPane inner = windows.pane("a", "b");
        final DockPane outer = new DockPane();
        final DockNode holder = new DockNode(inner, "holder");
        holder.setId("holder");
        FxTestToolkit.runOnFx(() -> holder.dock(outer, DockPos.CENTER));
        windows.show(outer, 500, 300);
        // The left edge, at a height where the edge buttons of both panes are.
        final Point2D both = TitleBarDrag.on(outer, 0.04, 0.52);
        final TitleBarDrag drag = TitleBarDrag.start(windows.panel(0)).to(both);
        assertThat(TitleBarDrag.popupsShowing()).as("one pane's indicators").isEqualTo(2);
        drag.drop(both);
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(inner))).containsExactly("a", "b");
        assertThat(FxTestToolkit.call(() -> DockWindows.ids(outer))).containsExactly("holder");
        assertThat(TitleBarDrag.popupsShowing()).isZero();
    }

    /** A toolbar above and a sidebar beside it, as in every app. */
    @Test
    public void aPaneThatIsNotTheScenesRootTakesTheDrop() throws InterruptedException {
        final DockPane pane = windows.pane("a", "b");
        final BorderPane root = new BorderPane(pane);
        final Region left = new Region();
        left.setPrefWidth(60);
        final Region top = new Region();
        top.setPrefHeight(40);
        root.setLeft(left);
        root.setTop(top);
        windows.show(root, 500, 300);
        TitleBarDrag.start(windows.panel(0)).drop(TitleBarDrag.on(pane, 0.03, 0.5));
        assertThat(FxTestToolkit.call(() -> pane.dockLayout().orElseThrow().format()))
                .startsWith("H{")
                .contains(" a,");
    }

    private static Animation.Status markerAnimation(DockWorkspace w) throws InterruptedException {
        return FxTestToolkit.call(() -> w.pane.getDockAreaStrokeTimeline().getStatus());
    }

    private static DockWorkspace shownWorkspace() throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final DockWorkspace workspace = new DockWorkspace();
            workspace.dockDefaults();
            workspace.show();
            return workspace;
        });
    }
}
