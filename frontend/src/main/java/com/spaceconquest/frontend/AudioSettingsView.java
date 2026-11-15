package com.spaceconquest.frontend;

import com.spaceconquest.engine.audio.AudioSynthesizer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.function.DoubleConsumer;

/**
 * Interactive UI panel for configuring audio volume levels, sound effects and acoustic synthesizer options.
 */
public class AudioSettingsView {

    private VBox root;
    private final Menubar menubar;
    private final AudioSynthesizer audioSynthesizer;

    private Slider masterVolumeSlider;
    private Slider sfxVolumeSlider;
    private Slider musicVolumeSlider;
    private CheckBox muteCheckBox;

    public AudioSettingsView(Menubar menubar, AudioSynthesizer audioSynthesizer) {
        this.menubar = menubar;
        this.audioSynthesizer = audioSynthesizer != null ? audioSynthesizer : new AudioSynthesizer();
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(15);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(12, 18, 38, 0.97); " +
                "-fx-border-color: #2980b9; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(600, 480);

        HBox header = buildHeader();
        GridPane grid = buildVolumeGrid();
        VBox testBox = buildTestCueSection();
        HBox footer = buildFooter();

        root.getChildren().addAll(header, grid, testBox, footer);
        root.setVisible(false);
    }

    private HBox buildHeader() {
        Text title = new Text(LocalizationCatalog.text("ui.audio.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 20));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        closeButton.setCursor(javafx.scene.Cursor.HAND);
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);
        return header;
    }

    private GridPane buildVolumeGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(14);
        grid.setPadding(new Insets(10));

        Label masterLabel = new Label(LocalizationCatalog.text("ui.audio.master_volume"));
        masterLabel.setTextFill(Color.LIGHTGREEN);
        masterVolumeSlider = createVolumeSlider(audioSynthesizer.getMasterVolume(), audioSynthesizer::setMasterVolume);
        grid.add(masterLabel, 0, 0);
        grid.add(masterVolumeSlider, 1, 0);

        Label sfxLabel = new Label(LocalizationCatalog.text("ui.audio.sound_effects"));
        sfxLabel.setTextFill(Color.LIGHTCYAN);
        sfxVolumeSlider = createVolumeSlider(audioSynthesizer.getSfxVolume(), audioSynthesizer::setSfxVolume);
        grid.add(sfxLabel, 0, 1);
        grid.add(sfxVolumeSlider, 1, 1);

        Label musicLabel = new Label(LocalizationCatalog.text("ui.audio.music_ambient"));
        musicLabel.setTextFill(Color.LIGHTCYAN);
        musicVolumeSlider = createVolumeSlider(audioSynthesizer.getMusicVolume(), audioSynthesizer::setMusicVolume);
        grid.add(musicLabel, 0, 2);
        grid.add(musicVolumeSlider, 1, 2);

        Label muteLabel = new Label(LocalizationCatalog.text("ui.audio.mute_label"));
        muteLabel.setTextFill(Color.LIGHTSALMON);
        muteCheckBox = new CheckBox(LocalizationCatalog.text("ui.audio.mute_all"));
        muteCheckBox.setCursor(javafx.scene.Cursor.HAND);
        muteCheckBox.setTextFill(Color.WHITE);
        muteCheckBox.setSelected(audioSynthesizer.isMuted());
        muteCheckBox.selectedProperty().addListener((obs, oldV, newV) -> {
            audioSynthesizer.setMuted(newV);
            if (menubar != null && menubar.getAudioPlaybackManager() != null) {
                menubar.getAudioPlaybackManager().setSoundEnabled(!newV);
            }
        });
        grid.add(muteLabel, 0, 3);
        grid.add(muteCheckBox, 1, 3);

        return grid;
    }

    private Slider createVolumeSlider(double initialValue, DoubleConsumer onChange) {
        Slider slider = new Slider(0.0, 1.0, initialValue);
        slider.setShowTickLabels(true);
        slider.setShowTickMarks(true);
        slider.setMajorTickUnit(0.2);
        slider.setCursor(javafx.scene.Cursor.HAND);
        slider.valueProperty().addListener((obs, oldV, newV) -> onChange.accept(newV.doubleValue()));
        return slider;
    }

    private VBox buildTestCueSection() {
        VBox testBox = new VBox(8);
        Label testLabel = new Label(LocalizationCatalog.text("ui.audio.test_cues"));
        testLabel.setTextFill(Color.LIGHTSKYBLUE);
        testLabel.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        HBox testButtonsRow1 = new HBox(10,
                createCueButton("ui.audio.cue.ui_click", AudioSynthesizer.EVENT_UI_CLICK),
                createCueButton("ui.audio.cue.laser_fire", AudioSynthesizer.EVENT_LASER_FIRE),
                createCueButton("ui.audio.cue.kinetic_fire", AudioSynthesizer.EVENT_KINETIC_FIRE)
        );

        HBox testButtonsRow2 = new HBox(10,
                createCueButton("ui.audio.cue.warp_transit", AudioSynthesizer.EVENT_WARP_TRANSIT),
                createCueButton("ui.audio.cue.explosion", AudioSynthesizer.EVENT_EXPLOSION),
                createCueButton("ui.audio.cue.victory_fanfare", AudioSynthesizer.EVENT_VICTORY_FANFARE)
        );

        testBox.getChildren().addAll(testLabel, testButtonsRow1, testButtonsRow2);
        return testBox;
    }

    private HBox buildFooter() {
        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button backToMenuBtn = new Button(LocalizationCatalog.text("ui.audio.back"));
        backToMenuBtn.setStyle("-fx-background-color: #34495e; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
        backToMenuBtn.setCursor(javafx.scene.Cursor.HAND);
        backToMenuBtn.setOnAction(e -> {
            hide();
            if (menubar != null && menubar.getGameMenuView() != null) {
                menubar.getGameMenuView().show();
            }
        });
        footer.getChildren().add(backToMenuBtn);
        return footer;
    }

    private Button createCueButton(String fieldId, String cueEvent) {
        Button btn = new Button(LocalizationCatalog.text(fieldId));
        btn.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px; -fx-cursor: hand;");
        btn.setCursor(javafx.scene.Cursor.HAND);
        btn.setOnAction(e -> audioSynthesizer.triggerCue(cueEvent));
        return btn;
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        root.setVisible(true);
        root.toFront();
        if (menubar != null) {
            menubar.openPage();
        }
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }
}
