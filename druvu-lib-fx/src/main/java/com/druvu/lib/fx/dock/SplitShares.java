package com.druvu.lib.fx.dock;

import java.util.Arrays;
import javafx.beans.InvalidationListener;
import javafx.collections.ListChangeListener;
import javafx.scene.control.SplitPane;

/**
 * Keeps a {@link SplitPane}'s dividers at their shares across resizes (a druvu addition, not from DockFX).
 *
 * <p>JavaFX's SplitPaneSkin hands a size change to its panels round-robin ("adds/subtracts a little to each panel on
 * every resize"), which walks every divider toward the middle; an app whose scene is laid out at its default size
 * before the window takes its restored one walked a restored layout a step toward 50/50 on every start (measured in
 * the wealth app). The skin honours an explicitly set position for exactly the next layout, so a size change
 * re-asserts the kept shares right before that layout. A position someone sets - a drag, the app - is the new share to
 * keep. What a layout writes back is not: it is rounded to pixels, or squeezed while the window is too small for its
 * panels, and a window resized by hand would round and squeeze the shares away.
 *
 * @author Deniss Larka <br>
 *     on 26 Sep 2026
 */
final class SplitShares {

    private final SplitPane split;
    private final Runnable changed;
    private double[] shares;
    /** While true, a moving divider is this class or the skin at work, and nobody's wish. */
    private boolean keeping;

    /** Whether the next layout has to put the dividers back at their shares. */
    private boolean toReassert;

    private SplitShares(SplitPane split, Runnable changed) {
        this.split = split;
        this.changed = changed;
        this.shares = split.getDividerPositions();
        final InvalidationListener sizeChanged = observable -> reassertInLayout();
        split.widthProperty().addListener(sizeChanged);
        split.heightProperty().addListener(sizeChanged);
        split.getDividers().forEach(this::watch);
        split.getDividers().addListener((ListChangeListener<SplitPane.Divider>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(this::watch);
            }
            adopt();
        });
    }

    /**
     * To call for every split when the dock has changed. A new one gets its keeper, which it carries in its properties,
     * so their lifetimes match. One that has a keeper gets its shares back: a panel it had to squeeze may have room now.
     */
    static void keep(SplitPane split, Runnable changed) {
        if (split.getProperties().get(SplitShares.class) instanceof SplitShares keeper) {
            keeper.reassertInLayout();
        } else {
            split.getProperties().put(SplitShares.class, new SplitShares(split, changed));
        }
    }

    /** The splits to build a dock from: they tell their keeper when they lay themselves out. */
    static SplitPane newSplit() {
        return new SplitPane() {
            @Override
            protected void layoutChildren() {
                if (getProperties().get(SplitShares.class) instanceof SplitShares keeper) {
                    keeper.layOut(super::layoutChildren);
                } else {
                    super.layoutChildren();
                }
            }
        };
    }

    /** The kept shares when the split has a keeper, else the actual divider positions. */
    static double[] positions(SplitPane split) {
        return split.getProperties().get(SplitShares.class) instanceof SplitShares keeper
                ? keeper.shares.clone()
                : split.getDividerPositions();
    }

    private void watch(SplitPane.Divider divider) {
        divider.positionProperty().addListener(observable -> adopt());
    }

    private void reassertInLayout() {
        toReassert = true;
        reassert();
    }

    private void reassert() {
        if (shares.length != split.getDividers().size()) {
            return;
        }
        // The skin marks a divider explicit only when its position listener sees a change; an
        // equal value would leave the divider to the resize distribution. Nudge, then set.
        keepDuring(true, () -> {
            for (int i = 0; i < shares.length; i++) {
                split.setDividerPosition(i, Math.nextUp(shares[i]));
                split.setDividerPosition(i, shares[i]);
            }
        });
    }

    /**
     * The skin stops a divider at the next one, and after a size change looks at where that one was before. So each
     * divider after the first takes one more try. Dividers that are out of order, or not placed yet, are no shares to
     * keep: there the layout's result is the better one.
     */
    private void layOut(Runnable layout) {
        keepDuring(inOrder(shares), layout);
        for (int i = 1; toReassert && i < shares.length; i++) {
            reassert();
            keepDuring(inOrder(shares), layout);
        }
        toReassert = false;
    }

    private void keepDuring(boolean keep, Runnable moves) {
        keeping = keep;
        try {
            moves.run();
        } finally {
            keeping = false;
        }
    }

    private static boolean inOrder(double[] positions) {
        double previous = 0;
        for (double position : positions) {
            if (!(position > previous)) {
                return false;
            }
            previous = position;
        }
        return previous < 1;
    }

    private void adopt() {
        if (keeping) {
            return;
        }
        final double[] now = split.getDividerPositions();
        if (!Arrays.equals(now, shares)) {
            shares = now;
            changed.run();
        }
    }
}
