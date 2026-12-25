package com.druvu.lib.fx.dock;

import static com.druvu.lib.fx.dock.DockWorkspace.assertSameShape;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.druvu.lib.fx.FxTestToolkit;
import javafx.scene.Scene;
import javafx.scene.control.SplitPane;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/** The panels keep their shares of the window while it is resized, whatever the way there. */
public class DockResizeTest {

    private static final double FIRST_SIZE = 900;

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @DataProvider
    public Object[][] resizes() {
        final String narrowMiddle = "H{0.450 connections,0.120 positions,0.430 orders}";
        final String row = "H{0.200 connections,0.300 positions,0.500 orders}";
        final String nested = "V{0.700 H{0.350 connections,0.650 positions},0.300 orders}";
        final double tooSmall = 90;
        return new Object[][] {
            {"grown at once", narrowMiddle, 1800, 900},
            {"grown by hand", narrowMiddle, 1200, 1},
            {"shrunk at once", row, 500, 400},
            {"shrunk by hand", row, 500, 1},
            {"nested, shrunk by hand", nested, 500, 1},
            {"too small for the panels, at once", row, tooSmall, 900},
            {"too small for the panels, by hand", row, tooSmall, 1},
        };
    }

    /** A hand on the window's edge resizes it pixel by pixel; every step used to round the shares a little further. */
    @Test(dataProvider = "resizes")
    public void sharesHoldWhileTheWindowIsResizedAndBack(String how, String layout, double size, double step)
            throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final DockWorkspace w = new DockWorkspace();
            try {
                w.pane.apply(DockLayout.parse(layout), w.all());
                w.stage.setScene(new Scene(w.pane, FIRST_SIZE, FIRST_SIZE));
                w.stage.show();
                w.layoutPass();
                final double[] onScreen = root(w).getDividerPositions();

                resize(w, FIRST_SIZE, size, step);
                assertSameShape(w.pane.dockLayout().orElseThrow(), layout);

                resize(w, size, FIRST_SIZE, step);
                assertSameShape(w.pane.dockLayout().orElseThrow(), layout);
                assertThat(root(w).getDividerPositions()).as("on screen").containsExactly(onScreen, within(0.01));
            } finally {
                w.dispose();
            }
        });
    }

    /** The two panels below do not fit their share of a low window; one of them alone does. */
    @Test
    public void aSqueezedPanelGetsItsRoomBackWhenItsNeighbourGoes() throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final DockWorkspace w = new DockWorkspace();
            try {
                w.pane.apply(DockLayout.parse("V{0.700 connections,0.300 V{0.500 positions,0.500 orders}}"), w.all());
                w.stage.setScene(new Scene(w.pane, 400, 200));
                w.stage.show();
                w.layoutPass();
                assertThat(root(w).getDividerPositions()[0]).as("squeezed").isLessThan(0.65);

                w.orders.close();
                w.layoutPass();
                assertThat(root(w).getDividerPositions()).containsExactly(new double[] {0.7}, within(0.02));
                assertSameShape(w.pane.dockLayout().orElseThrow(), "V{0.700 connections,0.300 positions}");
            } finally {
                w.dispose();
            }
        });
    }

    /** What the app saves while the window is only resized: nothing changed, so there is nothing to save. */
    @Test
    public void aResizeIsNoLayoutChange() throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final DockWorkspace w = new DockWorkspace();
            try {
                w.pane.apply(DockLayout.parse(DockWorkspace.WORKSPACE), w.all());
                w.show();
                final int before = w.pane.layoutRevisionProperty().get();
                resize(w, 400, 700, 7);
                assertThat(w.pane.layoutRevisionProperty().get()).isEqualTo(before);
            } finally {
                w.dispose();
            }
        });
    }

    private static void resize(DockWorkspace w, double from, double to, double step) {
        double size = from;
        while (size != to) {
            size = to > from ? Math.min(size + step, to) : Math.max(size - step, to);
            w.pane.resize(size, size);
            w.pane.layout();
        }
    }

    private static SplitPane root(DockWorkspace w) {
        return (SplitPane) w.pane.getChildren().getFirst();
    }
}
