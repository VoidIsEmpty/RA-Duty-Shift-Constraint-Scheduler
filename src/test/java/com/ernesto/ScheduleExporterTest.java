package com.ernesto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * Feature 3 TDD contract for CSV/JSON schedule export: ordered dates,
 * assigned staff identity, escaping, empty/open dates, and file output.
 * Coverage prompt: exercise multiple same-day assignments and escaping for
 * requested control characters and nullable staff fields, without JavaFX.
 */
class ScheduleExporterTest {

    private static final int YEAR = 2026;
    private static final int MONTH = 11;

    @TempDir
    Path tempDirectory;

    /**
     * Verifies CSV includes its header and represents scheduled and open dates
     * in chronological order with staff IDs and names.
     */
    @Test
    void exportsCsvHeaderAndChronologicalDateRows() {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        StaffMember alex = new StaffMember("RA01", "Alex Smith", 4);
        StaffMember jordan = new StaffMember("RA02", "Jordan Taylor", 4);
        calendar.assignShift(LocalDate.of(YEAR, MONTH, 3), jordan);
        calendar.assignShift(LocalDate.of(YEAR, MONTH, 1), alex);

        String csv = ScheduleExporter.toCsv(calendar, YEAR, MONTH);
        String[] rows = csv.split("\\R");

        assertEquals("date,staffId,staffName", rows[0]);
        assertEquals("2026-11-01,RA01,Alex Smith", rows[1]);
        assertEquals("2026-11-02,,", rows[2]);
        assertEquals("2026-11-03,RA02,Jordan Taylor", rows[3]);
    }

    /**
     * Verifies JSON is an array of date objects with staff fields and empty
     * staff arrays for unassigned dates.
     */
    @Test
    void exportsJsonDateAndStaffStructure() {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        StaffMember alex = new StaffMember("RA01", "Alex Smith", 4);
        StaffMember jordan = new StaffMember("RA02", "Jordan Taylor", 4);
        calendar.assignShift(LocalDate.of(YEAR, MONTH, 1), alex);
        calendar.assignShift(LocalDate.of(YEAR, MONTH, 3), jordan);

        String json = ScheduleExporter.toJson(calendar, YEAR, MONTH);

        assertTrue(json.startsWith("["));
        assertTrue(json.endsWith("]"));
        assertTrue(json.contains("{\"date\":\"2026-11-01\",\"staff\":[{\"id\":\"RA01\",\"name\":\"Alex Smith\"}]}"));
        assertTrue(json.contains("{\"date\":\"2026-11-02\",\"staff\":[]}"));
        assertTrue(json.contains("{\"date\":\"2026-11-03\",\"staff\":[{\"id\":\"RA02\",\"name\":\"Jordan Taylor\"}]}"));
        assertTrue(json.indexOf("\"date\":\"2026-11-01\"")
                < json.indexOf("\"date\":\"2026-11-02\""));
        assertTrue(json.indexOf("\"date\":\"2026-11-02\"")
                < json.indexOf("\"date\":\"2026-11-03\""));
    }

    /**
     * Verifies multiple staff members assigned to the same date are included
     * as separate CSV rows and comma-separated JSON staff entries.
     */
    @Test
    void exportsMultipleStaffAssignedToOneDate() {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        StaffMember alex = new StaffMember("RA01", "Alex Smith", 4);
        StaffMember jordan = new StaffMember("RA02", "Jordan Taylor", 4);
        LocalDate date = LocalDate.of(YEAR, MONTH, 5);
        calendar.assignShift(date, alex);
        calendar.assignShift(date, jordan);

        String csv = ScheduleExporter.toCsv(calendar, YEAR, MONTH);
        String json = ScheduleExporter.toJson(calendar, YEAR, MONTH);
        String[] csvRows = csv.split("\\R");

        assertEquals("2026-11-05,RA01,Alex Smith", csvRows[5]);
        assertEquals("2026-11-05,RA02,Jordan Taylor", csvRows[6]);
        assertTrue(json.contains("\"staff\":[{\"id\":\"RA01\",\"name\":\"Alex Smith\"},"
                + "{\"id\":\"RA02\",\"name\":\"Jordan Taylor\"}]"));
    }

    /**
     * Verifies empty calendars export all dates as open, unassigned dates.
     *
     * @param format the export format to exercise
     */
    @ParameterizedTest
    @CsvSource({"csv", "json"})
    void exportsEmptyCalendarAndOpenDates(String format) {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        String output = "csv".equals(format)
                ? ScheduleExporter.toCsv(calendar, YEAR, MONTH)
                : ScheduleExporter.toJson(calendar, YEAR, MONTH);

        assertFalse(output.isEmpty());
        if ("csv".equals(format)) {
            assertTrue(output.startsWith("date,staffId,staffName"));
            assertTrue(output.contains("2026-11-01,,"));
            assertTrue(output.contains("2026-11-30,,"));
        } else {
            assertTrue(output.startsWith("["));
            assertTrue(output.contains("{\"date\":\"2026-11-01\",\"staff\":[]}"));
            assertTrue(output.contains("{\"date\":\"2026-11-30\",\"staff\":[]}"));
        }
    }

