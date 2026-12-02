package com.cyberpeace.cr.teamtrain.dao.entity;

import lombok.Data;

import java.util.Date;

/** 已评估任务及所属实验、训练记录的时间，用于核对当前配置窗口内的完成情况。 */
@Data
public class XdDemoCompletedTask {
    private String roomId;
    private String userId;
    private String missionTemplateId;
    private Date roomStartTime;
    private Date roomEndTime;
    private Date recordStartTime;
    private Date recordEndTime;
}
