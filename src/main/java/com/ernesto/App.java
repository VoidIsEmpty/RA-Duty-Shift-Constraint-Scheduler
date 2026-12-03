package com.ernesto;

import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
        Button unavailableToggleBtn = new Button();
        Runnable updateUnavailableToggleText = () -> {
            StaffMember selectedStaff = staffListView.getSelectionModel().getSelectedItem();
            LocalDate unavailableDate = unavailableDatePicker.getValue();
            boolean isUnavailable = selectedStaff != null && unavailableDate != null
                    && selectedStaff.getUnavailableDates().contains(unavailableDate);
            unavailableToggleBtn.setText(isUnavailable ? "Mark Available" : "Mark Unavailable");
        };
        unavailableToggleBtn.setOnAction(e -> {
            StaffMember selectedStaff = staffListView.getSelectionModel().getSelectedItem();
            LocalDate unavailableDate = unavailableDatePicker.getValue();
            if (selectedStaff == null || unavailableDate == null) {
                return;
            }

            if (selectedStaff.getUnavailableDates().contains(unavailableDate)) {
                List<LocalDate> updatedUnavailableDates =
                        new ArrayList<>(selectedStaff.getUnavailableDates());
                updatedUnavailableDates.remove(unavailableDate);
                selectedStaff.setUnavailableDates(updatedUnavailableDates);
            } else {
                selectedStaff.addUnavailableDate(unavailableDate);
            }
            staffListView.refresh();
            updateUnavailableToggleText.run();
        });
        staffListView.getSelectionModel().selectedItemProperty()
                .addListener((observable, oldValue, newValue) -> updateUnavailableToggleText.run());
        unavailableDatePicker.valueProperty()
                .addListener((observable, oldValue, newValue) -> updateUnavailableToggleText.run());
        updateUnavailableToggleText.run();

        HBox unavailableDateBox = new HBox(
                8, unavailableDateLabel, unavailableDatePicker, unavailableToggleBtn);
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

        GridPane calendarGrid = new GridPane();
        refreshCalendarGrid(calendarGrid, activeYear, activeMonth, null);
        Runnable refreshForSelectedMonth = () -> {
            activeYear = yearSpinner.getValue();
            activeMonth = monthBox.getValue();
            currentCalendar = null;
            refreshCalendarGrid(calendarGrid, activeYear, activeMonth, null);
            statusLabel.setText("Ready to generate schedule.");
        };
        yearSpinner.valueProperty()
                .addListener((observable, oldValue, newValue) -> refreshForSelectedMonth.run());
        monthBox.valueProperty()
                .addListener((observable, oldValue, newValue) -> refreshForSelectedMonth.run());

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
            updateUnavailableToggleText.run();
            refreshCalendarGrid(calendarGrid, activeYear, activeMonth, currentCalendar);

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

        VBox centerPane = new VBox(10, statusLabel, calendarGrid);
        centerPane.setPadding(new Insets(10));
        VBox.setVgrow(calendarGrid, Priority.ALWAYS);

        BorderPane root = new BorderPane();
        root.setTop(topBar);
        root.setLeft(leftPane);
        root.setCenter(centerPane);

        stage.setTitle("RA Duty & Shift Constraint Scheduler");
        stage.setScene(new Scene(root, 860, 540));
        stage.show();
    }

    private void refreshCalendarGrid(
            GridPane calendarGrid, int year, int month, ShiftCalendar calendar) {
        calendarGrid.getChildren().clear();
        calendarGrid.getColumnConstraints().clear();
        calendarGrid.getRowConstraints().clear();

        for (int column = 0; column < 7; column++) {
            ColumnConstraints columnConstraints = new ColumnConstraints();
            columnConstraints.setPercentWidth(100.0 / 7);
            columnConstraints.setHgrow(Priority.ALWAYS);
            calendarGrid.getColumnConstraints().add(columnConstraints);
        }

        RowConstraints headerRow = new RowConstraints(28);
        headerRow.setVgrow(Priority.NEVER);
        calendarGrid.getRowConstraints().add(headerRow);

        String[] dayHeaders = {"S", "M", "T", "W", "T", "F", "S"};
        for (int column = 0; column < dayHeaders.length; column++) {
            Label header = new Label(dayHeaders[column]);
            header.setMaxWidth(Double.MAX_VALUE);
            header.setAlignment(Pos.CENTER);
            header.setStyle("-fx-font-weight: bold; -fx-background-color: #e8e8e8;");
            GridPane.setHgrow(header, Priority.ALWAYS);
            calendarGrid.add(header, column, 0);
        }

        YearMonth yearMonth = YearMonth.of(year, month);
        int firstDayColumn = yearMonth.atDay(1).getDayOfWeek().getValue() % 7;
        int weekCount = (firstDayColumn + yearMonth.lengthOfMonth() + 6) / 7;
        for (int week = 0; week < weekCount; week++) {
            RowConstraints weekRow = new RowConstraints(65);
            weekRow.setVgrow(Priority.ALWAYS);
            calendarGrid.getRowConstraints().add(weekRow);
        }

        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            int cellIndex = firstDayColumn + day - 1;
            int column = cellIndex % 7;
            int row = cellIndex / 7 + 1;
            LocalDate date = yearMonth.atDay(day);

            Label dayNumber = new Label(Integer.toString(day));
            dayNumber.setStyle("-fx-font-weight: bold;");
            Label assignmentLabel = new Label();
            assignmentLabel.setWrapText(true);
            if (calendar != null) {
                List<StaffMember> assignedStaff = calendar.getStaffForDate(date);
                String assignment = assignedStaff.isEmpty()
                        ? "NO RA AVAILABLE WITH GIVEN SCHEDULE"
                        : assignedStaff.stream()
                                .map(StaffMember::getName)
                                .collect(Collectors.joining(", "));
                assignmentLabel.setText(assignment);
            }

            VBox dayCell = new VBox(4, dayNumber, assignmentLabel);
            dayCell.setPadding(new Insets(5));
            dayCell.setMaxWidth(Double.MAX_VALUE);
            dayCell.setStyle("-fx-border-color: #c0c0c0; -fx-border-width: 0.5;");
            GridPane.setHgrow(dayCell, Priority.ALWAYS);
            GridPane.setVgrow(dayCell, Priority.ALWAYS);
            calendarGrid.add(dayCell, column, row);
        }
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

    public static void main(String[] args) {
        launch(args);
    }
}