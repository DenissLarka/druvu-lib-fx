package com.druvu.lib.fx.titlebar;

import com.druvu.lib.fx.theme.KitStyles;
import com.druvu.lib.fx.theme.ThemeManager;
import com.druvu.lib.fx.util.FxThreads;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.application.ColorScheme;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Dimension2D;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * The app's own title bar: its name and its controls in the window's title area, beside the system buttons.
 *
 * <p>{@link Builder#build()} turns the window into a {@link StageStyle#EXTENDED} one and returns a JavaFX
 * {@link HeaderBar} with three groups - left, centre, right - set up to behave like a title bar:
 *
 * <ul>
 *   <li>the window drags by the title and by every blank part of the bar, and the controls stay clickable;
 *   <li>the centre group is centred on the whole window;
 *   <li>its controls sit centred, with even gaps above and below: every kit theme gives the input controls one height
 *       ({@link com.druvu.lib.fx.theme.FxTheme}: 32 px with the default 14 px text), so a button, a combo box and an
 *       icon-only button (the themes' {@code button-icon} style class, an 18 px icon) line up;
 *   <li>a group keeps more room from a window edge with no system buttons than from the buttons beside it (they sit on
 *       the left on macOS, on the right on Windows);
 *   <li>the system buttons are as tall as the bar, so they sit centred in it;
 *   <li>with {@link Builder#followTheme(ThemeManager)}, the system buttons turn light or dark with the theme.
 * </ul>
 *
 * <pre>{@code
 * HeaderBar titleBar = TitleBar.builder(stage)
 *         .title("Market Watch")
 *         .center(tabs)
 *         .right(search, connect)
 *         .followTheme(themeManager)
 *         .build();
 * root.setTop(titleBar); // a BorderPane, before stage.show()
 * }</pre>
 *
 * <p>Give the groups controls as they are. A label or an icon of your own drags the window once it is marked with
 * {@code HeaderBar.setDragType(node, HeaderDragType.DRAGGABLE_SUBTREE)}; never mark a control, or the bar and the
 * control both react to the mouse.
 *
 * <p>A {@code MenuBar} fits the left group: the bar's style clears the menu bar's own background, so the menus sit in
 * the bar. On macOS a menu bar with {@code setUseSystemMenuBar(true)} moves to the screen's menu bar instead.
 *
 * <p>A window whose screen changes - a sign-in screen, then the workspace - gets a bar per screen: the first one before
 * the window shows, the next one whenever the screen is swapped.
 *
 * <p>FX thread only, for {@link Builder#build()}.
 *
 * @author Deniss Larka <br>
 *     on 25 Dec 2026
 */
public final class TitleBar {

    /**
     * The bar's height unless {@link Builder#height(double)} says otherwise: 41 = the kit themes' 32 px controls, 4 px
     * above and below them, and the 1 px line under the bar.
     */
    public static final double DEFAULT_HEIGHT = 41;

    private static final double SPACING = 8;
    /** Between a group and the system buttons beside it. */
    private static final double GAP_BESIDE_SYSTEM_BUTTONS = 10;
    /** Between a group and a window edge with no system buttons: more room, as the window's corners are rounded. */
    private static final double GAP_AT_WINDOW_EDGE = 16;

    private TitleBar() {}

    /**
     * Starts a title bar for a window that has not been shown yet.
     *
     * @param stage the window the bar belongs to; its style must still be the default one (or EXTENDED)
     */
    public static Builder builder(Stage stage) {
        return new Builder(Objects.requireNonNull(stage, "stage"));
    }

    /** Collects the bar's title, groups, height and theme; {@link #build()} makes the bar, once. */
    public static final class Builder {

        private final Stage stage;
        private String title;
        private List<Node> left = List.of();
        private List<Node> center = List.of();
        private List<Node> right = List.of();
        private double height = DEFAULT_HEIGHT;
        private ThemeManager themeManager;
        private boolean built;

        private Builder(Stage stage) {
            this.stage = stage;
        }

        /** The name shown first in the bar, in bold; dragging it moves the window. */
        public Builder title(String title) {
            this.title = Objects.requireNonNull(title, "title");
            return this;
        }

        /** The nodes after the title, from left to right; replaces any given before. */
        public Builder left(Node... nodes) {
            this.left = nodes("left", nodes);
            return this;
        }

        /** The nodes in the middle, centred on the whole window; replaces any given before. */
        public Builder center(Node... nodes) {
            this.center = nodes("center", nodes);
            return this;
        }

        /** The nodes at the right end, before the system buttons where the system puts them there. */
        public Builder right(Node... nodes) {
            this.right = nodes("right", nodes);
            return this;
        }

        /**
         * The bar's height, which the system buttons take too; {@link #DEFAULT_HEIGHT} when not set.
         *
         * @param height in pixels, more than zero
         */
        public Builder height(double height) {
            if (!(height > 0)) {
                throw new IllegalArgumentException("height must be more than zero, was " + height);
            }
            this.height = height;
            return this;
        }

        /** Turns the system buttons light or dark with the theme the manager applies. */
        public Builder followTheme(ThemeManager themeManager) {
            this.themeManager = Objects.requireNonNull(themeManager, "themeManager");
            return this;
        }

        /**
         * Makes the window an {@link StageStyle#EXTENDED} one and returns its title bar, to be placed at the top of the
         * scene (a {@code BorderPane}'s top). The first bar is built before the window shows; after that, a new bar can
         * replace it whenever the screen changes.
         *
         * @throws IllegalStateException when a window with the default style already shows, when the window has another
         *     style, when called twice, or off the FX thread
         */
        public HeaderBar build() {
            FxThreads.requireFx();
            requireUsableWindow();
            built = true;
            if (stage.getStyle() != StageStyle.EXTENDED) {
                stage.initStyle(StageStyle.EXTENDED);
            }

            final HBox centerGroup = group(Pos.CENTER, center);
            // Stretched over the middle (HeaderBar's default for the centre), the group would block the drag there;
            // at its own width the rest is the bar's background, and HeaderBar centres the group on the whole window.
            centerGroup.setMaxWidth(Region.USE_PREF_SIZE);
            final HBox leftGroup = group(Pos.CENTER_LEFT, titleAndLeft());
            final HBox rightGroup = group(Pos.CENTER_RIGHT, right);
            // Which side has the system buttons is the system's to say (and known once the window shows), so the room
            // on each group's outer side follows the window's inset there.
            leftGroup
                    .paddingProperty()
                    .bind(outerGap(HeaderBar.leftSystemInsetProperty(stage)).map(gap -> new Insets(0, 0, 0, gap)));
            rightGroup
                    .paddingProperty()
                    .bind(outerGap(HeaderBar.rightSystemInsetProperty(stage)).map(gap -> new Insets(0, gap, 0, 0)));

            final HeaderBar bar = new HeaderBar(leftGroup, centerGroup, rightGroup);
            bar.getStyleClass().add(KitStyles.TITLE_BAR);
            KitStyles.install(bar);
            bar.setMinHeight(height);
            bar.setPrefHeight(height);
            HeaderBar.setSystemButtonHeight(stage, height);
            if (themeManager != null) {
                HeaderBar.systemColorSchemeProperty(stage)
                        .bind(themeManager
                                .currentProperty()
                                .map(theme -> theme.isDark() ? ColorScheme.DARK : ColorScheme.LIGHT));
            }
            return bar;
        }

        /**
         * A window already EXTENDED takes a new bar at any time (a screen swap: the sign-in screen's bar, then the
         * workspace's); a window with the default style only before it first shows, as JavaFX sets a style only then.
         */
        private void requireUsableWindow() {
            if (built) {
                throw new IllegalStateException("A TitleBar builder builds once: its nodes now sit in the first bar");
            }
            final StageStyle style = stage.getStyle();
            if (style == StageStyle.EXTENDED) {
                return;
            }
            if (style != StageStyle.DECORATED) {
                throw new IllegalStateException("A TitleBar needs a window with the default style, this one is " + style
                        + ": the bar makes it EXTENDED");
            }
            if (stage.isShowing()) {
                throw new IllegalStateException("The first TitleBar is built before the window shows:"
                        + " StageStyle.EXTENDED can only be set on a window that has not been shown");
            }
        }

        private List<Node> titleAndLeft() {
            if (title == null) {
                return left;
            }
            final Label titleLabel = new Label(title);
            titleLabel.getStyleClass().add(KitStyles.TITLE_BAR_TITLE);
            // A press on a label lands on its text node, which DRAGGABLE would not cover: the subtree type does.
            HeaderBar.setDragType(titleLabel, HeaderDragType.DRAGGABLE_SUBTREE);
            final List<Node> nodes = new ArrayList<>(left.size() + 1);
            nodes.add(titleLabel);
            nodes.addAll(left);
            return nodes;
        }

        /**
         * A group of the bar. Every node in a HeaderBar blocks the drag unless marked; DRAGGABLE covers the group's
         * blank parts and not its children, so the controls inside keep the mouse.
         */
        private static HBox group(Pos alignment, List<Node> nodes) {
            final HBox group = new HBox(SPACING);
            group.getChildren().setAll(nodes);
            group.setAlignment(alignment);
            HeaderBar.setDragType(group, HeaderDragType.DRAGGABLE);
            return group;
        }

        /** A little room beside system buttons on that side (an inset wider than zero), more at a bare window edge. */
        private static ObservableValue<Double> outerGap(ObservableValue<Dimension2D> systemInset) {
            return systemInset
                    .map(inset -> inset.getWidth() > 0 ? GAP_BESIDE_SYSTEM_BUTTONS : GAP_AT_WINDOW_EDGE)
                    .orElse(GAP_AT_WINDOW_EDGE);
        }

        private static List<Node> nodes(String group, Node[] nodes) {
            Objects.requireNonNull(nodes, group);
            for (Node node : nodes) {
                Objects.requireNonNull(node, () -> "a " + group + " node is null");
            }
            return List.of(nodes);
        }
    }
}
