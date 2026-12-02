package com.cyberpeace.cr.teamtrain.dao.entity;

import com.cyberpeace.common.util.JsonUtil;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import lombok.Data;

/** 将可变长度的配置规则与调度、并发控制所需的字段分开存储。 */
@Data
public class XdDemoDataConfigRecord {
    private String id;
    private String name;
    private Boolean enabled;
    private Integer revision;
    private String ruleJson;
    private Integer generatedRooms;

    public XdDemoDataConfig toConfig() {
        XdDemoDataConfig config = new XdDemoDataConfig();
        config.setId(id);
        config.setName(name);
        config.setEnabled(enabled);
        config.setRevision(revision);
        config.setGeneratedRooms(generatedRooms);
        config.setRules(JsonUtil.toJsonObject(ruleJson, XdDemoDataConfig.Rules.class));
        return config;
    }

    public static XdDemoDataConfigRecord fromConfig(XdDemoDataConfig config) {
        XdDemoDataConfigRecord record = new XdDemoDataConfigRecord();
        record.setId(config.getId());
        record.setName(config.getName());
        record.setEnabled(config.getEnabled());
        record.setRevision(config.getRevision());
        record.setRuleJson(JsonUtil.toJsonString(config.getRules()));
        return record;
    }
}
