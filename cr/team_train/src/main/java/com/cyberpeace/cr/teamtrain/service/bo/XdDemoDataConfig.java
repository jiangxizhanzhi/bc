package com.cyberpeace.cr.teamtrain.service.bo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 一份独立的业务演示数据配置。各窗口取并集，每个学员每个具体实验模板完成一次。 */
@Data
public class XdDemoDataConfig {
    private String id;
    private String name;
    private Boolean enabled = true;
    private Integer revision;
    private Integer generatedRooms;
    private Rules rules = new Rules();

    @Data
    public static class Rules {
        private List<MonthWindow> monthWindows = new ArrayList<>();
        /** ISO 星期编号，周一为 1、周日为 7。 */
        private List<Integer> weekdays = Arrays.asList(1, 2, 3, 4, 5);
        private List<TimeWindow> timeWindows = Arrays.asList(
                new TimeWindow("08:00", "11:30"), new TimeWindow("14:40", "17:40"));
        private List<String> studentIds = new ArrayList<>();
        private String teacherId;
        private List<Integer> experimentTypes = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthWindow {
        private String startMonth;
        private String endMonth;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TimeWindow {
        private String startTime;
        private String endTime;
    }
}
