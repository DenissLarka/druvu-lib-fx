package com.druvu.lib.fx.example.instruments;

import static org.assertj.core.api.Assertions.assertThat;

import com.druvu.lib.fx.theme.FxTheme;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * FXML smoke test: catches fx:id/controller/handler wiring mistakes at build time instead of at app startup, and the
 * page's manners in a narrow window.
 */
public class InstrumentsFxmlTest {

    @BeforeClass
    public void startToolkit() throws InterruptedException {
        final CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    public void testFxmlLoadsAndWiresController() throws IOException {
        final FXMLLoader loader = new FXMLLoader(InstrumentsController.class.getResource("instruments.fxml"));
        final Parent root = loader.load();

        assertThat(root).isNotNull();
        assertThat(loader.<InstrumentsController>getController()).isNotNull();
        assertThat(root.lookup("#table")).isNotNull();
        assertThat(root.lookup("#searchField")).isNotNull();
        assertThat(root.lookup("#maxPrice")).isNotNull();
    }

    /**
     * On a first start the page has two fifths of the window. The date picker, squeezed below what the themes' paddings
     * need, then laid itself out in every frame: 120 frames a second and a quarter of a core with nobody at the app.
     */
    @Test
    public void aNarrowPageDrawsNothingWhenLeftAlone() throws Exception {
        final AtomicInteger frames = new AtomicInteger();
        final CompletableFuture<Stage> shown = new CompletableFuture<>();
        Platform.setImplicitExit(false);
        Platform.runLater(() -> {
            try {
                Application.setUserAgentStylesheet(FxTheme.DEFAULT.stylesheet());
                final Parent page = FXMLLoader.load(InstrumentsController.class.getResource("instruments.fxml"));
                final Stage stage = new Stage();
                stage.setScene(new Scene(page, 500, 400));
                stage.show();
                page.requestFocus(); // away from the search field, whose caret blinks
                stage.getScene().addPostLayoutPulseListener(frames::incrementAndGet);
                shown.complete(stage);
            } catch (Exception failure) {
                shown.completeExceptionally(failure);
            }
        });
        final Stage stage = shown.get(10, TimeUnit.SECONDS);
        try {
            Thread.sleep(500); // the first layouts
            frames.set(0);
            Thread.sleep(500);
            assertThat(frames.get()).as("frames in half a second").isLessThan(10);
        } finally {
            Platform.runLater(stage::hide);
        }
    }
}
