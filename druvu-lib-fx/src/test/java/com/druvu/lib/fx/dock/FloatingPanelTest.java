package com.druvu.lib.fx.dock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.lib.fx.FxTestToolkit;
import java.util.function.Consumer;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** Covers a panel in a window of its own: who may float, how it stops floating, and when it can be maximized. */
public class FloatingPanelTest {

    private final DockWindows windows = new DockWindows();

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @AfterMethod
    public void closeWindows() throws InterruptedException {
        windows.close();
    }

    /** The drag was pinned already; the button beside it still floated the panel. */
    @Test
    public void aPinnedPanelDoesNotFloatByItsButton() throws InterruptedException {
        withWorkspace(w -> {
            w.orders.setFloatable(false);
            assertThat(w.orders.getDockTitleBar().getStateButton().isVisible()).isFalse();
            w.orders.getDockTitleBar().getStateButton().fire();
            assertThat(w.orders.isFloating()).isFalse();
            assertThat(w.orders.isDocked()).isTrue();

            w.orders.setFloatable(true);
            assertThat(w.orders.getDockTitleBar().getStateButton().isVisible()).isTrue();
            w.orders.getDockTitleBar().getStateButton().fire();
            assertThat(w.orders.isFloating()).isTrue();
        });
    }

    /** Alt+F4, or the main window closing: the panel's window goes without the panel being asked. */
    @Test
    public void aWindowClosedByTheSystemLeavesThePanelNotFloating() throws InterruptedException {
        withWorkspace(w -> {
            w.orders.setFloating(true);
            final Stage window = w.orders.getStage();

            window.hide();

            assertThat(w.orders.isFloating()).isFalse();
            assertThat(w.orders.isDocked()).isFalse();
            w.pane.redock(w.orders, DockPos.LEFT);
            assertThat(w.orders.isDocked()).isTrue();
        });
    }

    /** A panel with no close button cannot be lost to Alt+F4 either; the app may have no way to bring it back. */
    @Test
    public void aPanelThatCannotBeClosedKeepsItsWindow() throws InterruptedException {
        withWorkspace(w -> {
            w.orders.setClosable(false);
            w.orders.setFloating(true);
            final Stage window = w.orders.getStage();

            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertThat(window.isShowing()).isTrue();

            w.orders.setClosable(true);
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            assertThat(window.isShowing()).isFalse();
            assertThat(w.orders.isFloating()).isFalse();
        });
    }

    /** There is no window to maximize; the refusal changes nothing, where the property used to stay true. */
    @Test
    public void maximizingADockedPanelIsRefused() throws InterruptedException {
        withWorkspace(w -> {
            assertThatThrownBy(() -> w.orders.setMaximized(true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("orders");
            assertThatThrownBy(() -> w.orders.maximizedProperty().set(true)).isInstanceOf(IllegalStateException.class);
            assertThat(w.orders.isMaximized()).isFalse();
            w.orders.setMaximized(false);
            assertThat(w.orders.isDocked()).isTrue();
        });
    }

    /**
     * Upstream left the property on: the next float was a small window that called itself maximized. Every step has its
     * own turn here, because all in one turn crash JavaFX 27's Metal pipeline.
     */
    @Test
    public void maximizedEndsWithTheFloat() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b");
        final DockNode a = windows.panel(0);
        FxTestToolkit.runOnFx(() -> a.setFloating(true));
        FxTestToolkit.runOnFx(() -> a.setMaximized(true));
        FxTestToolkit.runOnFx(() -> pane.redock(a, DockPos.LEFT));
        assertThat(FxTestToolkit.call(a::isMaximized)).as("docked").isFalse();
        Thread.sleep(50);
        FxTestToolkit.runOnFx(() -> a.setFloating(true));
        assertThat(FxTestToolkit.call(a::isMaximized)).as("floating again").isFalse();
        FxTestToolkit.runOnFx(() -> a.getDockTitleBar().getStateButton().fire());
        assertThat(FxTestToolkit.call(a::isMaximized)).as("the button").isTrue();
    }

    /** Its monitor may be unplugged; there is no screen under it to fill then. */
    @Test
    public void maximizingOutsideEveryScreenWorks() throws InterruptedException {
        windows.shownPane("a", "b");
        final DockNode a = windows.panel(0);
        FxTestToolkit.runOnFx(() -> {
            a.setFloating(true);
            a.getStage().setX(100_000);
            a.getStage().setY(100_000);
            a.setMaximized(true);
            assertThat(a.isMaximized()).isTrue();
        });
    }

    /** It has no place on screen to float from; upstream threw, and the panel then said floating. */
    @Test
    public void aHiddenPanelFloats() throws InterruptedException {
        windows.shownPane("a", "b");
        FxTestToolkit.runOnFx(() -> {
            windows.panel(0).close();
            windows.panel(0).setFloating(true);
            assertThat(windows.panel(0).isFloating()).isTrue();
            assertThat(windows.panel(0).getStage().isShowing()).isTrue();
        });
    }

    /** No pane, no place and no size yet. */
    @Test
    public void aPanelThatWasNeverDockedFloats() throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final DockNode loner = new DockNode(new Label("loner"), "loner");
            windows.panels.add(loner);
            loner.setFloating(true);
            assertThat(loner.getStage().isShowing()).isTrue();
        });
    }

    /** setDockTitleBar(null) is allowed, and floating then threw. */
    @Test
    public void aPanelWithoutATitleBarFloats() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b");
        FxTestToolkit.runOnFx(() -> {
            windows.panel(0).setDockTitleBar(null);
            windows.panel(0).setFloating(true);
            assertThat(windows.panel(0).getStage().isShowing()).isTrue();
            pane.redock(windows.panel(0), DockPos.LEFT);
            assertThat(DockWindows.ids(pane)).containsExactly("a", "b");
        });
    }

    private static void withWorkspace(Consumer<DockWorkspace> test) throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final DockWorkspace workspace = new DockWorkspace();
            try {
                workspace.dockDefaults();
                workspace.show();
                test.accept(workspace);
            } finally {
                workspace.dispose();
            }
        });
    }
}
