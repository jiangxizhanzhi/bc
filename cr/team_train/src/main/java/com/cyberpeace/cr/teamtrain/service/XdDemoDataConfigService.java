package com.cyberpeace.cr.teamtrain.service;

import com.cyberpeace.common.exception.InvalidParamException;
import com.cyberpeace.common.exception.ResourceNotFoundException;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.common.util.ConfigUtil;
import com.cyberpeace.common.util.IDGeneratorUtil;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoDataConfigRecord;
import com.cyberpeace.cr.teamtrain.dao.mapper.XdDemoDataMapper;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataOptions;
import com.cyberpeace.cr.teamtrain.service.context.XdDemoDataSchedule;
import com.cyberpeace.integratation.service.RemoteUserService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class XdDemoDataConfigService {
    @Autowired
    private XdDemoDataMapper demoDataMapper;
    @Autowired
    private RemoteUserService remoteUserService;

    @Value("${TZ:Asia/Shanghai}")
    private String timeZone;

    /** 保留部署层总开关，配置自身的开关由数据库实时读取。 */
    public static boolean generationEnabled() {
        String enabled = ConfigUtil.getContextProperty("ojj.demoDataEnabled");
        return enabled == null || Boolean.parseBoolean(enabled);
    }

    public List<XdDemoDataConfig> list() {
        return demoDataMapper.selectConfigs().stream()
                .map(XdDemoDataConfigRecord::toConfig).collect(Collectors.toList());
    }

    public XdDemoDataConfig get(String id) {
        XdDemoDataConfigRecord record = demoDataMapper.selectConfig(id);
        if (record == null) {
            throw new ResourceNotFoundException(id);
        }
        return record.toConfig();
    }

    public XdDemoDataOptions options() {
        List<String> teacherIds = remoteUserService.getUserIdsByRoleName("教员");
        List<String> studentIds = remoteUserService.getUserIdsByRoleName("学员");
        Set<String> ids = new HashSet<>(teacherIds);
        ids.addAll(studentIds);
        Map<String, UserInfo> users = remoteUserService.getIdUserInfoMap(new ArrayList<>(ids));
        return new XdDemoDataOptions(userOptions(studentIds, users), userOptions(teacherIds, users),
                generationEnabled(), timeZone);
    }

    private List<XdDemoDataOptions.UserOption> userOptions(List<String> ids, Map<String, UserInfo> users) {
        return ids.stream().distinct().map(users::get).filter(Objects::nonNull)
                .map(XdDemoDataOptions.UserOption::new)
                .sorted(Comparator.comparing(XdDemoDataOptions.UserOption::getUsername,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
    }

    public XdDemoDataConfig create(XdDemoDataConfig config) {
        validate(config);
        config.setId(IDGeneratorUtil.getID());
        config.setRevision(1);
        demoDataMapper.insertConfig(XdDemoDataConfigRecord.fromConfig(config));
        return get(config.getId());
    }

    public XdDemoDataConfig update(String id, XdDemoDataConfig config) {
        validate(config);
        validateRevision(config.getRevision());
        config.setId(id);
        checkChanged(demoDataMapper.updateConfig(XdDemoDataConfigRecord.fromConfig(config)));
        return get(id);
    }

    public XdDemoDataConfig updateEnabled(String id, Boolean enabled, Integer revision) {
        if (enabled == null) {
            throw new InvalidParamException("请选择启用或停用");
        }
        validateRevision(revision);
        checkChanged(demoDataMapper.updateConfigEnabled(id, enabled, revision));
        return get(id);
    }

    /** 删除配置只停止该规则，不删除已经生成的实验及相关业务记录。 */
    public void delete(String id, Integer revision) {
        validateRevision(revision);
        checkChanged(demoDataMapper.deleteConfig(id, revision));
    }

    private void validateRevision(Integer revision) {
        if (revision == null || revision < 1) {
            throw new InvalidParamException("缺少配置版本，请刷新后重试");
        }
    }

    private void checkChanged(int rows) {
        if (rows != 1) {
            throw new InvalidParamException("配置已被修改或删除，请刷新后重试");
        }
    }

    private void validate(XdDemoDataConfig config) {
        if (config == null || StringUtils.isBlank(config.getName()) || config.getName().trim().length() > 128) {
            throw new InvalidParamException("请输入配置名称（最多128个字符）");
        }
        config.setName(config.getName().trim());
        if (config.getEnabled() == null) {
            throw new InvalidParamException("请选择启用或停用");
        }
        XdDemoDataConfig.Rules rules = config.getRules();
        new XdDemoDataSchedule(rules); // 校验所有日期、时段及实验类型
        if (StringUtils.isBlank(rules.getTeacherId()) || rules.getStudentIds() == null
                || rules.getStudentIds().isEmpty() || rules.getStudentIds().stream().anyMatch(StringUtils::isBlank)) {
            throw new InvalidParamException("请选择一位教员和至少一名学员");
        }
        rules.setStudentIds(new ArrayList<>(new LinkedHashSet<>(rules.getStudentIds())));
        rules.setWeekdays(new ArrayList<>(new TreeSet<>(rules.getWeekdays())));
        rules.setExperimentTypes(new ArrayList<>(new TreeSet<>(rules.getExperimentTypes())));
        if (rules.getStudentIds().contains(rules.getTeacherId())) {
            throw new InvalidParamException("同一配置的教员不能同时作为学员");
        }

        Set<String> teachers = new HashSet<>(remoteUserService.getUserIdsByRoleName("教员"));
        Set<String> students = new HashSet<>(remoteUserService.getUserIdsByRoleName("学员"));
        if (!teachers.contains(rules.getTeacherId()) || !students.containsAll(rules.getStudentIds())) {
            throw new InvalidParamException("部分所选人员已不属于对应角色，请刷新人员列表后重新选择");
        }
        List<String> ids = new ArrayList<>(rules.getStudentIds());
        ids.add(rules.getTeacherId());
        Map<String, UserInfo> users = remoteUserService.getIdUserInfoMap(ids);
        if (!ids.stream().allMatch(id -> users.get(id) != null)) {
            throw new InvalidParamException("部分所选人员已不存在，请刷新人员列表后重新选择");
        }
    }
}
