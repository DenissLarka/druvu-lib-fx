package com.druvu.lib.fx.dock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.assertj.core.api.Assertions.within;

import com.druvu.lib.fx.FxTestToolkit;
import com.druvu.lib.fx.dock.DockLayout.Entry;
import com.druvu.lib.fx.dock.DockLayout.Leaf;
import com.druvu.lib.fx.dock.DockLayout.Split;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * Random work on a dock: five panels, docked, dragged, floated, hidden, brought back, and after every step what the
 * panels say has to be what the screen shows. The steps come from a seed, so a run that fails always fails; the first
 * that does is shortened to the fewest steps that still fail, and those are what the test reports.
 *
 * <p>A few seeds run in the gate. More of them by hand: {@code -Ddock.seeds=1-200}, in seconds without real windows:
 * {@code -Dglass.platform=Headless -Dprism.order=sw}.
 */
public class DockRandomTest {

    private static final int STEPS = 120;
    private static final int PANELS = 5;
    private static final DockPos[] SIDES = {DockPos.LEFT, DockPos.RIGHT, DockPos.TOP, DockPos.BOTTOM};

    /** Dividers land on pixels, and each split rounds for itself. */
    private static final double SHARE_TOLERANCE = 0.01;

    /** A divider's width, and the rounding at both its sides. */
    private static final double DIVIDER = 10;

    /** Shortening takes hundreds of runs, so only the first seed that fails gets it. */
    private boolean shortenedOnce;

    private enum Action {
        DOCK,
        DOCK_BESIDE,
        CLOSE,
        FLOAT,
        MAXIMIZE,
        REDOCK,
        APPLY,
        MOVE_DIVIDER,
        DRAG,
        CLOSE_WINDOW,
        RESIZE,
        RESIZE_AND_BACK,
        APPLY_THE_SAME,
        HIDE_AND_REDOCK
    }

    /** One step; what it needs is looked up when it runs, so it can be left out or follow any other step. */
    private record Step(Action action, int panel, int other, DockPos side, double x, double y) {

        static Step random(Random random) {
            return new Step(
                    Action.values()[random.nextInt(Action.values().length)],
                    random.nextInt(PANELS),
                    random.nextInt(PANELS),
                    SIDES[random.nextInt(SIDES.length)],
                    random.nextDouble(),
                    random.nextDouble());
        }
    }

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @DataProvider
    public Object[][] seeds() {
        final String[] range = System.getProperty("dock.seeds", "1-4").split("-");
        return LongStream.rangeClosed(Long.parseLong(range[0]), Long.parseLong(range[1]))
                .mapToObj(seed -> new Object[] {seed})
                .toArray(Object[][]::new);
    }

    @Test(dataProvider = "seeds")
    public void thePanelsSayWhatTheScreenShows(long seed) throws InterruptedException {
        final Random random = new Random(seed);
        final List<Step> steps = new ArrayList<>();
        for (int i = 0; i < STEPS; i++) {
            steps.add(Step.random(random));
        }
        final Optional<String> problem = problemOf(steps);
        if (problem.isPresent()) {
            final List<Step> shortest = shortenedOnce ? steps : shortened(steps);
            shortenedOnce = true;
            fail("seed " + seed + ": " + problemOf(shortest).orElse(problem.get()) + "\n  after "
                    + shortest.stream().map(Step::toString).collect(Collectors.joining("\n        ")));
        }
    }

    /** Leaves out ever smaller stretches of the steps for as long as the rest still fails. */
    private static List<Step> shortened(List<Step> failing) throws InterruptedException {
        List<Step> steps = failing;
        for (int stretch = steps.size() / 2; stretch > 0; stretch = stretch / 2) {
            int from = 0;
            while (from < steps.size()) {
                final List<Step> rest = new ArrayList<>(steps.subList(0, from));
                rest.addAll(steps.subList(Math.min(from + stretch, steps.size()), steps.size()));
                if (problemOf(rest).isPresent()) {
                    steps = rest;
                } else {
                    from += stretch;
                }
            }
        }
        return steps;
    }

