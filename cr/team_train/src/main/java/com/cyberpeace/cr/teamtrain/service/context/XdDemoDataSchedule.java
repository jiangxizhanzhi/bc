package com.cyberpeace.cr.teamtrain.service.context;

import com.cyberpeace.common.exception.InvalidParamException;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;

/** 配置的日期和时段统一计算：排期与历史完成记录使用同一套边界。 */
public final class XdDemoDataSchedule {
    private static final int DEFAULT_DURATION_MINUTES = 120;
    private static final int MAX_MONTHS = 1200;

    private final NavigableSet<LocalDate> dates = new TreeSet<>();
    private final List<MinuteWindow> dailyWindows;

    public XdDemoDataSchedule(XdDemoDataConfig.Rules rules) {
        if (rules == null) {
            throw new InvalidParamException("请选择造数规则");
        }
        validateNumbers(rules.getWeekdays(), 1, 7, "请选择星期");
        validateNumbers(rules.getExperimentTypes(), 1, 7, "请选择实验类型");
        if (rules.getMonthWindows() == null || rules.getMonthWindows().isEmpty()) {
            throw new InvalidParamException("请至少配置一个年月窗口");
        }
        Set<YearMonth> months = new TreeSet<>();
        for (XdDemoDataConfig.MonthWindow window : rules.getMonthWindows()) {
            if (window == null) {
                throw new InvalidParamException("年月窗口不能为空");
            }
            YearMonth start = parseMonth(window.getStartMonth());
            YearMonth end = parseMonth(window.getEndMonth());
            if (start.isAfter(end)) {
                throw new InvalidParamException("起始年月不能晚于终止年月");
            }
            for (YearMonth month = start; !month.isAfter(end); month = month.plusMonths(1)) {
                months.add(month);
                if (months.size() > MAX_MONTHS) {
                    throw new InvalidParamException("一份配置最多包含100年（1200个月）的日期");
                }
            }
        }
        for (YearMonth month : months) {
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                LocalDate date = month.atDay(day);
                if (rules.getWeekdays().contains(date.getDayOfWeek().getValue())) {
                    dates.add(date);
                }
            }
        }
        dailyWindows = parseTimeWindows(rules.getTimeWindows());
    }

    private static void validateNumbers(List<Integer> values, int min, int max, String message) {
        if (values == null || values.isEmpty()
                || values.stream().anyMatch(value -> value == null || value < min || value > max)) {
            throw new InvalidParamException(message);
        }
    }

    private static YearMonth parseMonth(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}")) {
            throw new InvalidParamException("年月格式必须为 YYYY-MM");
        }
        try {
            YearMonth month = YearMonth.parse(value);
            if (month.getYear() < 1000 || month.getYear() > 9998) {
                throw new InvalidParamException("年份超出支持范围");
            }
            return month;
        } catch (DateTimeParseException e) {
            throw new InvalidParamException("年月格式不正确");
        }
    }

    private static int parseMinute(String value) {
        if (value == null || !value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) {
            throw new InvalidParamException("时间格式必须为 HH:mm");
        }
        return LocalTime.parse(value).toSecondOfDay() / 60;
    }

    private static List<MinuteWindow> parseTimeWindows(List<XdDemoDataConfig.TimeWindow> windows) {
        if (windows == null || windows.isEmpty()) {
            throw new InvalidParamException("请至少配置一个每日时段");
        }
        List<MinuteWindow> sorted = new ArrayList<>();
        for (XdDemoDataConfig.TimeWindow window : windows) {
            if (window == null) {
                throw new InvalidParamException("每日时段不能为空");
            }
            int start = parseMinute(window.getStartTime());
            int end = parseMinute(window.getEndTime());
            if (end <= start) {
                throw new InvalidParamException("每日时段的结束时间必须晚于开始时间，且不能跨天");
            }
            sorted.add(new MinuteWindow(start, end));
        }
        sorted.sort(Comparator.comparingInt(window -> window.start));
        List<MinuteWindow> merged = new ArrayList<>();
        for (MinuteWindow window : sorted) {
            if (!merged.isEmpty()) {
                MinuteWindow last = merged.get(merged.size() - 1);
                if (window.start <= last.end) {
                    last.end = Math.max(last.end, window.end);
                    continue;
                }
            }
            merged.add(window);
        }
        return merged;
    }

    public List<LocalDate> eligibleDates() {
        return new ArrayList<>(dates);
    }

    /** 整份配置的日期并集（包含将来日期），而不是按月、按年分别排期。 */
    public static LocalDate scheduledDate(List<LocalDate> eligibleDates, String configId, String templateId, String userId) {
        return eligibleDates.get(Math.floorMod(Objects.hash(configId, templateId, userId), eligibleDates.size()));
    }

    public LocalDate firstDate() {
        return dates.first();
    }

    public LocalDate lastDueDate(LocalDate cutoff) {
        return dates.floor(cutoff);
    }

    /** 单场实验默认两小时，短时段使用该时段的实际长度。不会跨出允许的时段。 */
    public SessionTime sessionTime(LocalDate date, Random random, ZoneId zone) {
        if (!dates.contains(date)) {
            throw new IllegalArgumentException("Date is outside the demo schedule");
        }
        MinuteWindow window = dailyWindows.get(random.nextInt(dailyWindows.size()));
        int duration = Math.min(DEFAULT_DURATION_MINUTES, window.end - window.start);
        int startMinute = window.start + random.nextInt(window.end - window.start - duration + 1);
        LocalDateTime start = date.atStartOfDay().plusMinutes(startMinute);
        LocalDateTime end = start.plusMinutes(duration);
        Date startTime = Date.from(start.atZone(zone).toInstant());
        Date endTime = Date.from(end.atZone(zone).toInstant());
        if (!allows(startTime, endTime, date, zone)) {
            // 非默认时区的夏令时跳变可能使当地时钟时间不连续，不能写出窗口之外的记录。
            throw new InvalidParamException("所选日期的当地时间无法容纳实验，请调整时段或时区");
        }
        return new SessionTime(startTime, endTime);
    }

    public boolean allows(Date start, Date end, LocalDate cutoff, ZoneId zone) {
        if (start == null || end == null || !end.after(start)) {
            return false;
        }
        LocalDateTime from = LocalDateTime.ofInstant(start.toInstant(), zone);
        LocalDateTime to = LocalDateTime.ofInstant(end.toInstant(), zone);
        LocalDate date = from.toLocalDate();
        if (!date.equals(to.toLocalDate()) || date.isAfter(cutoff) || !dates.contains(date)) {
            return false;
        }
        return dailyWindows.stream().anyMatch(window ->
                !from.isBefore(date.atStartOfDay().plusMinutes(window.start))
                        && !to.isAfter(date.atStartOfDay().plusMinutes(window.end)));
    }

    private static class MinuteWindow {
        private final int start;
        private int end;

        private MinuteWindow(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    @Getter
    @AllArgsConstructor
    public static class SessionTime {
        private final Date start;
        private final Date end;
    }
}
