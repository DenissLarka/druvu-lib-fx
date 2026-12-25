package com.druvu.lib.fx.dock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.druvu.lib.fx.FxTestToolkit;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** Covers docking a panel that is docked already: it moves, inside its pane or to another one. */
public class DockMoveTest {

    private final DockWindows windows = new DockWindows();

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @AfterMethod
    public void closeWindows() throws InterruptedException {
        windows.close();
    }

    /** Upstream added it a second time and left it in its old place too. */
    @Test
    public void dockingADockedPanelMovesIt() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b", "c");
        FxTestToolkit.runOnFx(() -> {
            windows.panel(0).dock(pane, DockPos.RIGHT);
            assertThat(DockWindows.ids(pane)).containsExactly("b", "c", "a");
            windows.panel(0).dock(pane, DockPos.BOTTOM, windows.panel(1));
            assertThat(DockWindows.ids(pane)).containsExactly("b", "a", "c");
        });
    }

    /** There would be nothing left to dock beside. */
    @Test
    public void dockingAPanelBesideItselfIsRefused() throws InterruptedException {
        final DockPane pane = windows.shownPane("a", "b");
        FxTestToolkit.runOnFx(() -> {
            assertThatThrownBy(() -> windows.panel(0).dock(pane, DockPos.BOTTOM, windows.panel(0)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(DockWindows.ids(pane)).containsExactly("a", "b");
        });
    }

    /** A panel is in one pane at a time. */
    @Test
    public void dockingInAnotherPaneLeavesTheFirst() throws InterruptedException {
        final DockPane first = windows.shownPane("a", "b");
        final DockPane second = windows.shownPane(900, 300, "c");
        FxTestToolkit.runOnFx(() -> {
            windows.panel(0).dock(second, DockPos.RIGHT);
            assertThat(DockWindows.ids(second)).containsExactly("c", "a");
            assertThat(DockWindows.ids(first)).containsExactly("b");
        });
    }

    /** The same through a layout. */
    @Test
    public void applyTakesAPanelOutOfAnotherPane() throws InterruptedException {
        final DockPane first = windows.shownPane("a", "b");
        final DockPane second = windows.shownPane(900, 300, "c");
        FxTestToolkit.runOnFx(() -> {
            second.apply(DockLayout.parse("H{0.5 a,0.5 c}"), windows.panels);
            assertThat(DockWindows.ids(second)).containsExactly("a", "c");
            assertThat(DockWindows.ids(first)).containsExactly("b");
        });
    }
}