    /** Runs the steps on a fresh dock; the first thing that is wrong, if anything is. */
    private static Optional<String> problemOf(List<Step> steps) throws InterruptedException {
        final Workspace workspace = FxTestToolkit.call(Workspace::new);
        try {
            for (Step step : steps) {
                try {
                    workspace.run(step);
                    workspace.check();
                } catch (AssertionError wrong) {
                    final Throwable cause = wrong.getCause() == null ? wrong : wrong.getCause();
                    return Optional.of(cause.toString().strip().replaceAll("\\s*\\n\\s*", " "));
                }
            }
            return Optional.empty();
        } finally {
            FxTestToolkit.runOnFx(workspace::close);
        }
    }

    /** The dock under test. Steps and checks have an FX turn each, as a person's clicks do. */
    private static final class Workspace {

        private final DockPane pane = new DockPane();
        private final List<DockNode> panels = new ArrayList<>();
        private final Stage stage = new Stage();

        Workspace() {
            for (int i = 0; i < PANELS; i++) {
                final String id = String.valueOf((char) ('a' + i));
                final DockNode node = new DockNode(new Label(id), id);
                node.setId(id);
                panels.add(node);
            }
            pane.apply(DockLayout.parse("H{0.3 a,0.7 V{0.6 H{0.5 b,0.5 c},0.4 H{0.5 d,0.5 e}}}"), panels);
            stage.setScene(new Scene(pane, 900, 600));
            stage.setX(500);
            stage.setY(200);
            stage.show();
            layoutPass();
        }

        void run(Step step) throws InterruptedException {
            final DockNode panel = panels.get(step.panel());
            final DockNode other = panels.get(step.other());
            switch (step.action()) {
                case DRAG -> drag(panel, step);
                case HIDE_AND_REDOCK -> hideAndRedock(panel);
                case RESIZE_AND_BACK -> resizeAndBack(step);
                case APPLY_THE_SAME -> {
                    final Optional<DockLayout> before = layout();
                    if (before.isPresent()) {
                        FxTestToolkit.runOnFx(() -> pane.apply(before.get(), panels));
                        assertSame("applied what is there", before.get());
                    }
                }
                default -> FxTestToolkit.runOnFx(() -> runAtOnce(step, panel, other));
            }
            FxTestToolkit.runOnFx(this::layoutPass);
        }

        private void runAtOnce(Step step, DockNode panel, DockNode other) {
            switch (step.action()) {
                case DOCK -> panel.dock(pane, step.side());
                case DOCK_BESIDE -> {
                    if (other != panel && other.isDocked()) {
                        panel.dock(pane, step.side(), other);
                    }
                }
                case CLOSE -> panel.close();
                case FLOAT -> panel.setFloating(true);
                case MAXIMIZE -> {
                    if (panel.isFloating()) {
                        panel.setMaximized(!panel.isMaximized());
                    }
                }
                case REDOCK -> {
                    if (!panel.isDocked()) {
                        pane.redock(panel, step.side());
                    }
                }
                case APPLY -> pane.apply(randomLayout(new Random(Double.doubleToLongBits(step.x()))), panels);
                case MOVE_DIVIDER -> moveDivider(step);
                case RESIZE -> resizeTo(300 + 900 * step.x(), 200 + 600 * step.y());
                case CLOSE_WINDOW -> {
                    if (panel.isFloating()) {
                        panel.getStage().hide();
                    }
                }
                default -> throw new IllegalStateException("not a single call: " + step.action());
            }
        }

        private void drag(DockNode panel, Step step) throws InterruptedException {
            if (!FxTestToolkit.call(() -> panel.isDocked() || panel.isFloating())) {
                return;
            }
            // A little outside the pane as well, where a drop leaves the panel floating.
            TitleBarDrag.start(panel).drop(TitleBarDrag.on(pane, step.x() * 1.1, step.y() * 1.1));
        }

