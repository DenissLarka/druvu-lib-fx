package com.druvu.lib.fx.titlebar;

import static com.druvu.lib.fx.FxTestToolkit.call;
import static com.druvu.lib.fx.FxTestToolkit.runOnFx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import atlantafx.base.theme.Styles;
import com.druvu.lib.fx.FxTestToolkit;
import com.druvu.lib.fx.theme.FxTheme;
import com.druvu.lib.fx.theme.KitStyles;
import com.druvu.lib.fx.theme.ThemeManager;
import java.util.List;
import javafx.application.ColorScheme;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** The title bar's window style, drag areas, centring, height, theme following and the misuse it refuses. */
public class TitleBarTest {

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @AfterClass(alwaysRun = true)
    public void restoreDefaultStylesheet() throws InterruptedException {
        FxTestToolkit.resetUserAgentStylesheet();
    }

    @Test
    public void buildTurnsTheWindowIntoAnExtendedOne() throws InterruptedException {
        final StageStyle style = call(() -> {
            final Stage stage = new Stage();
            TitleBar.builder(stage).title("Market Watch").build();
            return stage.getStyle();
        });
        assertThat(style).isEqualTo(StageStyle.EXTENDED);
    }

    /** Every node in a HeaderBar blocks the drag unless marked; the groups drag on their blank parts only. */
    @Test
    public void theTitleAndTheGroupsDragTheWindowWhileTheControlsStayClickable() throws InterruptedException {
        runOnFx(() -> {
            final Button connect = new Button("Connect");
            final TextField search = new TextField();
            final HeaderBar bar = TitleBar.builder(new Stage())
                    .title("Market Watch")
                    .center(search)
                    .right(connect)
                    .build();

            for (Node group : new Node[] {bar.getLeft(), bar.getCenter(), bar.getRight()}) {
                assertThat(HeaderBar.getDragType(group)).isEqualTo(HeaderDragType.DRAGGABLE);
            }
            // DRAGGABLE skips a node's children, and a press on a label lands on its text node: the subtree type.
            final Label title = (Label) ((HBox) bar.getLeft()).getChildren().getFirst();
            assertThat(title.getText()).isEqualTo("Market Watch");
            assertThat(HeaderBar.getDragType(title)).isEqualTo(HeaderDragType.DRAGGABLE_SUBTREE);
            assertThat(HeaderBar.getDragType(connect)).isNull();
            assertThat(HeaderBar.getDragType(search)).isNull();
        });
    }

    /** Stretched, the centre group would cover the middle of the bar; at its own width HeaderBar centres it. */
    @Test
    public void theCentreGroupKeepsItsOwnWidth() throws InterruptedException {
        final double maxWidth = call(() -> ((Region) TitleBar.builder(new Stage())
                        .center(new Button("Overview"), new Button("MBeans"))
                        .build()
                        .getCenter())
                .getMaxWidth());
        assertThat(maxWidth).isEqualTo(Region.USE_PREF_SIZE);
    }

    @Test
    public void groupsKeepTheOrderTheyWereGiven() throws InterruptedException {
        runOnFx(() -> {
            final Button file = new Button("File");
            final Button view = new Button("View");
            final HeaderBar bar =
                    TitleBar.builder(new Stage()).title("App").left(file, view).build();
            final HBox left = (HBox) bar.getLeft();
            assertThat(left.getChildren()).hasSize(3);
            assertThat(left.getChildren().subList(1, 3)).containsExactly(file, view);
        });
    }

    @Test
    public void withoutATitleTheLeftGroupHoldsOnlyTheGivenNodes() throws InterruptedException {
        final int leftNodes = call(() -> ((HBox) TitleBar.builder(new Stage())
                        .left(new Button("File"))
                        .build()
                        .getLeft())
                .getChildren()
                .size());
        assertThat(leftNodes).isEqualTo(1);
    }

