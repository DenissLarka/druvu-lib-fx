package com.druvu.lib.fx.prefs;

import static com.druvu.lib.fx.FxTestToolkit.runOnFx;
import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.FxTestToolkit;
import java.util.concurrent.atomic.AtomicInteger;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** The wait of a {@link DelayedSave} while the app runs; the save on a quit is {@link SaveOnQuitTest}'s. */
public class DelayedSaveTest {

    /** Well past the 300 ms a save waits. */
    private static final long LONGER_THAN_THE_WAIT = 600;

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void aBurstOfChangesCostsOneSave() throws InterruptedException {
        final AtomicInteger saves = new AtomicInteger();
        runOnFx(() -> {
            final DelayedSave save = new DelayedSave(saves::incrementAndGet);
            for (int change = 0; change < 100; change++) {
                save.changed();
            }
            assertThat(saves).as("saved before the burst ended").hasValue(0);
        });

        Thread.sleep(LONGER_THAN_THE_WAIT);

        assertThat(saves).hasValue(1);
    }

    @Test
    public void savingNowLeavesNothingWaiting() throws InterruptedException {
        final AtomicInteger saves = new AtomicInteger();
        runOnFx(() -> {
            final DelayedSave save = new DelayedSave(saves::incrementAndGet);
            save.changed();
            save.saveNow();
            assertThat(saves).as("saved at once").hasValue(1);
        });

        Thread.sleep(LONGER_THAN_THE_WAIT);

        assertThat(saves).as("saved a second time").hasValue(1);
    }
}
