package com.druvu.lib.fx.prefs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.druvu.lib.fx.dock.DockLayout;
import com.druvu.lib.fx.dock.DockLayout.Split;
import com.druvu.lib.fx.prefs.QuitRightAfterAChange.Way;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

/**
 * A change made right before the app quits is saved: the window's place and the dock's layout wait 300 ms for a burst
 * of changes to end, and a quit inside that wait lost the last one. Each case is an app in a JVM of its own, because
 * the toolkit of this one must never exit.
 */
public class SaveOnQuitTest {

    @DataProvider(parallel = true)
    public Object[][] waysToQuit() {
        final Way[] ways = Way.values();
        final Object[][] rows = new Object[ways.length][];
        for (int i = 0; i < ways.length; i++) {
            rows[i] = new Object[] {ways[i]};
        }
        return rows;
    }

    @Test(dataProvider = "waysToQuit")
    public void theLastChangeBeforeAQuitIsSaved(Way way) throws IOException, InterruptedException {
        final Path folder = Files.createTempDirectory("druvu-quit");
        final Path file = folder.resolve("preferences.properties");
        final Path output = folder.resolve("output.txt");
        final Process app = new ProcessBuilder(
                        ProcessHandle.current().info().command().orElseThrow(),
                        "--enable-native-access=javafx.graphics,ALL-UNNAMED",
                        "-cp",
                        System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")),
                        QuitRightAfterAChange.class.getName(),
                        file.toString(),
                        way.name())
                .redirectErrorStream(true)
                .redirectOutput(new File(output.toString()))
                .start();
        try {
            assertThat(app.waitFor(30, TimeUnit.SECONDS)).as("the app quit").isTrue();
            assertThat(app.exitValue()).as(Files.readString(output)).isZero();

            final Prefs saved = new Prefs(file);
            assertThat(saved.getDouble("window.x", -1)).as("the window's place").isEqualTo(540);
            final Split split = (Split) DockLayout.parse(saved.get("dock.layout", "none"));
            assertThat(split.entries().getFirst().share())
                    .as("the divider's place")
                    .isCloseTo(0.2, within(0.02));
        } finally {
            app.destroyForcibly();
            Files.deleteIfExists(file);
            Files.deleteIfExists(output);
            Files.deleteIfExists(folder);
        }
    }
}
