package com.ernesto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
    void constructorCopiesStaffPoolAndSchedulesOpenDate() {
        LocalDate openDate = LocalDate.of(YEAR, MONTH, 10);
        markAllOtherDatesAsOccupied(openDate);
        StaffMember staff = new StaffMember("RA01", "Alex", 1);
        staffPool.add(staff);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);
        staffPool.clear();

        assertTrue(solver.generateSchedule(YEAR, MONTH));
        assertEquals(1, staff.getAssignedShiftsCount());
        assertEquals(List.of(staff), calendar.getStaffForDate(openDate));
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
        StaffMember limited = new StaffMember("RA01", "Alex", 15);
        StaffMember available = new StaffMember("RA02", "Jordan", 15);
        LocalDate firstDate = LocalDate.of(YEAR, MONTH, 1);
        LocalDate secondDate = firstDate.plusDays(1);
        limited.addUnavailableDate(firstDate);
        staffPool.add(limited);
        staffPool.add(available);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));

        assertEquals(List.of(available), calendar.getStaffForDate(firstDate));
        assertEquals(List.of(limited), calendar.getStaffForDate(secondDate));
        assertEquals(15, limited.getAssignedShiftsCount());
        assertEquals(15, available.getAssignedShiftsCount());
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
    void skipsUnavailableDateAndSchedulesLaterDates() {
        StaffMember unavailable = new StaffMember("RA01", "Alex", 31);
        unavailable.setAssignedShiftsCount(4);
        LocalDate unavailableDate = LocalDate.of(YEAR, MONTH, 1);
        unavailable.addUnavailableDate(unavailableDate);
        staffPool.add(unavailable);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));

        assertTrue(unavailable.getAssignedShiftsCount() > 4);
        assertTrue(calendar.getStaffForDate(unavailableDate).isEmpty());
        assertEquals(List.of(unavailable), calendar.getStaffForDate(unavailableDate.plusDays(1)));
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
    void keepsTentativeAssignmentsWhenSomeDatesCannotBeFilled() {
        StaffMember capped = new StaffMember("RA01", "Alex", 33);
        capped.setAssignedShiftsCount(4);
        staffPool.add(capped);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));

        assertTrue(capped.getAssignedShiftsCount() > 4);
        assertEquals(List.of(capped), calendar.getStaffForDate(LocalDate.of(YEAR, MONTH, 1)));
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
        StaffMember first = new StaffMember("RA01", "Alex", 15);
        StaffMember second = new StaffMember("RA02", "Jordan", 15);
        ScheduleSolver solver = new ScheduleSolver(List.of(first, second), leapYearCalendar);

        assertTrue(solver.generateSchedule(2024, 2));
        assertEquals(15, first.getAssignedShiftsCount());
        assertEquals(14, second.getAssignedShiftsCount());
        assertEquals(List.of(first), leapYearCalendar.getStaffForDate(LocalDate.of(2024, 2, 29)));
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

    /**
     * Verifies that an existing duty assignment prevents the same staff member
     * from being assigned on either adjacent date.
     *
     * @param dutyDay the day on which the staff member already has a duty
     * @param neighborOffset the adjacent day to leave open for scheduling
     */
    @ParameterizedTest
    @CsvSource({"2, -1", "15, 1", "29, 1"})
    void doesNotScheduleStaffOnAdjacentDates(int dutyDay, int neighborOffset) {
        StaffMember onDuty = new StaffMember("RA01", "Alex", 10);
        onDuty.setAssignedShiftsCount(1);
        LocalDate dutyDate = LocalDate.of(YEAR, MONTH, dutyDay);
        LocalDate neighborDate = dutyDate.plusDays(neighborOffset);
        markAllOtherDatesAsOccupied(dutyDate, neighborDate);
        calendar.assignShift(dutyDate, onDuty);
        staffPool.add(onDuty);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));
        assertEquals(1, onDuty.getAssignedShiftsCount());
        assertTrue(calendar.getStaffForDate(neighborDate).isEmpty());
    }

    /**
     * Verifies availability and monthly limits when only one schedule date is open.
     *
     * @param day the open day in the month
     * @param maxShifts the first staff member's monthly shift limit
     * @param assignedShifts the first staff member's current shift count
     * @param unavailable whether the first staff member is unavailable on the open date
     * @param expectedStaffId the staff member expected to receive the open date
     */
    @ParameterizedTest
    @CsvSource({
            "5, 1, 0, false, RA01",
            "8, 0, 0, false, RA02",
            "12, 1, 1, false, RA02",
            "18, 1, 0, true, RA02"
    })
    void respectsAvailabilityAndMonthlyShiftLimit(
            int day, int maxShifts, int assignedShifts, boolean unavailable, String expectedStaffId) {
        LocalDate openDate = LocalDate.of(YEAR, MONTH, day);
        markAllOtherDatesAsOccupied(openDate);

        StaffMember first = new StaffMember("RA01", "Alex", maxShifts);
        first.setAssignedShiftsCount(assignedShifts);
        if (unavailable) {
            first.addUnavailableDate(openDate);
        }
        StaffMember second = new StaffMember("RA02", "Jordan", 1);
        staffPool.add(first);
        staffPool.add(second);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertTrue(solver.generateSchedule(YEAR, MONTH));
        StaffMember expected = "RA01".equals(expectedStaffId) ? first : second;
        assertEquals(List.of(expected), calendar.getStaffForDate(openDate));
        assertTrue(first.getAssignedShiftsCount() <= first.getMaxShiftsPerMonth());
        assertTrue(second.getAssignedShiftsCount() <= second.getMaxShiftsPerMonth());
    }

    /**
     * Verifies generation fails without modifying counts when every staff member
     * is unavailable or has reached the monthly shift limit on the open date.
     *
     * @param unavailable whether both staff members are unavailable on the date
     * @param maxShifts each staff member's monthly limit
     * @param assignedShifts each staff member's current shift count
     */
    @ParameterizedTest
    @CsvSource({"true, 1, 0", "false, 1, 1"})
    void failsWhenAllStaffAreConstrainedOnAnOpenDate(
            boolean unavailable, int maxShifts, int assignedShifts) {
        LocalDate openDate = LocalDate.of(YEAR, MONTH, 10);
        markAllOtherDatesAsOccupied(openDate);
        StaffMember first = new StaffMember("RA01", "Alex", maxShifts);
        StaffMember second = new StaffMember("RA02", "Jordan", maxShifts);
        first.setAssignedShiftsCount(assignedShifts);
        second.setAssignedShiftsCount(assignedShifts);
        if (unavailable) {
            first.addUnavailableDate(openDate);
            second.addUnavailableDate(openDate);
        }
        staffPool.add(first);
        staffPool.add(second);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));
        assertEquals(assignedShifts, first.getAssignedShiftsCount());
        assertEquals(assignedShifts, second.getAssignedShiftsCount());
        assertTrue(calendar.getStaffForDate(openDate).isEmpty());
    }

    /**
     * Verifies one staff member cannot cover an open pair of consecutive dates.
     *
     * @param firstOpenDay the first of the two consecutive open dates
     */
    @ParameterizedTest
    @CsvSource({"3", "14", "28"})
    void singleStaffCannotCoverConsecutiveOpenDates(int firstOpenDay) {
        LocalDate firstDate = LocalDate.of(YEAR, MONTH, firstOpenDay);
        LocalDate secondDate = firstDate.plusDays(1);
        markAllOtherDatesAsOccupied(firstDate, secondDate);
        StaffMember onlyStaff = new StaffMember("RA01", "Alex", 30);
        staffPool.add(onlyStaff);
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertFalse(solver.generateSchedule(YEAR, MONTH));
        assertEquals(1, onlyStaff.getAssignedShiftsCount());
        assertEquals(List.of(onlyStaff), calendar.getStaffForDate(firstDate));
        assertTrue(calendar.getStaffForDate(secondDate).isEmpty());
    }

    /**
     * Verifies empty staff pools fail when dates remain open but succeed when
     * there are no dates left to assign.
     *
     * @param allDatesAlreadyAssigned whether every date is already occupied
     */
    @ParameterizedTest
    @CsvSource({"false", "true"})
    void handlesEmptyStaffPoolAndNoOpenDates(boolean allDatesAlreadyAssigned) {
        if (allDatesAlreadyAssigned) {
            markAllOtherDatesAsOccupied();
        }
        ScheduleSolver solver = new ScheduleSolver(staffPool, calendar);

        assertEquals(allDatesAlreadyAssigned, solver.generateSchedule(YEAR, MONTH));
        for (int day = 1; day <= 30; day++) {
            LocalDate date = LocalDate.of(YEAR, MONTH, day);
            if (allDatesAlreadyAssigned) {
                assertEquals(1, calendar.getStaffForDate(date).size());
            } else {
                assertTrue(calendar.getStaffForDate(date).isEmpty());
            }
        }
    }

    private void markAllOtherDatesAsOccupied(LocalDate... openDates) {
        Set<LocalDate> openDateSet = new HashSet<>(Arrays.asList(openDates));
        StaffMember existing = new StaffMember("EXISTING", "Existing assignment", 31);
        for (int day = 1; day <= 30; day++) {
            LocalDate date = LocalDate.of(YEAR, MONTH, day);
            if (!openDateSet.contains(date)) {
                calendar.assignShift(date, existing);
            }
        }
    }
}
