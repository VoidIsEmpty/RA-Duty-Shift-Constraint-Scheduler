package com.ernesto;

import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class App extends Application {

    private final ObservableList<StaffMember> staffPool = FXCollections.observableArrayList();
    private final ObservableList<ShiftRow> scheduleRows = FXCollections.observableArrayList();
    private ShiftCalendar currentCalendar;
    private int activeYear = 2026;
    private int activeMonth = 12;

    @Override
    public void start(Stage stage) {
        // Seed sample RAs so the demo works immediately
        staffPool.addAll(
                new StaffMember("RA01", "Alex", 12),
                new StaffMember("RA02", "Jordan", 12),
                new StaffMember("RA03", "Taylor", 12)
        );

        // Left pane: Staff management
        ListView<StaffMember> staffListView = new ListView<>(staffPool);
        staffListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(StaffMember item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null :
                        item.getName() + " (Max: " + item.getMaxShiftsPerMonth()
                                + ", Assigned: " + item.getAssignedShiftsCount()
                                + ", Off: " + item.getUnavailableDates().size() + ")");
            }
        });

        TextField nameField = new TextField();
        nameField.setPromptText("RA Name");
        Spinner<Integer> maxShiftsSpinner = new Spinner<>(1, 31, 10);
        maxShiftsSpinner.setPrefWidth(80);
        Button addStaffBtn = new Button("Add RA");
        addStaffBtn.setOnAction(e -> {
            String name = nameField.getText().trim();
            if (!name.isEmpty()) {
                String id = "RA" + String.format("%02d", staffPool.size() + 1);
                staffPool.add(new StaffMember(id, name, maxShiftsSpinner.getValue()));
                nameField.clear();
            }
        });

        HBox addStaffBox = new HBox(8, nameField, maxShiftsSpinner, addStaffBtn);
        Label unavailableDateLabel = new Label("Block Unavailable Date");
        unavailableDateLabel.setWrapText(true);
        unavailableDateLabel.setPrefWidth(90);
        DatePicker unavailableDatePicker = new DatePicker(LocalDate.of(activeYear, activeMonth, 1));
        unavailableDatePicker.setPrefWidth(110);
        Button markUnavailableBtn = new Button("Mark Unavailable");
        markUnavailableBtn.setOnAction(e -> {
            StaffMember selectedStaff = staffListView.getSelectionModel().getSelectedItem();
            LocalDate unavailableDate = unavailableDatePicker.getValue();
            if (selectedStaff != null && unavailableDate != null) {
                selectedStaff.addUnavailableDate(unavailableDate);
                staffListView.refresh();
            }
        });
        HBox unavailableDateBox = new HBox(8, unavailableDateLabel, unavailableDatePicker, markUnavailableBtn);
        VBox leftPane = new VBox(10, new Label("Resident Assistants"), staffListView, addStaffBox,
                unavailableDateBox);
        leftPane.setPadding(new Insets(10));
        leftPane.setPrefWidth(370);

        // Top bar: Month/Year + Generate + Fairness Score
        Spinner<Integer> yearSpinner = new Spinner<>(2024, 2030, activeYear);
        yearSpinner.setPrefWidth(90);
        ComboBox<Integer> monthBox = new ComboBox<>(FXCollections.observableArrayList(
                1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        monthBox.setValue(activeMonth);

        Label statusLabel = new Label("Ready to generate schedule.");
        Button generateBtn = new Button("Generate Schedule");

        // Center: Schedule Table
        TableView<ShiftRow> scheduleTable = new TableView<>(scheduleRows);
        TableColumn<ShiftRow, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().date));
        dateCol.setPrefWidth(140);

        TableColumn<ShiftRow, String> staffCol = new TableColumn<>("Assigned RA(s)");
        staffCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().staffNames));
        staffCol.setPrefWidth(320);

        scheduleTable.getColumns().addAll(List.of(dateCol, staffCol));

        generateBtn.setOnAction(e -> {
            activeYear = yearSpinner.getValue();
            activeMonth = monthBox.getValue();

            // Reset assigned counts before re-solving
            List<StaffMember> freshPool = new ArrayList<>();
            for (StaffMember s : staffPool) {
                StaffMember copy = new StaffMember(s.getId(), s.getName(), s.getMaxShiftsPerMonth());
                copy.setUnavailableDates(new ArrayList<>(s.getUnavailableDates()));
                freshPool.add(copy);
            }

            currentCalendar = new ShiftCalendar(activeYear, activeMonth);
            ScheduleSolver solver = new ScheduleSolver(freshPool, currentCalendar);
            boolean success = solver.generateSchedule(activeYear, activeMonth);

            staffPool.setAll(freshPool);
            scheduleRows.clear();
            YearMonth ym = YearMonth.of(activeYear, activeMonth);
            for (int day = 1; day <= ym.lengthOfMonth(); day++) {
                LocalDate date = ym.atDay(day);
                List<StaffMember> assigned = currentCalendar.getStaffForDate(date);
                String names = assigned.isEmpty()
                        ? "UNASSIGNED"
                        : assigned.stream().map(StaffMember::getName).collect(Collectors.joining(", "));
                scheduleRows.add(new ShiftRow(date.toString(), names));
            }

            statusLabel.setText((success ? "Schedule generated!" : "Partial schedule (constraints tight).")
                    + String.format(" Fairness Score: %.2f", solver.calculateFairnessScore()));
        });

        // Export buttons
        Button exportCsvBtn = new Button("Export CSV");
        exportCsvBtn.setOnAction(e -> exportSchedule(stage, true, statusLabel));
        Button exportJsonBtn = new Button("Export JSON");
        exportJsonBtn.setOnAction(e -> exportSchedule(stage, false, statusLabel));

        HBox topBar = new HBox(10,
                new Label("Year:"), yearSpinner,
                new Label("Month:"), monthBox,
                generateBtn, exportCsvBtn, exportJsonBtn);
        topBar.setPadding(new Insets(10));

        VBox centerPane = new VBox(10, statusLabel, scheduleTable);
        centerPane.setPadding(new Insets(10));
        VBox.setVgrow(scheduleTable, Priority.ALWAYS);

        BorderPane root = new BorderPane();
        root.setTop(topBar);
        root.setLeft(leftPane);
        root.setCenter(centerPane);

        stage.setTitle("RA Duty & Shift Constraint Scheduler");
        stage.setScene(new Scene(root, 860, 540));
        stage.show();
    }

    private void exportSchedule(Stage stage, boolean csv, Label statusLabel) {
        if (currentCalendar == null) {
            statusLabel.setText("Generate a schedule before exporting.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName(csv ? "schedule.csv" : "schedule.json");
        File file = chooser.showSaveDialog(stage);
        if (file != null) {
            try {
                if (csv) {
                    ScheduleExporter.writeCsv(currentCalendar, activeYear, activeMonth, file.toPath());
                } else {
                    ScheduleExporter.writeJson(currentCalendar, activeYear, activeMonth, file.toPath());
                }
                statusLabel.setText("Exported to " + file.getName());
            } catch (IOException ex) {
                statusLabel.setText("Export failed: " + ex.getMessage());
            }
        }
    }

    public static class ShiftRow {
        private final String date;
        private final String staffNames;

        public ShiftRow(String date, String staffNames) {
            this.date = date;
            this.staffNames = staffNames;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}