    /**
     * Verifies special characters in staff IDs and names are correctly
     * represented in CSV fields and JSON string values.
     *
     * @param value the staff ID and name containing a special character
     * @param expectedCsvField the expected CSV-escaped field
     * @param expectedJsonValue the expected JSON-escaped string value
     */
    @ParameterizedTest
    @MethodSource("specialStaffValues")
    void escapesSpecialCharactersInCsvAndJson(
            String value, String expectedCsvField, String expectedJsonValue) {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        calendar.assignShift(
                LocalDate.of(YEAR, MONTH, 1), new StaffMember(value, value, 4));

        String csv = ScheduleExporter.toCsv(calendar, YEAR, MONTH);
        String json = ScheduleExporter.toJson(calendar, YEAR, MONTH);

        assertTrue(csv.contains("2026-11-01," + expectedCsvField + "," + expectedCsvField));
        assertTrue(json.contains("\"id\":\"" + expectedJsonValue
                + "\",\"name\":\"" + expectedJsonValue + "\""));
    }

    /**
     * Supplies the requested punctuation, line-ending, whitespace, and
     * low-control-character cases with expected CSV and JSON representations.
     *
     * @return special-name test cases
     */
    private static Stream<Arguments> specialStaffValues() {
        String lowControlCharacter = "control" + (char) 1 + "char";
        return Stream.of(
                arguments("back\\slash", "back\\slash", "back\\\\slash"),
                arguments("comma,value", "\"comma,value\"", "comma,value"),
                arguments("quote\"value", "\"quote\"\"value\"", "quote\\\"value"),
                arguments("carriage\rreturn", "\"carriage\rreturn\"", "carriage\\rreturn"),
                arguments("tab\tvalue", "tab\tvalue", "tab\\tvalue"),
                arguments("backspace\bvalue", "backspace\bvalue", "backspace\\bvalue"),
                arguments("formfeed\fvalue", "formfeed\fvalue", "formfeed\\fvalue"),
                arguments("line\nbreak", "\"line\nbreak\"", "line\\nbreak"),
                arguments(lowControlCharacter, lowControlCharacter, "control\\u0001char"));
    }

    /**
     * Verifies null IDs and names are safely represented rather than causing
     * null pointer exceptions in either exporter.
     *
     * @param nullId whether the staff ID should be null
     * @param nullName whether the staff name should be null
     */
    @ParameterizedTest
    @CsvSource({"true, false", "false, true", "true, true"})
    void handlesNullStaffIdsAndNames(boolean nullId, boolean nullName) {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        String id = nullId ? null : "RA01";
        String name = nullName ? null : "Alex Smith";
        calendar.assignShift(
                LocalDate.of(YEAR, MONTH, 1), new StaffMember(id, name, 4));

        String csv = ScheduleExporter.toCsv(calendar, YEAR, MONTH);
        String json = ScheduleExporter.toJson(calendar, YEAR, MONTH);

        assertTrue(csv.contains("2026-11-01," + (id == null ? "" : id)
                + "," + (name == null ? "" : name) + "\n"));
        assertTrue(json.contains("\"id\":" + (id == null ? "null" : "\"RA01\"")));
        assertTrue(json.contains("\"name\":" + (name == null ? "null" : "\"Alex Smith\"")));
    }

    /**
     * Verifies CSV and JSON file exports create files with the requested
     * representation and do not throw unexpected I/O exceptions.
     *
     * @param format the export format to write
     * @throws IOException if reading the generated file fails
     */
    @ParameterizedTest
    @CsvSource({"csv", "json"})
    void writesValidExportToFile(String format) throws IOException {
        ShiftCalendar calendar = new ShiftCalendar(YEAR, MONTH);
        StaffMember alex = new StaffMember("RA01", "Alex Smith", 4);
        calendar.assignShift(LocalDate.of(YEAR, MONTH, 1), alex);
        Path outputFile = tempDirectory.resolve("schedule." + format);

        assertDoesNotThrow(() -> {
            if ("csv".equals(format)) {
                ScheduleExporter.writeCsv(calendar, YEAR, MONTH, outputFile);
            } else {
                ScheduleExporter.writeJson(calendar, YEAR, MONTH, outputFile);
            }
        });

        assertTrue(Files.exists(outputFile));
        String output = Files.readString(outputFile);
        assertTrue(output.contains("RA01"));
        assertTrue(output.contains("Alex Smith"));
        if ("csv".equals(format)) {
            assertTrue(output.startsWith("date,staffId,staffName"));
        } else {
            assertTrue(output.startsWith("["));
            assertTrue(output.contains("\"date\":\"2026-11-01\""));
        }
    }
}
