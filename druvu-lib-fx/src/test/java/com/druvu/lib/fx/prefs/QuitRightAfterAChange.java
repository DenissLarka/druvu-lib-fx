package com.druvu.lib.fx.prefs;

import com.druvu.lib.fx.dock.DockLayout;
import com.druvu.lib.fx.dock.DockLayoutPersistence;
import com.druvu.lib.fx.dock.DockNode;
import com.druvu.lib.fx.dock.DockPane;
import java.nio.file.Path;
import java.util.List;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * The app {@link SaveOnQuitTest} runs in a JVM of its own: it moves its window and a divider, then quits at once.
 * Arguments: the preference file, and the way to quit.
 */
public class QuitRightAfterAChange extends Application {

    /** The ways an app ends; none of them waits for a save that is still to come. */
    public enum Way {
        PLATFORM_EXIT {
            @Override
            void quit(Stage stage) {
                Platform.exit();
            }
        },
        SYSTEM_EXIT {
            @Override
            void quit(Stage stage) {
                System.exit(0);
            }
        },
        LAST_WINDOW_CLOSED {
            @Override
            void quit(Stage stage) {
                stage.hide();
            }
        };

        abstract void quit(Stage stage);
    }

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        final Prefs prefs = new Prefs(Path.of(getParameters().getRaw().get(0)));
        final Way way = Way.valueOf(getParameters().getRaw().get(1));
        final List<DockNode> panels = List.of(panel("left"), panel("right"));
        final DockPane pane = new DockPane();
        pane.apply(DockLayout.parse("H{0.5 left,0.5 right}"), panels);
        DockLayoutPersistence.install(pane, prefs, panels);
        WindowGeometry.install(stage, prefs);
        stage.setScene(new Scene(pane, 400, 300));
        // Not further left: the mac's Stage Manager moves a window placed there.
        stage.setX(500);
        stage.setY(200);
        stage.show();

        // Long enough for the saves of the start to be done, so that only the last change is still waiting.
        after(700, () -> {
            stage.setX(540);
            ((SplitPane) pane.getChildren().getFirst()).setDividerPosition(0, 0.2);
            after(50, () -> way.quit(stage));
        });
    }

    private static DockNode panel(String id) {
        final DockNode node = new DockNode(new Label(id), id);
        node.setId(id);
        return node;
    }

    private static void after(double millis, Runnable action) {
        final PauseTransition pause = new PauseTransition(Duration.millis(millis));
        pause.setOnFinished(event -> action.run());
        pause.play();
    }
}
