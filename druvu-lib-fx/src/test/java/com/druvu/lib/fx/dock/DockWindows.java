package com.druvu.lib.fx.dock;

import com.druvu.lib.fx.FxTestToolkit;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/**
 * Test fixture: any number of dock panes in 400 x 300 windows, their panels side by side and numbered in the order they
 * were made. {@link DockWorkspace} is the single window with the wealth app's layout.
 */
final class DockWindows {

    final List<Stage> stages = new ArrayList<>();
    final List<DockNode> panels = new ArrayList<>();

    DockNode panel(int index) {
        return panels.get(index);
    }

    /** A pane in a window of its own; all of them at the same place, one on top of the other. */
    DockPane shownPane(String... ids) throws InterruptedException {
        return shownPane(500, 300, ids);
    }

    DockPane shownPane(double x, double y, String... ids) throws InterruptedException {
        final DockPane pane = pane(ids);
        show(pane, x, y);
        return pane;
    }

    /** A pane that is in no window yet. */
    DockPane pane(String... ids) throws InterruptedException {
        return FxTestToolkit.call(() -> {
            final DockPane pane = new DockPane();
            for (String id : ids) {
                final DockNode node = new DockNode(new Label(id), id);
                node.setId(id);
                node.dock(pane, DockPos.RIGHT);
                panels.add(node);
            }
            return pane;
        });
    }

    /** Not left of x 500: the mac's Stage Manager moves a window that is placed there. */
    void show(Parent root, double x, double y) throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            final Stage stage = new Stage();
            stages.add(stage);
            stage.setScene(new Scene(root, 400, 300));
            stage.setX(x);
            stage.setY(y);
            stage.show();
            root.applyCss();
            root.layout();
        });
    }

    void close() throws InterruptedException {
        FxTestToolkit.runOnFx(() -> {
            panels.stream().filter(DockNode::isFloating).forEach(DockNode::close);
            stages.forEach(Stage::hide);
            panels.clear();
            stages.clear();
        });
    }

    static List<String> ids(DockPane pane) {
        return pane.dockLayout().map(layout -> List.copyOf(layout.ids())).orElse(List.of());
    }
}
