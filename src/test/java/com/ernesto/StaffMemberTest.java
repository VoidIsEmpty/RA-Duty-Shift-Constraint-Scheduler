package com.ernesto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class StaffMemberTest {

    private StaffMember staff;

    @BeforeEach
    public void setUp() {
        staff = new StaffMember("RA01", "Alex Smith", 4);
    }

    @Test
    public void testInitialState() {
        assertEquals("RA01", staff.getId());
        assertEquals("Alex Smith", staff.getName());
        assertEquals(4, staff.getMaxShiftsPerMonth());
        assertEquals(0, staff.getAssignedShiftsCount());
    }

    @Test
    public void testAvailability() {
        LocalDate testDate = LocalDate.of(2026, 11, 20);
        assertTrue(staff.isAvailable(testDate));

        staff.addUnavailableDate(testDate);
        assertFalse(staff.isAvailable(testDate));
        assertEquals(List.of(testDate), staff.getUnavailableDates());
    }

    @Test
    public void testUnavailableDatesViewIsUnmodifiable() {
        assertThrows(UnsupportedOperationException.class,
                () -> staff.getUnavailableDates().add(LocalDate.of(2026, 11, 20)));
        assertThrows(NullPointerException.class, () -> staff.addUnavailableDate(null));
    }

    @Test
    public void testSetUnavailableDatesCopiesInput() {
        List<LocalDate> dates = new ArrayList<>();
        LocalDate unavailableDate = LocalDate.of(2026, 11, 20);
        dates.add(unavailableDate);

        staff.setUnavailableDates(dates);
        dates.clear();

        assertFalse(staff.isAvailable(unavailableDate));
        assertThrows(NullPointerException.class, () -> staff.setUnavailableDates(null));
    }

    @Test
    public void testSetters() {
        staff.setId("RA02");
        staff.setName("Jordan Lee");
        staff.setMaxShiftsPerMonth(5);
        staff.setAssignedShiftsCount(2);

        assertEquals("RA02", staff.getId());
        assertEquals("Jordan Lee", staff.getName());
        assertEquals(5, staff.getMaxShiftsPerMonth());
        assertEquals(2, staff.getAssignedShiftsCount());
    }

    @Test
    public void testIncrementAssignedShifts() {
        staff.incrementAssignedShifts();
        assertEquals(1, staff.getAssignedShiftsCount());
    }
}