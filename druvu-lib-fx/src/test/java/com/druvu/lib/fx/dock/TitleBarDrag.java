package com.druvu.lib.fx.dock;

import com.druvu.lib.fx.FxTestToolkit;
import java.util.List;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.PopupWindow;
import javafx.stage.Window;

/**
 * Test fixture: a person dragging a panel by its title bar, as the mouse events the title bar gets. Every step has its
 * own FX turn, so an indicator shown by one step is laid out before the next one is judged.
 */
final class TitleBarDrag {

    /** Where the title bar is gripped, from its top left corner. */
    private static final double GRIP = 5;

    private final DockTitleBar bar;

    private TitleBarDrag(DockTitleBar bar) {
        this.bar = bar;
    }

    /** Presses the title bar and moves far enough for a drag: a docked panel floats from here on. */
    static TitleBarDrag start(DockNode panel) throws InterruptedException {
        final TitleBarDrag drag = new TitleBarDrag(panel.getDockTitleBar());
        final Point2D grip = FxTestToolkit.call(() -> panel.getDockTitleBar().localToScreen(GRIP, GRIP));
        drag.fire(MouseEvent.MOUSE_PRESSED, grip);
        drag.fire(MouseEvent.DRAG_DETECTED, grip);
        return drag;
    }

    TitleBarDrag to(Point2D screen) throws InterruptedException {
        // Twice: the first event enters the pane and shows its indicators, the second finds them laid out.
        fire(MouseEvent.MOUSE_DRAGGED, screen);
        fire(MouseEvent.MOUSE_DRAGGED, screen);
        return this;
    }

    void drop(Point2D screen) throws InterruptedException {
        to(screen);
        release(screen);
    }

    /** Lets go at a point the mouse was not reported at before. */
    void release(Point2D screen) throws InterruptedException {
        fire(MouseEvent.MOUSE_RELEASED, screen);
    }

    /** Presses the title bar and lets go without moving. */
    static void click(DockNode panel) throws InterruptedException {
        final TitleBarDrag click = new TitleBarDrag(panel.getDockTitleBar());
        final Point2D grip = on(panel.getDockTitleBar(), 0.1, 0.5);
        click.fire(MouseEvent.MOUSE_PRESSED, grip);
        click.fire(MouseEvent.MOUSE_RELEASED, grip);
    }

    /** The point on screen at a share of the node's width and height. */
    static Point2D on(Node node, double xShare, double yShare) throws InterruptedException {
        return FxTestToolkit.call(() -> node.localToScreen(
                node.getLayoutBounds().getWidth() * xShare,
                node.getLayoutBounds().getHeight() * yShare));
    }

    /** @return how many popups show - in the dock's tests its two drop indicators are the only ones */
    static int popupsShowing() {
        return (int) Window.getWindows().stream()
                .filter(PopupWindow.class::isInstance)
                .count();
    }

    /** A primary-button mouse event at a point on screen. */
    static MouseEvent mouse(EventType<MouseEvent> type, Point2D screen) {
        return new MouseEvent(
                type,
                GRIP,
                GRIP,
                screen.getX(),
                screen.getY(),
                MouseButton.PRIMARY,
                1,
                false,
                false,
                false,
                false,
                true,
                false,
                false,
                true,
                false,
                false,
                null);
    }

    private void fire(EventType<MouseEvent> type, Point2D screen) throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            bar.handle(mouse(type, screen));
            layOutEveryWindow();
        });
    }

    /**
     * What happens between two moves of a real mouse. Without it, a slow machine still has the panels at their old
     * places.
     */
    private static void layOutEveryWindow() {
        for (Window window : List.copyOf(Window.getWindows())) {
            window.getScene().getRoot().applyCss();
            window.getScene().getRoot().layout();
        }
    }
}