        private void hideAndRedock(DockNode panel) throws InterruptedException {
            final Optional<DockLayout> before = layout();
            if (before.isEmpty() || !before.get().contains(panel.getId())) {
                return;
            }
            FxTestToolkit.runOnFx(() -> {
                panel.close();
                layoutPass();
            });
            FxTestToolkit.runOnFx(() -> pane.redock(panel, DockPos.RIGHT));
            assertSame("hid " + panel.getId() + " and brought it back", before.get());
        }

        private void resizeAndBack(Step step) throws InterruptedException {
            final Optional<DockLayout> before = layout();
            final double width = pane.getWidth();
            final double height = pane.getHeight();
            FxTestToolkit.runOnFx(() -> resizeTo(300 + 900 * step.x(), 200 + 600 * step.y()));
            FxTestToolkit.runOnFx(() -> resizeTo(width, height));
            if (before.isPresent()) {
                assertSame("resized and back", before.get());
            }
        }

        /** The pane without its window: a window's size is the system's to decide. */
        private void resizeTo(double width, double height) {
            pane.resize(width, height);
            layoutPass();
        }

        private void moveDivider(Step step) {
            final List<SplitPane> splits = splits();
            if (!splits.isEmpty()) {
                final SplitPane split = splits.get(step.other() % splits.size());
                if (!split.getDividers().isEmpty()) {
                    split.setDividerPosition(step.panel() % split.getDividers().size(), 0.2 + 0.6 * step.x());
                }
            }
        }

        /** What has to hold after every step. */
        void check() throws InterruptedException {
            FxTestToolkit.runOnFx(() -> {
                final List<String> onScreen = pane.dockLayout()
                        .map(layout -> List.copyOf(layout.ids()))
                        .orElse(List.of());
                for (DockNode panel : panels) {
                    final String id = panel.getId();
                    assertThat(panel.isDocked()).as(id + " docked").isEqualTo(onScreen.contains(id));
                    assertThat(panel.isFloating())
                            .as(id + " floating")
                            .isEqualTo(
                                    panel.getStage() != null && panel.getStage().isShowing());
                    assertThat(panel.isDocked() && panel.isFloating())
                            .as(id + " both docked and floating")
                            .isFalse();
                    assertThat(panel.isMaximized() && !panel.isFloating())
                            .as(id + " maximized without a window")
                            .isFalse();
                    if (panel.isDocked()) {
                        assertThat(panel.getScene())
                                .as(id + " in the pane's window")
                                .isSameAs(pane.getScene());
                        assertThat(pane.hiddenPlacements()).as("hidden").doesNotContainKey(id);
                    }
                }
                for (SplitPane split : splits()) {
                    checkSplit(split);
                }
            });
            assertThat(TitleBarDrag.popupsShowing())
                    .as("drop markers without a drag")
                    .isZero();
        }

        private void checkSplit(SplitPane split) {
            if (split != pane.getChildren().getFirst()) {
                assertThat(split.getItems()).as("a split inside another").hasSizeGreaterThan(1);
            }
            final double[] onScreen = split.getDividerPositions();
            final double[] kept = SplitShares.positions(split);
            double previous = 0;
            for (int i = 0; i < onScreen.length; i++) {
                assertThat(onScreen[i]).as("a divider after the one before it").isBetween(previous, 1.0);
                previous = onScreen[i];
                if (hasRoom(split, kept)) {
                    assertThat(onScreen[i])
                            .as("divider " + i + " of " + split.getItems().size() + " on screen, as the layout says")
                            .isCloseTo(kept[i], within(SHARE_TOLERANCE));
                }
            }
        }

