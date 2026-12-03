    package com.ernesto;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

/**
 * Exports monthly shift schedules as CSV or JSON or writes them to disk.
 *
 * <p>Feature 3 prompt: provide backend CSV/JSON persistence for
 * {@link ShiftCalendar}, including chronological dates, staff IDs and names,
 * escaping special characters, open dates, and file output, without coupling
 * export logic to JavaFX UI classes.</p>
 */
public final class ScheduleExporter {

    private ScheduleExporter() {
    }

    /**
     * Converts every date in the requested month to CSV, including unassigned dates.
     * A date with multiple assigned staff members produces one row per member.
     *
     * @param calendar the schedule calendar
     * @param year the year to export
     * @param month the month to export
     * @return the CSV representation with a header and chronological date rows
     * @throws NullPointerException if {@code calendar} is null
     * @throws DateTimeException if the year or month is invalid
     */
    public static String toCsv(ShiftCalendar calendar, int year, int month) {
        Objects.requireNonNull(calendar, "calendar must not be null");
        YearMonth yearMonth = YearMonth.of(year, month);
        StringBuilder csv = new StringBuilder("date,staffId,staffName\n");

        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            LocalDate date = yearMonth.atDay(day);
            List<StaffMember> assignedStaff = calendar.getStaffForDate(date);
            if (assignedStaff.isEmpty()) {
                appendCsvRow(csv, date, null);
            } else {
                for (StaffMember staff : assignedStaff) {
                    appendCsvRow(csv, date, staff);
                }
            }
        }
        return csv.toString();
    }

    /**
     * Converts every date in the requested month to JSON, including unassigned dates.
     * Each date has a {@code staff} array containing zero or more staff objects.
     *
     * @param calendar the schedule calendar
     * @param year the year to export
     * @param month the month to export
     * @return a JSON array with dates in chronological order
     * @throws NullPointerException if {@code calendar} is null
     * @throws DateTimeException if the year or month is invalid
     */
    public static String toJson(ShiftCalendar calendar, int year, int month) {
        Objects.requireNonNull(calendar, "calendar must not be null");
        YearMonth yearMonth = YearMonth.of(year, month);
        StringBuilder json = new StringBuilder("[");

        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            if (day > 1) {
                json.append(',');
            }

            LocalDate date = yearMonth.atDay(day);
            List<StaffMember> assignedStaff = calendar.getStaffForDate(date);
            json.append("{\"date\":");
            appendJsonString(json, date.toString());
            json.append(",\"staff\":[");
            for (int index = 0; index < assignedStaff.size(); index++) {
                if (index > 0) {
                    json.append(',');
                }
                StaffMember staff = assignedStaff.get(index);
                json.append("{\"id\":");
                appendJsonString(json, staff.getId());
                json.append(",\"name\":");
                appendJsonString(json, staff.getName());
                json.append('}');
            }
            json.append("]}");
        }
        return json.append(']').toString();
    }

    /**
     * Writes the CSV representation of a month to a file.
     *
     * @param calendar the schedule calendar
     * @param year the year to export
     * @param month the month to export
     * @param outputFile the destination file
     * @throws IOException if writing to the destination fails
     * @throws NullPointerException if {@code calendar} or {@code outputFile} is null
     * @throws DateTimeException if the year or month is invalid
     */
    public static void writeCsv(ShiftCalendar calendar, int year, int month, Path outputFile)
            throws IOException {
        Objects.requireNonNull(outputFile, "outputFile must not be null");
        Files.writeString(outputFile, toCsv(calendar, year, month), StandardCharsets.UTF_8);
    }

    /**
     * Writes the JSON representation of a month to a file.
     *
     * @param calendar the schedule calendar
     * @param year the year to export
     * @param month the month to export
     * @param outputFile the destination file
     * @throws IOException if writing to the destination fails
     * @throws NullPointerException if {@code calendar} or {@code outputFile} is null
     * @throws DateTimeException if the year or month is invalid
     */
    public static void writeJson(ShiftCalendar calendar, int year, int month, Path outputFile)
            throws IOException {
        Objects.requireNonNull(outputFile, "outputFile must not be null");
        Files.writeString(outputFile, toJson(calendar, year, month), StandardCharsets.UTF_8);
    }

    private static void appendCsvRow(StringBuilder csv, LocalDate date, StaffMember staff) {
        csv.append(date).append(',');
        if (staff != null) {
            csv.append(escapeCsv(staff.getId())).append(',').append(escapeCsv(staff.getName()));
        } else {
            csv.append(',');
        }
        csv.append('\n');
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') < 0 && value.indexOf('"') < 0
                && value.indexOf('\n') < 0 && value.indexOf('\r') < 0) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static void appendJsonString(StringBuilder json, String value) {
        if (value == null) {
            json.append("null");
            return;
        }

        json.append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"':
                    json.append("\\\"");
                    break;
                case '\\':
                    json.append("\\\\");
                    break;
                case '\b':
                    json.append("\\b");
                    break;
                case '\f':
                    json.append("\\f");
                    break;
                case '\n':
                    json.append("\\n");
                    break;
                case '\r':
                    json.append("\\r");
                    break;
                case '\t':
                    json.append("\\t");
                    break;
                default:
                    if (character < 0x20) {
                        json.append("\\u00");
                        json.append(HEX_DIGITS[(character >> 4) & 0x0F]);
                        json.append(HEX_DIGITS[character & 0x0F]);
                    } else {
                        json.append(character);
                    }
            }
        }
        json.append('"');
    }

    private static final char[] HEX_DIGITS = "0123456789abcdef".toCharArray();
}
