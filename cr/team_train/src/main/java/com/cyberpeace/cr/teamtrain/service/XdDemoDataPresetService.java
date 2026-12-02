package com.cyberpeace.cr.teamtrain.service;

import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoDataConfigRecord;
import com.cyberpeace.cr.teamtrain.dao.mapper.XdDemoDataMapper;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import com.cyberpeace.cr.teamtrain.service.context.XdDemoDataSchedule;
import com.cyberpeace.integratation.service.RemoteOrganizationService;
import com.cyberpeace.integratation.service.RemoteUserService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 将旧版年度造数的两组实验窗口初始化成可编辑的 2026 届研究生配置。
 * 只创建配置，不执行造数；初始化完成后不会覆盖修改或重建已删除的配置。
 */
@Service
@Slf4j
public class XdDemoDataPresetService {
    private static final Set<String> COHORT_NAMES = new HashSet<>(Arrays.asList(
            "26届研究生", "26级研究生", "26研究生", "26年研究生",
            "2026届研究生", "2026级研究生", "2026研究生", "2026年研究生"));

    @Autowired
    private XdDemoDataMapper demoDataMapper;
    @Autowired
    private RemoteOrganizationService remoteOrganizationService;
    @Autowired
    private RemoteUserService remoteUserService;
    @Autowired
    private TransactionTemplate transactionTemplate;

    private enum Preset {
        CLOUD("preset-2026-cloud", "2026届研究生·刘老师云相关实验", "liuwenyan",
                "2026-10", "2026-12", Arrays.asList(1, 2, 3, 4, 5)),
        NEW_NETWORK("preset-2026-new-network", "2026届研究生·申老师新型网络实验", "shenjuan",
                "2026-04", "2026-06", Arrays.asList(6, 7));

        private final String id;
        private final String name;
        private final String teacherUsername;
        private final String startMonth;
        private final String endMonth;
        private final List<Integer> experimentTypes;

        Preset(String id, String name, String teacherUsername, String startMonth, String endMonth,
                List<Integer> experimentTypes) {
            this.id = id;
            this.name = name;
            this.teacherUsername = teacherUsername;
            this.startMonth = startMonth;
            this.endMonth = endMonth;
            this.experimentTypes = experimentTypes;
        }
    }

    /**
     * 在启动后初始化，账号或组织尚未准备好时稍后重试。
     * 管理员打开配置页时也会调用，避免等待下次定时检查。
     */
    @Scheduled(initialDelay = 5000, fixedDelay = 60000)
    public synchronized void initializePresets() {
        try {
            List<String> pending = demoDataMapper.selectPendingPresets();
            if (pending.isEmpty()) {
                return;
            }

            List<String> cohortIds = remoteOrganizationService.getAllOrgNames().entrySet().stream()
                    .filter(entry -> COHORT_NAMES.contains(StringUtils.deleteWhitespace(entry.getValue())))
                    .map(Map.Entry::getKey).distinct().collect(Collectors.toList());
            if (cohortIds.size() != 1) {
                log.warn("Demo presets require exactly one 2026 postgraduate organization, matched=[{}]",
                        cohortIds.size());
                return;
            }

            // 使用组织成员接口递归读取父子组织的全部账号，而不是仅依据用户的第一个组织。
            Set<String> studentRoleIds = new HashSet<>(remoteUserService.getUserIdsByRoleName("学员"));
            List<String> students = remoteUserService.ListByOrgId(cohortIds.get(0), true).stream()
                    .filter(Objects::nonNull).map(UserInfo::getUserId)
                    .filter(StringUtils::isNotBlank)
                    .filter(studentRoleIds::contains).distinct().sorted().collect(Collectors.toList());
            if (students.isEmpty()) {
                log.warn("No students belonging to the 2026 postgraduate organization; demo presets pending");
                return;
            }
            List<String> teacherIds = remoteUserService.getUserIdsByRoleName("教员").stream()
                    .distinct().collect(Collectors.toList());
            if (teacherIds.isEmpty()) {
                log.warn("No eligible teachers for demo presets; will retry");
                return;
            }
            Map<String, UserInfo> teachers = remoteUserService.getIdUserInfoMap(teacherIds);

            for (Preset preset : Preset.values()) {
                if (!pending.contains(preset.id)) {
                    continue;
                }
                List<String> matchedTeachers = teacherIds.stream().filter(teachers::containsKey)
                        .filter(id -> preset.teacherUsername.equals(teachers.get(id).getUserName()))
                        .collect(Collectors.toList());
                if (matchedTeachers.size() != 1) {
                    log.warn("Demo preset teacher not uniquely available, preset=[{}], account=[{}], matched=[{}]",
                            preset.id, preset.teacherUsername, matchedTeachers.size());
                    continue;
                }
                try {
                    createPreset(preset, matchedTeachers.get(0), students);
                } catch (RuntimeException e) {
                    log.warn("Failed to initialize demo preset [{}], will retry", preset.id, e);
                }
            }
        } catch (RuntimeException e) {
            // 初始化失败不影响 BC 启动或已经保存的其他配置。
            log.warn("Demo preset initialization postponed", e);
        }
    }

    private void createPreset(Preset preset, String teacherId, List<String> students) {
        XdDemoDataConfig config = new XdDemoDataConfig();
        config.setId(preset.id);
        config.setName(preset.name);
        config.setRevision(1);
        // 默认启用；实际造数仍由现有调度/手动补齐及全局开关控制。
        config.setEnabled(true);
        XdDemoDataConfig.Rules rules = config.getRules();
        rules.setTeacherId(teacherId);
        rules.setStudentIds(students.stream().filter(id -> !teacherId.equals(id))
                .collect(Collectors.toList()));
        if (rules.getStudentIds().isEmpty()) {
            log.warn("No eligible students for demo preset [{}]", preset.id);
            return;
        }
        rules.setExperimentTypes(new ArrayList<>(preset.experimentTypes));
        rules.setMonthWindows(Collections.singletonList(
                new XdDemoDataConfig.MonthWindow(preset.startMonth, preset.endMonth)));
        rules.setWeekdays(Arrays.asList(1, 2, 3, 4, 5));
        rules.setTimeWindows(Arrays.asList(new XdDemoDataConfig.TimeWindow("08:00", "11:30"),
                new XdDemoDataConfig.TimeWindow("14:40", "17:40")));
        new XdDemoDataSchedule(rules);

        Boolean inserted = transactionTemplate.execute(status -> {
            // 数据库行锁保证多个 BC 进程也只能初始化一次。
            if (!Integer.valueOf(0).equals(demoDataMapper.lockPreset(preset.id))) {
                return false;
            }
            boolean missing = demoDataMapper.selectConfig(preset.id) == null;
            if (missing) {
                demoDataMapper.insertConfig(XdDemoDataConfigRecord.fromConfig(config));
            }
            if (demoDataMapper.completePreset(preset.id) != 1) {
                throw new IllegalStateException("Could not complete demo preset " + preset.id);
            }
            return missing;
        });
        if (Boolean.TRUE.equals(inserted)) {
            log.info("Initialized enabled demo preset [{}], studentCount=[{}]",
                    preset.id, rules.getStudentIds().size());
        }
    }
}