    /** The system buttons take the bar's height, so they sit centred in it. */
    @Test
    public void theHeightSetsTheBarAndTheSystemButtons() throws InterruptedException {
        runOnFx(() -> {
            final Stage standard = new Stage();
            final HeaderBar standardBar = TitleBar.builder(standard).build();
            assertThat(standardBar.getMinHeight()).isEqualTo(TitleBar.DEFAULT_HEIGHT);
            assertThat(standardBar.getPrefHeight()).isEqualTo(TitleBar.DEFAULT_HEIGHT);
            assertThat(HeaderBar.getSystemButtonHeight(standard)).isEqualTo(TitleBar.DEFAULT_HEIGHT);

            final Stage tall = new Stage();
            final HeaderBar tallBar = TitleBar.builder(tall).height(56).build();
            assertThat(tallBar.getPrefHeight()).isEqualTo(56);
            assertThat(HeaderBar.getSystemButtonHeight(tall)).isEqualTo(56);
        });
    }

    @Test
    public void theBarWearsTheKitStyles() throws InterruptedException {
        runOnFx(() -> {
            final HeaderBar bar = TitleBar.builder(new Stage()).title("App").build();
            assertThat(bar.getStyleClass()).contains(KitStyles.TITLE_BAR);
            assertThat(bar.getStylesheets()).contains(KitStyles.stylesheet());
            assertThat(((HBox) bar.getLeft()).getChildren().getFirst().getStyleClass())
                    .contains(KitStyles.TITLE_BAR_TITLE);
        });
    }

    @Test
    public void aMenuBarInTheBarDrawsNoBoxOfItsOwn() throws InterruptedException {
        runOnFx(() -> {
            new ThemeManager().apply(FxTheme.DRUVU_DARK);
            final MenuBar menuBar = new MenuBar(new Menu("File"));
            final Stage stage = new Stage();
            final HeaderBar bar = TitleBar.builder(stage).left(menuBar).build();
            showWithCssAndLayout(stage, bar);

            assertThat(menuBar.getBackground().getFills())
                    .extracting(BackgroundFill::getFill)
                    .containsOnly(Color.TRANSPARENT);
        });
    }

    @Test
    public void controlsInTheBarShareOneHeightWithEvenGapsAboveAndBelow() throws InterruptedException {
        runOnFx(() -> {
            new ThemeManager().apply(FxTheme.DRUVU_DARK);
            final Region icon = new Region();
            icon.setPrefSize(18, 18); // the themes' icon size
            final ToggleButton iconToggle = new ToggleButton(null, icon);
            iconToggle.getStyleClass().add(Styles.BUTTON_ICON);
            final ComboBox<String> comboBox = new ComboBox<>();
            comboBox.getItems().add("Druvu Dark");
            comboBox.setValue("Druvu Dark");
            final ChoiceBox<String> choiceBox = new ChoiceBox<>();
            choiceBox.getItems().add("Live");
            choiceBox.setValue("Live");
            final List<Region> controls = List.of(
                    new Button("Connect"),
                    new ToggleButton("Market feed"),
                    iconToggle,
                    comboBox,
                    choiceBox,
                    new TextField("search"));
            final Stage stage = new Stage();
            final HeaderBar bar = TitleBar.builder(stage)
                    .title("App")
                    .right(controls.toArray(Node[]::new))
                    .build();
            showWithCssAndLayout(stage, bar);

            // Compared with each other, not with 32 and 4: the height follows the machine's font, the evenness does
            // not.
            final double lineUnderTheBar = 1;
            final double height = controls.getFirst().getHeight();
            for (Region control : controls) {
                final String name = control.getClass().getSimpleName();
                final Bounds inBar = bar.sceneToLocal(control.localToScene(control.getLayoutBounds()));
                assertThat(control.getHeight()).as("%s height", name).isEqualTo(height);
                assertThat(inBar.getMinY())
                        .as("%s gap above against the gap below, to the line", name)
                        .isEqualTo(TitleBar.DEFAULT_HEIGHT - lineUnderTheBar - inBar.getMaxY());
            }
            assertThat(iconToggle.getWidth())
                    .as("the icon-only toggle is square")
                    .isEqualTo(height);
        });
    }