        /** Whether the shares leave every panel its smallest size; if not, the split shows what it can. */
        private static boolean hasRoom(SplitPane split, double[] shares) {
            final boolean row = split.getOrientation() == Orientation.HORIZONTAL;
            final double size = row ? split.getWidth() : split.getHeight();
            for (int i = 0; i < split.getItems().size(); i++) {
                final Region item = (Region) split.getItems().get(i);
                final double from = i == 0 ? 0 : shares[i - 1];
                final double to = i == shares.length ? 1 : shares[i];
                if ((to - from) * size < (row ? item.minWidth(-1) : item.minHeight(-1)) + DIVIDER) {
                    return false;
                }
            }
            return true;
        }

        private void assertSame(String what, DockLayout expected) throws InterruptedException {
            FxTestToolkit.runOnFx(this::layoutPass);
            final DockLayout actual = layout().orElseThrow();
            assertThat(sameShape(flat(actual), flat(expected)))
                    .as(what + ": was " + expected.format() + ", is " + actual.format())
                    .isTrue();
        }

        /** A row inside a row looks the same as one row, and hiding a panel may turn the first into the second. */
        private static DockLayout flat(DockLayout layout) {
            if (!(layout instanceof Split split)) {
                return layout;
            }
            final List<Entry> entries = new ArrayList<>();
            for (Entry entry : split.entries()) {
                if (flat(entry.child()) instanceof Split inner && inner.orientation() == split.orientation()) {
                    inner.entries().forEach(each -> entries.add(new Entry(each.child(), each.share() * entry.share())));
                } else {
                    entries.add(new Entry(flat(entry.child()), entry.share()));
                }
            }
            return new Split(split.orientation(), entries);
        }

        private static boolean sameShape(DockLayout one, DockLayout other) {
            if (!(one instanceof Split split) || !(other instanceof Split against)) {
                return one.equals(other);
            }
            if (split.orientation() != against.orientation()
                    || split.entries().size() != against.entries().size()) {
                return false;
            }
            for (int i = 0; i < split.entries().size(); i++) {
                final Entry a = split.entries().get(i);
                final Entry b = against.entries().get(i);
                if (Math.abs(a.share() - b.share()) > SHARE_TOLERANCE || !sameShape(a.child(), b.child())) {
                    return false;
                }
            }
            return true;
        }

        private Optional<DockLayout> layout() throws InterruptedException {
            return FxTestToolkit.call(pane::dockLayout);
        }

        private List<SplitPane> splits() {
            final List<SplitPane> splits = new ArrayList<>();
            if (!pane.getChildren().isEmpty()) {
                collect((SplitPane) pane.getChildren().getFirst(), splits);
            }
            return splits;
        }

        private static void collect(SplitPane split, List<SplitPane> into) {
            into.add(split);
            split.getItems().stream()
                    .filter(SplitPane.class::isInstance)
                    .forEach(inner -> collect((SplitPane) inner, into));
        }

        private void layoutPass() {
            pane.applyCss();
            pane.layout();
        }

        void close() {
            panels.stream().filter(DockNode::isFloating).forEach(DockNode::close);
            stage.hide();
        }
    }

    /** Some of the panels, in a tree of splits. */
    private static DockLayout randomLayout(Random random) {
        final List<String> ids = new ArrayList<>(List.of("a", "b", "c", "d", "e"));
        Collections.shuffle(ids, random);
        return tree(ids.subList(0, 1 + random.nextInt(PANELS)), random, random.nextBoolean());
    }

    private static DockLayout tree(List<String> ids, Random random, boolean horizontal) {
        if (ids.size() == 1) {
            return new Leaf(ids.getFirst());
        }
        final int cut = 1 + random.nextInt(ids.size() - 1);
        final double share = 0.3 + 0.4 * random.nextDouble();
        return new Split(
                horizontal ? Orientation.HORIZONTAL : Orientation.VERTICAL,
                List.of(
                        new Entry(tree(ids.subList(0, cut), random, !horizontal), share),
                        new Entry(tree(ids.subList(cut, ids.size()), random, !horizontal), 1 - share)));
    }
}
