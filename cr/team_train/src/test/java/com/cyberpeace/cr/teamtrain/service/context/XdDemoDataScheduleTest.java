package com.cyberpeace.cr.teamtrain.service.context;

import com.cyberpeace.common.exception.InvalidParamException;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

class XdDemoDataScheduleTest {
    private final ZoneId zone = ZoneId.of("Asia/Shanghai");

    @Test
    void inclusiveMonthWindowsDeduplicateOverlapsAndRespectWeekdaysAcrossYears() {
        XdDemoDataConfig.Rules rules = rules();
        rules.setMonthWindows(Arrays.asList(month("2026-12", "2027-02"),
                month("2027-02", "2027-03"), month("2027-05", "2027-05")));
        rules.setWeekdays(Arrays.asList(1, 7));
        XdDemoDataSchedule schedule = new XdDemoDataSchedule(rules);
        List<LocalDate> dates = schedule.eligibleDates();
        assertEquals(dates.size(), new HashSet<>(dates).size());
        assertTrue(dates.contains(LocalDate.of(2026, 12, 6)));
        assertTrue(dates.contains(LocalDate.of(2027, 3, 29)));
        assertTrue(dates.contains(LocalDate.of(2027, 5, 31)));
        assertFalse(dates.stream().anyMatch(date -> date.getMonthValue() == 4));
        assertTrue(dates.stream().allMatch(date -> date.getDayOfWeek() == DayOfWeek.MONDAY
                || date.getDayOfWeek() == DayOfWeek.SUNDAY));
        assertEquals(LocalDate.of(2027, 3, 29), schedule.lastDueDate(LocalDate.of(2027, 4, 30)));
        assertNull(schedule.lastDueDate(LocalDate.of(2026, 11, 30)));
    }

    @Test
    void defaultsExcludeWeekendsAndKeepBothDailyWindows() {
        XdDemoDataSchedule schedule = new XdDemoDataSchedule(rules());
        assertTrue(schedule.eligibleDates().stream().allMatch(date -> date.getDayOfWeek().getValue() <= 5));
        LocalDate day = LocalDate.of(2026, 6, 1);
        Random random = mock(Random.class);
        when(random.nextInt(anyInt())).thenAnswer(call -> (Integer) call.getArgument(0) - 1);
        XdDemoDataSchedule.SessionTime afternoon = schedule.sessionTime(day, random, zone);
        assertEquals(day.atTime(15, 40), local(afternoon.getStart()));
        assertEquals(day.atTime(17, 40), local(afternoon.getEnd()));
        assertTrue(schedule.allows(afternoon.getStart(), afternoon.getEnd(), day, zone));

        assertTrue(schedule.allows(date(day.atTime(8, 0)), date(day.atTime(11, 30)), day, zone));
        assertFalse(schedule.allows(date(day.atTime(11, 0)), date(day.atTime(14, 50)), day, zone));
        assertFalse(schedule.allows(date(day.atTime(14, 39)), date(day.atTime(16, 0)), day, zone));
    }

    @Test
    void overlappingTimeWindowsAreAUnionButDisjointWindowsAreNotBridged() {
        XdDemoDataConfig.Rules rules = rules();
        rules.setTimeWindows(Arrays.asList(time("08:00", "09:00"), time("08:45", "11:30"),
                time("15:00", "15:30")));
        XdDemoDataSchedule schedule = new XdDemoDataSchedule(rules);
        LocalDate day = LocalDate.of(2026, 6, 1);
        assertTrue(schedule.allows(date(day.atTime(8, 30)), date(day.atTime(10, 30)), day, zone));
        assertFalse(schedule.allows(date(day.atTime(11, 0)), date(day.atTime(15, 15)), day, zone));
        Random chooseLast = mock(Random.class);
        when(chooseLast.nextInt(anyInt())).thenAnswer(call -> (Integer) call.getArgument(0) - 1);
        XdDemoDataSchedule.SessionTime shortSession = schedule.sessionTime(day, chooseLast, zone);
        assertEquals(day.atTime(15, 0), local(shortSession.getStart()));
        assertEquals(day.atTime(15, 30), local(shortSession.getEnd()));
    }

    @Test
    void invalidOrEmptyWindowsAndSelectionsAreRejected() {
        XdDemoDataConfig.Rules rules = rules();
        rules.setMonthWindows(Collections.singletonList(month("2026-13", "2027-01")));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setMonthWindows(Collections.singletonList(month("2027-01", "2026-12")));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setMonthWindows(Collections.singletonList(month("2026-01", "2026-12")));
        rules.setTimeWindows(Collections.singletonList(time("23:00", "01:00")));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setTimeWindows(Collections.singletonList(time("08:00", "08:00")));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setTimeWindows(Collections.singletonList(time("08:00", "11:30")));
        rules.setWeekdays(Collections.emptyList());
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setWeekdays(Collections.singletonList(8));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
        rules.setWeekdays(Collections.singletonList(1));
        rules.setExperimentTypes(Collections.singletonList(8));
        assertThrows(InvalidParamException.class, () -> new XdDemoDataSchedule(rules));
    }

    private XdDemoDataConfig.Rules rules() {
        XdDemoDataConfig.Rules value = new XdDemoDataConfig.Rules();
        value.setMonthWindows(Collections.singletonList(month("2026-06", "2026-06")));
        value.setExperimentTypes(Collections.singletonList(3));
        return value;
    }

    private XdDemoDataConfig.MonthWindow month(String start, String end) {
        return new XdDemoDataConfig.MonthWindow(start, end);
    }

    private XdDemoDataConfig.TimeWindow time(String start, String end) {
        return new XdDemoDataConfig.TimeWindow(start, end);
    }

    private Date date(LocalDateTime time) {
        return Date.from(time.atZone(zone).toInstant());
    }

    private LocalDateTime local(Date value) {
        return LocalDateTime.ofInstant(value.toInstant(), zone);
    }
}
