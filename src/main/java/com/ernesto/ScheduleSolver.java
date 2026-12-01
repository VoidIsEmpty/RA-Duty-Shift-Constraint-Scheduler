package com.ernesto;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Solves a monthly staffing schedule by assigning staff to dates while respecting availability and monthly limits.
 */
public class ScheduleSolver {

    private List<StaffMember> staffPool;
    private ShiftCalendar calendar;

    /**
     * Creates a solver using the provided staff pool and target calendar.
     *
     * @param staffPool the staff members eligible for assignment
     * @param calendar the calendar to populate with scheduled shifts
     * @throws NullPointerException if the staff pool or calendar is null
     */
    public ScheduleSolver(List<StaffMember> staffPool, ShiftCalendar calendar) {
        Objects.requireNonNull(staffPool, "staffPool must not be null");
        this.staffPool = new ArrayList<>(staffPool);
        if (this.staffPool.contains(null)) {
            throw new NullPointerException("staffPool must not contain null");
        }
        this.calendar = Objects.requireNonNull(calendar, "calendar must not be null");
    }

    /**
     * Generates a schedule for the specified month by assigning available staff members to each unscheduled date.
     *
     * @param year the year for the schedule
     * @param month the month for the schedule
     * @return true if a valid assignment was found for all eligible dates, false otherwise
     */
    public boolean generateSchedule(int year, int month) {
        YearMonth yearMonth = YearMonth.of(year, month);
        List<LocalDate> datesToAssign = new ArrayList<>();
        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            LocalDate date = yearMonth.atDay(day);
            if (!calendar.getStaffForDate(date).isEmpty()) {
                continue;
            }
            datesToAssign.add(date);
        }

        Map<LocalDate, StaffMember> tentativeAssignments = new HashMap<>();
        if (!assignDates(datesToAssign, 0, tentativeAssignments)) {
            return false;
        }

        for (LocalDate date : datesToAssign) {
            calendar.assignShift(date, tentativeAssignments.get(date));
        }
        return true;
    }

    /**
     * Finds assignments for all remaining dates, backtracking and restoring a
     * staff member's shift count whenever a candidate leads to a dead end.
     *
     * @param dates the unscheduled dates to fill
     * @param dateIndex the index of the next date to assign
     * @param assignments tentative assignments made during this search
     * @return true if every date can be assigned without violating constraints
     */
    private boolean assignDates(
            List<LocalDate> dates, int dateIndex, Map<LocalDate, StaffMember> assignments) {
        if (dateIndex == dates.size()) {
            return true;
        }

        LocalDate date = dates.get(dateIndex);
        List<StaffMember> candidates = new ArrayList<>();
        for (StaffMember staff : staffPool) {
            if (staff.getAssignedShiftsCount() < staff.getMaxShiftsPerMonth()
                    && staff.isAvailable(date)
                    && hasNoAdjacentAssignment(date, staff, assignments)) {
                candidates.add(staff);
            }
        }
        candidates.sort(Comparator.comparingInt(StaffMember::getAssignedShiftsCount));

        for (StaffMember candidate : candidates) {
            int previousShiftCount = candidate.getAssignedShiftsCount();
            candidate.incrementAssignedShifts();
            assignments.put(date, candidate);

            if (assignDates(dates, dateIndex + 1, assignments)) {
                return true;
            }

            assignments.remove(date);
            candidate.setAssignedShiftsCount(previousShiftCount);
        }
        return false;
    }

    /**
     * Checks both existing calendar entries and tentative assignments for
     * same-staff shifts on the immediately adjacent dates.
     *
     * @param date the date being considered
     * @param staff the staff member being considered
     * @param assignments tentative assignments from the current search path
     * @return true if the staff member has no assignment on either adjacent date
     */
    private boolean hasNoAdjacentAssignment(
            LocalDate date, StaffMember staff, Map<LocalDate, StaffMember> assignments) {
        LocalDate previousDate = date.minusDays(1);
        LocalDate nextDate = date.plusDays(1);
        return !hasAssignment(previousDate, staff, assignments)
                && !hasAssignment(nextDate, staff, assignments);
    }

    /**
     * Checks for a staff member's assignment in the calendar or current search path.
     *
     * @param date the date to inspect
     * @param staff the staff member to look for
     * @param assignments tentative assignments from the current search path
     * @return true if the staff member is assigned on the date
     */
    private boolean hasAssignment(
            LocalDate date, StaffMember staff, Map<LocalDate, StaffMember> assignments) {
        return calendar.hasAssignedShift(date, staff) || assignments.get(date) == staff;
    }

    /**
     * Calculates a fairness score based on the variance of assigned shift counts across the staff pool.
     *
     * @return the average squared deviation from the mean assigned shift count, or 0.0 when no staff members exist
     */
    public double calculateFairnessScore() {
        if (staffPool.isEmpty()) {
            return 0.0;
        }

        double mean = 0.0;
        for (StaffMember staff : staffPool) {
            mean += staff.getAssignedShiftsCount();
        }
        mean /= staffPool.size();

        double squaredDifferences = 0.0;
        for (StaffMember staff : staffPool) {
            double difference = staff.getAssignedShiftsCount() - mean;
            squaredDifferences += difference * difference;
        }
        return squaredDifferences / staffPool.size();
    }

}
