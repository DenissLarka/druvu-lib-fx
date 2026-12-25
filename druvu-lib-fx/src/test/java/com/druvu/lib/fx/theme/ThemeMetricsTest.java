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
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * The kit's control size holds in every theme it offers: switching themes changes colours, never a layout. The checks
 * compare sizes with each other, not with a number, so they hold whatever font the machine renders.
 *
 * @author Deniss Larka <br>
 *     on 25 Dec 2026
 */
public class ThemeMetricsTest {

    private static final double CURSOR_WIDTH = 1;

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

    @Test
    public void aDatePickerInANarrowRowStillShowsItsWholeDate() throws InterruptedException {
        runOnFx(() -> {
            final ThemeManager themes = new ThemeManager();
            for (FxTheme theme : FxTheme.values()) {
                themes.apply(theme);
                final DatePicker picker = new DatePicker(LocalDate.of(2026, 12, 25));
                showWithCssAndLayout(List.of(narrowRow(picker)));

                assertThat(picker.getWidth())
                        .as("%s: the picker's width against its date and its button", theme)
                        .isGreaterThanOrEqualTo(widthOfDateAndButton(picker));
            }
        });
    }

    private static double widthOfDateAndButton(DatePicker picker) {
        final TextField field = picker.getEditor();
        final double date = field.lookup(".text").getLayoutBounds().getWidth();
        final double paddings = field.getInsets().getLeft() + field.getInsets().getRight();
        final Region button = (Region) picker.lookup(".arrow-button");
        return date + paddings + button.getWidth();
    }

    /**
     * JavaFX's text field, with no room for its cursor, asks for a new layout in every layout: the window never rests.
     */
    @Test
    public void everyFieldKeepsRoomForItsTextInANarrowRow() throws InterruptedException {
        runOnFx(() -> {
            final ThemeManager themes = new ThemeManager();
            for (FxTheme theme : FxTheme.values()) {
                themes.apply(theme);
                controlsWithATextField().forEach((name, control) -> {
                    showWithCssAndLayout(List.of(narrowRow(control)));

                    final Region field = (Region) control.lookup(".text-field");
                    final double paddings =
                            field.getInsets().getLeft() + field.getInsets().getRight();
                    assertThat(field.getWidth() - paddings)
                            .as("%s: the room for the text in a %s", theme, name)
                            .isGreaterThan(CURSOR_WIDTH);
                });
            }
        });
    }

    private static Map<String, Control> controlsWithATextField() {
        final PasswordField password = new PasswordField();
        password.setText("secret");
        final Spinner<Integer> spinner = new Spinner<>(0, 5000, 1250);
        spinner.setEditable(true);
        final ComboBox<String> comboBox = new ComboBox<>();
        comboBox.setEditable(true);
        comboBox.setValue("Equity");
        final Map<String, Control> controls = new LinkedHashMap<>();
        controls.put("TextField", new TextField("some text"));
        controls.put("PasswordField", password);
        controls.put("Spinner", spinner);
        controls.put("editable ComboBox", comboBox);
        controls.put("DatePicker", new DatePicker(LocalDate.of(2026, 12, 25)));
        return controls;
    }

    /** A row with no room, so that the control gets its minimum width. */
    private static HBox narrowRow(Control control) {
        final HBox row = new HBox(control);
        row.setMaxWidth(1);
        return row;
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
