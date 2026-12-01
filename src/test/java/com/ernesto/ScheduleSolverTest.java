package com.ernesto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScheduleSolverTest {

    private static final int YEAR = 2026;
    private static final int MONTH = 11;

    private ShiftCalendar calendar;
    private List<StaffMember> staffPool;

    @BeforeEach
    void setUp() {
        calendar = new ShiftCalendar(YEAR, MONTH);
        staffPool = new ArrayList<>();
    }

    @Test
    void constructorRejectsNullArgumentsAndNullStaffMembers() {
        assertThrows(NullPointerException.class, () -> new ScheduleSolver(null, calendar));
        assertThrows(NullPointerException.class, () -> new ScheduleSolver(staffPool, null));

        staffPool.add(null);
        assertThrows(NullPointerException.class, () -> new ScheduleSolver(staffPool, calendar));
    }

    @Test
    void constructorCopiesStaffPoolAndSchedulesAllDates() {
        StaffMember staff = new StaffMember("RA01", "Alex", 30);
        staffPool.add(staff);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);
        staffPool.clear();

        assertTrue(solver.generateSchedule(YEAR, MONTH));
        assertEquals(30, staff.getAssignedShiftsCount());
        for (int day = 1; day <= 30; day++) {
            assertEquals(List.of(staff), calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, day)));
        }
    }

    @Test
    void scheduleBalancesAssignmentsAndAssignsOnlyOneStaffPerDate() {
        StaffMember first = new StaffMember("RA01", "Alex", 15);
        StaffMember second = new StaffMember("RA02", "Jordan", 15);
        staffPool.add(first);
        staffPool.add(second);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));

        assertEquals(first, calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 1)).get(0));
        assertEquals(second, calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 2)).get(0));
        assertEquals(15, first.getAssignedShiftsCount());
        assertEquals(15, second.getAssignedShiftsCount());
        assertEquals(0.0, solver.calculateFairnessScore(), 1e-9);
        for (int day = 1; day <= 30; day++) {
            assertEquals(1, calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, day)).size());
        }
    }

    @Test
    void scheduleRespectsAvailabilityAndMonthlyShiftLimits() {
        StaffMember limited = new StaffMember("RA01", "Alex", 1);
        StaffMember available = new StaffMember("RA02", "Jordan", 31);
        LocalDate firstDate = LocalDate.of(YEAR, MONTH, 1);
        LocalDate secondDate = firstDate.plusDays(1);
        limited.addUnavailableDate(firstDate);
        staffPool.add(limited);
        staffPool.add(available);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));

        assertEquals(List.of(available), calendar.getStaffForDate(firstDate));
        assertEquals(List.of(limited), calendar.getStaffForDate(secondDate));
        assertEquals(1, limited.getAssignedShiftsCount());
        assertEquals(29, available.getAssignedShiftsCount());
    }

    @Test
    void existingAssignmentsArePreservedAndNotDuplicated() {
        StaffMember existing = new StaffMember("RA00", "Already Assigned", 1);
        StaffMember first = new StaffMember("RA01", "Alex", 30);
        StaffMember second = new StaffMember("RA02", "Jordan", 30);
        LocalDate firstDate = LocalDate.of(YEAR, MONTH, 1);
        calendar.assignShift(firstDate, existing);
        staffPool.add(first);
        staffPool.add(second);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));

        assertEquals(List.of(existing), calendar.getStaffForDate(firstDate));
        assertEquals(29, first.getAssignedShiftsCount() + second.getAssignedShiftsCount());
        for (int day = 2; day <= 30; day++) {
            assertEquals(1, calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, day)).size());
        }
    }

    @Test
    void failureOnFirstDateLeavesStaffAndCalendarUnchanged() {
        StaffMember unavailable = new StaffMember("RA01", "Alex", 31);
        unavailable.setAssignedShiftsCount(4);
        unavailable.addUnavailableDate(LocalDate.of(YEAR, MONTH, 1));
        staffPool.add(unavailable);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));

        assertEquals(4, unavailable.getAssignedShiftsCount());
        assertTrue(calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 1)).isEmpty());
    }

    @Test
    void candidateThatBecomesUnavailableIsNotSelected() {
        StaffMember changesAvailability = new StaffMember("RA01", "Alex", 31) {
            private int availabilityChecks;

            @Override
            public boolean isAvailable(LocalDate date) {
                return availabilityChecks++ == 0;
            }
        };
        staffPool.add(changesAvailability);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));
        assertEquals(0, changesAvailability.getAssignedShiftsCount());
        assertTrue(calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 1)).isEmpty());
    }

    @Test
    void failureAfterTentativeAssignmentsRollsBackCountsAndDoesNotMutateCalendar() {
        StaffMember capped = new StaffMember("RA01", "Alex", 33);
        capped.setAssignedShiftsCount(4);
        staffPool.add(capped);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));

        assertEquals(4, capped.getAssignedShiftsCount());
        assertTrue(calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 1)).isEmpty());
        assertTrue(calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 30)).isEmpty());
    }

    @Test
    void emptyPoolCannotScheduleButHasZeroFairnessScore() {
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));
        assertEquals(0.0, solver.calculateFairnessScore());
    }

    @Test
    void fullyOccupiedMonthSucceedsWithoutEligibleStaff() {
        StaffMember existing = new StaffMember("RA00", "Already Assigned", 0);
        for (int day = 1; day <= 30; day++) {
            calendar.assignShift(LocalDate.of(YEAR, MONTH, day), existing);
        }
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));
        assertEquals(0.0, solver.calculateFairnessScore());
        for (int day = 1; day <= 30; day++) {
            assertEquals(List.of(existing), calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, day)));
        }
    }

    @Test
    void fairnessScoreIsPopulationVarianceAndIsZeroForOneStaffMember() {
        StaffMember first = new StaffMember("RA01", "Alex", 10);
        StaffMember second = new StaffMember("RA02", "Jordan", 10);
        first.setAssignedShiftsCount(0);
        second.setAssignedShiftsCount(4);
        staffPool.add(first);
        staffPool.add(second);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertEquals(4.0, solver.calculateFairnessScore(), 1e-9);

        ScheduleSolver singleStaffSolver = new ScheduleSolver(List.of(first), calendar);
        assertEquals(0.0, singleStaffSolver.calculateFairnessScore(), 1e-9);
    }

    @Test
    void scheduleUsesLeapYearMonthLength() {
        ShiftCalendar leapYearCalendar = new ShiftCalendar(2024, 2);
        StaffMember staff = new StaffMember("RA01", "Alex", 29);
        ScheduleSolver solver = new ScheduleSolver(List.of(staff), leapYearCalendar);

        assertTrue(solver.generateSchedule(2024, 2));
        assertEquals(29, staff.getAssignedShiftsCount());
        assertEquals(List.of(staff), leapYearCalendar.getStaffForDate(LocalDate.of(2024, 2, 29)));
    }

    @Test
    void invalidMonthIsRejected() {
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertThrows(DateTimeException.class, () -> solver.generateSchedule(YEAR, 13));
    }

    @Test
    void mainDemoPrintsSuccessfulScheduleSummary() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        try (PrintStream capturedOut = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(capturedOut);
            Main.main(new String[0]);
        } finally {
            System.setOut(originalOut);
        }

        String result = output.toString(StandardCharsets.UTF_8);
        assertTrue(result.contains("November 2026 schedule generated: true"));
        assertTrue(result.contains("2026-11-01: Alex"));
        assertTrue(result.contains("Fairness variance: 0.0"));
    }
}