    @Test
    public void aGroupKeepsMoreRoomFromABareWindowEdgeThanFromTheSystemButtons() throws InterruptedException {
        runOnFx(() -> {
            final Stage stage = new Stage();
            final HeaderBar bar = TitleBar.builder(stage)
                    .title("App")
                    .right(new Button("Connect"))
                    .build();
            final HBox left = (HBox) bar.getLeft();
            final HBox right = (HBox) bar.getRight();
            // Before the window shows, the system reports no buttons on either side: both groups meet a bare edge.
            assertThat(left.getPadding().getLeft()).isEqualTo(16);
            assertThat(right.getPadding().getRight()).isEqualTo(16);

            showWithCssAndLayout(stage, bar);
            // Shown, the side with the system buttons (left on macOS, right on Windows) keeps the smaller gap.
            assertThat(left.getPadding().getLeft())
                    .isEqualTo(HeaderBar.getLeftSystemInset(stage).getWidth() > 0 ? 10 : 16);
            assertThat(right.getPadding().getRight())
                    .isEqualTo(HeaderBar.getRightSystemInset(stage).getWidth() > 0 ? 10 : 16);
        });
    }

    /** CSS and layout are only computed for nodes in a shown scene: show the bar at the top of one, then hide it. */
    private static void showWithCssAndLayout(Stage stage, HeaderBar bar) {
        final BorderPane root = new BorderPane(null, bar, null, null, null);
        stage.setScene(new Scene(root, 800, 200));
        stage.show();
        root.applyCss();
        root.layout();
        stage.hide();
    }

    @Test
    public void theSystemButtonsFollowTheTheme() throws InterruptedException {
        runOnFx(() -> {
            final ThemeManager themes = new ThemeManager();
            final Stage stage = new Stage();
            TitleBar.builder(stage).followTheme(themes).build();

            themes.apply(FxTheme.DRUVU_DARK);
            assertThat(HeaderBar.getSystemColorScheme(stage)).isEqualTo(ColorScheme.DARK);
            themes.apply(FxTheme.DRUVU_LIGHT);
            assertThat(HeaderBar.getSystemColorScheme(stage)).isEqualTo(ColorScheme.LIGHT);
        });
    }

    @Test
    public void refusesAWindowThatAlreadyShowsWithTheDefaultStyle() throws InterruptedException {
        runOnFx(() -> {
            final Stage stage = new Stage();
            stage.show();
            try {
                assertThatThrownBy(() -> TitleBar.builder(stage).build())
                        .isInstanceOf(IllegalStateException.class)
                        .hasMessageContaining("before the window shows");
            } finally {
                stage.hide();
            }
        });
    }

    /** The sign-in screen's bar, then the workspace's: an extended window takes a new bar while it shows. */
    @Test
    public void aShowingExtendedWindowTakesANewBarWhenItsScreenChanges() throws InterruptedException {
        runOnFx(() -> {
            final Stage stage = new Stage();
            TitleBar.builder(stage).title("Sign in").build();
            stage.show();
            try {
                final HeaderBar workspaceBar =
                        TitleBar.builder(stage).title("Workspace").height(52).build();
                assertThat(stage.getStyle()).isEqualTo(StageStyle.EXTENDED);
                assertThat(workspaceBar.getPrefHeight()).isEqualTo(52);
                assertThat(HeaderBar.getSystemButtonHeight(stage)).isEqualTo(52);
            } finally {
                stage.hide();
            }
        });
    }

    @Test
    public void refusesAWindowGivenAnotherStyle() throws InterruptedException {
        runOnFx(() -> {
            final Stage stage = new Stage(StageStyle.UNDECORATED);
            assertThatThrownBy(() -> TitleBar.builder(stage).build())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("UNDECORATED");
        });
    }

    @Test
    public void buildsOnce() throws InterruptedException {
        runOnFx(() -> {
            final TitleBar.Builder builder = TitleBar.builder(new Stage());
            builder.build();
            assertThatThrownBy(builder::build)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("once");
        });
    }

    @Test
    public void refusesAHeightThatIsNotPositive() throws InterruptedException {
        final TitleBar.Builder builder = call(() -> TitleBar.builder(new Stage()));
        assertThatThrownBy(() -> builder.height(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("height");
    }

    @Test
    public void refusesAMissingNode() throws InterruptedException {
        final TitleBar.Builder builder = call(() -> TitleBar.builder(new Stage()));
        assertThatThrownBy(() -> builder.right(new Label("Connect"), null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("right");
    }

    @Test
    public void refusesToBeBuiltOffTheFxThread() throws InterruptedException {
        final TitleBar.Builder builder = call(() -> TitleBar.builder(new Stage()));
        assertThatThrownBy(builder::build)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JavaFX application thread");
    }
}
