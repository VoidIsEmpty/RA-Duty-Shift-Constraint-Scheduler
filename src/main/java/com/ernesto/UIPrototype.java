package com.ernesto;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class UIPrototype extends Application {

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("RA Duty & Shift Constraint Scheduler - UI Prototype");

        // Root layout
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(15));

        // Top Toolbar: Month/Year selector & Generate button
        HBox topBar = new HBox(15);
        topBar.setPadding(new Insets(0, 0, 15, 0));
        ComboBox<String> monthCombo = new ComboBox<>();
        monthCombo.getItems().addAll("November 2026", "December 2026", "January 2027");
        monthCombo.setValue("November 2026");
        
        Button generateBtn = new Button("Generate Optimized Schedule");
        generateBtn.setStyle("-fx-base: #2b78e4; -fx-text-fill: white;");
        topBar.getChildren().addAll(new Label("Target Month:"), monthCombo, generateBtn);
        root.setTop(topBar);

        // Left Sidebar: Staff Pool & Constraints Table
        VBox leftSidebar = new VBox(10);
        leftSidebar.setPadding(new Insets(0, 15, 0, 0));
        leftSidebar.setPrefWidth(220);
        Label staffLabel = new Label("Staff Pool & Load");
        staffLabel.setStyle("-fx-font-weight: bold;");
        
        ListView<String> staffList = new ListView<>();
        staffList.getItems().addAll(
            "Alex M. (Max: 4 | Assigned: 3)",
            "Jordan T. (Max: 4 | Assigned: 4)",
            "Sam K. (Max: 5 | Assigned: 3)",
            "Taylor R. (Max: 4 | Assigned: 2)"
        );
        leftSidebar.getChildren().addAll(staffLabel, staffList);
        root.setLeft(leftSidebar);

        // Center: Calendar Grid Mockup (GridPane)
        GridPane calendarGrid = new GridPane();
        calendarGrid.setHgap(8);
        calendarGrid.setVgap(8);
        
        // Add header row for days of the week
        String[] days = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        for (int i = 0; i < 7; i++) {
            Label dayHeader = new Label(days[i]);
            dayHeader.setStyle("-fx-font-weight: bold; -fx-alignment: center;");
            calendarGrid.add(dayHeader, i, 0);
        }

        // Add sample calendar cells with mock duty assignments
        for (int row = 1; row <= 4; row++) {
            for (int col = 0; col < 7; col++) {
                int dayNum = (row - 1) * 7 + col + 1;
                if (dayNum <= 30) {
                    VBox cell = new VBox(3);
                    cell.setPadding(new Insets(8));
                    cell.setStyle("-fx-border-color: #bdc3c7; -fx-background-color: #f8f9fa; -fx-background-radius: 4;");
                    cell.setPrefSize(100, 80);
                    
                    Label dateLbl = new Label("Nov " + dayNum);
                    dateLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 11px;");
                    
                    Label dutyLbl = new Label(col >= 5 ? "Duty: Alex, Sam" : "Duty: Jordan");
                    dutyLbl.setStyle("-fx-font-size: 10px; -fx-text-fill: #2c3e50;");
                    
                    cell.getChildren().addAll(dateLbl, dutyLbl);
                    calendarGrid.add(cell, col, row);
                }
            }
        }
        root.setCenter(calendarGrid);

        // Bottom Bar: Validation & Fairness Metrics
        HBox bottomBar = new HBox(20);
        bottomBar.setPadding(new Insets(15, 0, 0, 0));
        Label metricsLabel = new Label("Status: Optimal Schedule Generated | Fairness Variance Score: 0.12 | All Constraints Satisfied");
        metricsLabel.setStyle("-fx-text-fill: #27ae60; -fx-font-weight: bold;");
        bottomBar.getChildren().add(metricsLabel);
        root.setBottom(bottomBar);

        // Scene setup
        Scene scene = new Scene(root, 950, 600);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}