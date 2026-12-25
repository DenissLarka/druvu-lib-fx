package com.druvu.lib.fx.theme;

import static com.druvu.lib.fx.FxTestToolkit.runOnFx;
import static org.assertj.core.api.Assertions.assertThat;

import atlantafx.base.theme.Dracula;
import com.druvu.lib.fx.FxTestToolkit;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * The kit's control size holds in every theme it offers: switching themes changes colours, never a layout. The checks
 * compare heights with each other, not with a number, so they hold whatever font the machine renders.
 *
 * @author Deniss Larka <br>
 *     on 25 Dec 2026
 */
public class ThemeMetricsTest {

    @BeforeClass
    public void startToolkit() {
        FxTestToolkit.ensureStarted();
    }

    @AfterClass(alwaysRun = true)
    public void restoreDefaultStylesheet() throws InterruptedException {
        FxTestToolkit.resetUserAgentStylesheet();
    }

    @Test
    public void everyThemeGivesItsInputControlsOneHeight() throws InterruptedException {
        runOnFx(() -> {
            final ThemeManager themes = new ThemeManager();
            final Map<FxTheme, Double> buttonHeightByTheme = new LinkedHashMap<>();
            for (FxTheme theme : FxTheme.values()) {
                themes.apply(theme);
                final Map<String, Region> controls = inputControls();
                showWithCssAndLayout(controls.values());

                final double buttonHeight = controls.get("Button").getHeight();
                controls.forEach((name, control) -> assertThat(control.getHeight())
                        .as("%s: %s", theme, name)
                        .isEqualTo(buttonHeight));
                buttonHeightByTheme.put(theme, buttonHeight);
            }
            // Cupertino pads its controls less than the others in AtlantaFX: the kit's size must win there too.
            assertThat(buttonHeightByTheme.values().stream().distinct())
                    .as("the button height per theme: %s", buttonHeightByTheme)
                    .hasSize(1);
        });
    }

    @Test
    public void theKitsControlsAreTwoPixelsSlimmerThanAtlantaFxsOwn() throws InterruptedException {
        runOnFx(() -> {
            // AtlantaFX's own Dracula from its jar against the kit's compile of the same source, on the same font.
            Application.setUserAgentStylesheet(new Dracula().getUserAgentStylesheet());
            final Button atlantaFxButton = new Button("Connect");
            showWithCssAndLayout(List.of(atlantaFxButton));

            new ThemeManager().apply(FxTheme.DRACULA);
            final Button kitButton = new Button("Connect");
            showWithCssAndLayout(List.of(kitButton));

            assertThat(kitButton.getHeight()).isEqualTo(atlantaFxButton.getHeight() - 2);
        });
    }

    /** One of each input control the themes size from the same padding, each with a value so its text is measured. */
    private static Map<String, Region> inputControls() {
        final ComboBox<String> comboBox = new ComboBox<>();
        comboBox.getItems().add("Druvu Dark");
        comboBox.setValue("Druvu Dark");
        final ChoiceBox<String> choiceBox = new ChoiceBox<>();
        choiceBox.getItems().add("Live");
        choiceBox.setValue("Live");
        final Map<String, Region> controls = new LinkedHashMap<>();
        controls.put("Button", new Button("Connect"));
        controls.put("ToggleButton", new ToggleButton("Market feed"));
        controls.put("MenuButton", new MenuButton("Account"));
        controls.put("SplitMenuButton", new SplitMenuButton());
        controls.put("ComboBox", comboBox);
        controls.put("ChoiceBox", choiceBox);
        controls.put("TextField", new TextField("search"));
        controls.put("PasswordField", new PasswordField());
        controls.put("DatePicker", new DatePicker(LocalDate.of(2026, 12, 25)));
        controls.put("Spinner", new Spinner<Integer>(0, 100, 5));
        return controls;
    }

    /** CSS and layout are only computed for nodes in a shown scene: show the controls in one, then hide it. */
    private static void showWithCssAndLayout(Iterable<? extends Region> controls) {
        final VBox root = new VBox();
        controls.forEach(root.getChildren()::add);
        final Stage stage = new Stage();
        stage.setScene(new Scene(root, 400, 600));
        stage.show();
        root.applyCss();
        root.layout();
        stage.hide();
    }
}
