package com.cyberpeace.cr.teamtrain.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.cyberpeace.common.context.MissionStageScheme;
import com.cyberpeace.common.entity.CrRole;
import com.cyberpeace.common.model.BaseTable;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.common.util.BeanUtils;
import com.cyberpeace.common.exception.InvalidParamException;
import com.cyberpeace.common.exception.ResourceNotFoundException;
import com.cyberpeace.common.util.IDGeneratorUtil;
import com.cyberpeace.common.util.JsonUtil;
import com.cyberpeace.cr.crbase.dao.entity.*;
import com.cyberpeace.cr.crbase.dao.mapper.*;
import com.cyberpeace.cr.crbase.service.context.AddTemplateMission;
import com.cyberpeace.cr.crbase.service.context.MissionSchemeObject;
import com.cyberpeace.cr.teamtrain.dao.entity.CourseLessonUserRelation;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoom;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamTemplateData;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoCompletedTask;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoDataConfigRecord;
import com.cyberpeace.cr.teamtrain.dao.mapper.CourseLessonUserRelationMapper;
import com.cyberpeace.cr.teamtrain.dao.mapper.TeamRoomMapper;
import com.cyberpeace.cr.teamtrain.dao.mapper.XdDemoDataMapper;
import com.cyberpeace.cr.teamtrain.service.XdAutomaticDataService;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataConfigService;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataPresetService;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataRunResult;
import com.cyberpeace.cr.teamtrain.service.context.XdDemoDataSchedule;
import com.cyberpeace.cr.teamtrain.service.context.RoleListContext;
import com.cyberpeace.integratation.model.scene.TopoDigest;
import com.cyberpeace.integratation.service.RemoteTopoService;
import com.cyberpeace.integratation.service.RemoteUserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/** 按已启用的配置、实验模板和学员补齐演示记录，不创建运行场景。 */
@Service
@Slf4j
public class XdAutomaticDataServiceImpl implements XdAutomaticDataService {

    @Autowired
    private XdDemoDataMapper demoDataMapper;
    @Autowired
    private TeamRoomMapper teamRoomMapper;
    @Autowired
    private CrRoleMapper crRoleMapper;
    @Autowired
    private MissionMapper missionMapper;
    @Autowired
    private MissionTemplateMapper missionTemplateMapper;
    @Autowired
    private CrTaskMapper crTaskMapper;
    @Autowired
    private CrTaskSubmitMapper crTaskSubmitMapper;
    @Autowired
    private CrTaskLogMapper crTaskLogMapper;
    @Autowired
    private CrScoreMapper crScoreMapper;
    @Autowired
    private TrainRecordMapper trainRecordMapper;
    @Autowired
    private CourseLessonUserRelationMapper courseLessonUserRelationMapper;
    @Autowired
    private RemoteTopoService remoteTopoService;
    @Autowired
    private RemoteUserService remoteUserService;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private XdDemoDataPresetService presetService;

    @Value("${TZ:Asia/Shanghai}")
    private String timeZone;

    private final Random random = new Random();

    @Override
    @Scheduled(cron = "0 10 0 * * ?", zone = "${TZ:Asia/Shanghai}")
    public void automatic() {
        if (XdDemoDataConfigService.generationEnabled()) {
            presetService.initializePresets();
            generate(cutoff());
        }
    }

    @Override
    public XdDemoDataRunResult runConfig(String id) {
        if (!XdDemoDataConfigService.generationEnabled()) {
            throw new InvalidParamException("全局造数开关已关闭");
        }
        XdDemoDataConfigRecord record = demoDataMapper.selectConfig(id);
        if (record == null) {
            throw new ResourceNotFoundException(id);
        }
        if (!Boolean.TRUE.equals(record.getEnabled())) {
            throw new InvalidParamException("请先启用该造数配置");
        }
        return generateConfig(record.toConfig(), cutoff());
    }

    private LocalDate cutoff() {
        return LocalDate.now(ZoneId.of(timeZone)).minusDays(1);
    }

    void generate(LocalDate cutoff) {
        RuntimeException failure = null;
        // 每次执行从数据库读取启用状态及规则，不依赖进程缓存。
        for (XdDemoDataConfigRecord record : demoDataMapper.selectEnabledConfigs()) {
            try {
                XdDemoDataRunResult result = generateConfig(record.toConfig(), cutoff);
                log.info("Demo backfill completed, configId=[{}], cutoff=[{}], generatedRooms=[{}], stopped=[{}]",
                        record.getId(), cutoff, result.getGeneratedRooms(), result.isStopped());
            } catch (RuntimeException e) {
                // 一个配置失败不影响其他配置；已提交的日期批次不回滚。
                log.error("Demo backfill failed, configId=[{}]", record.getId(), e);
                if (failure == null) {
                    failure = e;
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private XdDemoDataRunResult generateConfig(XdDemoDataConfig config, LocalDate cutoff) {
        XdDemoDataRunResult result = new XdDemoDataRunResult();
        XdDemoDataConfig.Rules rules = config.getRules();
        XdDemoDataSchedule schedule = new XdDemoDataSchedule(rules);
        List<LocalDate> eligibleDates = schedule.eligibleDates();
        if (schedule.lastDueDate(cutoff) == null) {
            return result;
        }

        String teacher = rules.getTeacherId();
        Set<String> teacherIds = new HashSet<>(remoteUserService.getUserIdsByRoleName("教员"));
        if (!teacherIds.contains(teacher)) {
            log.warn("Demo teacher is no longer eligible, configId=[{}], userId=[{}]", config.getId(), teacher);
            result.setMessage("所选教员已不可用，请修改配置");
            return result;
        }
        Set<String> studentIds = new HashSet<>(remoteUserService.getUserIdsByRoleName("学员"));
        List<String> selected = rules.getStudentIds().stream().distinct()
                .filter(studentIds::contains).collect(Collectors.toList());
        Set<String> allIds = new HashSet<>(selected);
        allIds.add(teacher);
        Map<String, UserInfo> users = remoteUserService.getIdUserInfoMap(new ArrayList<>(allIds));
        if (users.get(teacher) == null) {
            log.warn("Demo teacher not found, configId=[{}], userId=[{}]", config.getId(), teacher);
            result.setMessage("所选教员已不存在，请修改配置");
            return result;
        }
        List<String> students = selected.stream().filter(id -> users.get(id) != null).collect(Collectors.toList());
        if (students.isEmpty()) {
            log.info("No eligible selected students for demo data, configId=[{}]", config.getId());
            result.setMessage("没有可用的已选学员，请修改配置");
            return result;
        }
        if (students.size() < rules.getStudentIds().size()) {
            result.setMessage("部分已选学员不可用，已跳过");
        }

        for (TeamTemplateData template : demoDataMapper.selectTemplates()) {
            if (!rules.getExperimentTypes().contains(template.getXdTemplateType())) {
                continue;
            }
            Map<LocalDate, List<String>> batches = new TreeMap<>();
            for (String student : students) {
                LocalDate date = XdDemoDataSchedule.scheduledDate(eligibleDates, config.getId(),
                        template.getResourceId(), student);
                if (!date.isAfter(cutoff)) {
                    batches.computeIfAbsent(date, key -> new ArrayList<>()).add(student);
                }
            }
            if (batches.isEmpty()) {
                continue;
            }
            List<MissionStageScheme> stages = templateStages(template.getRoleConfig());
            Set<String> missionIds = stages.stream().flatMap(stage -> stage.getMissions().stream())
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (missionIds.isEmpty()) {
                log.warn("Demo template has no student tasks, templateId=[{}]", template.getResourceId());
                continue;
            }
            List<MissionTemplate> missions = missionTemplateMapper.selectBatchIds(missionIds);
            if (missions.size() != missionIds.size()) {
                log.warn("Demo template has missing tasks, templateId=[{}]", template.getResourceId());
                continue;
            }
            TopoDigest digest = remoteTopoService.batchGetTopoDigest(Collections.singletonList(template.getTopoId()))
                    .get(template.getTopoId());
            if (digest == null) {
                log.warn("Demo template has no topology digest, templateId=[{}]", template.getResourceId());
                continue;
            }
            for (Map.Entry<LocalDate, List<String>> batch : batches.entrySet()) {
                int generated = generateBatch(config, schedule, template, stages, missions, digest,
                        batch.getKey(), batch.getValue(), cutoff);
                if (generated < 0) {
                    result.setStopped(true);
                    result.setMessage("配置已修改、停用或删除，剩余批次已停止");
                    return result;
                }
                if (generated > 0) {
                    result.addRoom();
                }
            }
        }
        return result;
    }

    private List<MissionStageScheme> templateStages(String roleConfig) {
        List<RoleListContext<AddTemplateMission>> roles = JSON.parseObject(roleConfig,
                new TypeReference<List<RoleListContext<AddTemplateMission>>>() {});
        List<MissionStageScheme> stages = new ArrayList<>();
        if (roles == null) {
            return stages;
        }
        Set<String> seen = new HashSet<>();
        for (RoleListContext<AddTemplateMission> role : roles) {
            if (role == null || (role.getRoleGroup() != null && role.getRoleGroup() != 2)) {
                continue;
            }
            if (role.getMissionsScheme() == null || role.getMissionsScheme().getSchemeData() == null) {
                continue;
            }
            for (MissionSchemeObject<AddTemplateMission> stage : role.getMissionsScheme().getSchemeData()) {
                if (stage == null || stage.getMissions() == null) {
                    continue;
                }
                List<String> ids = stage.getMissions().stream().map(AddTemplateMission::getResourceId)
                        .filter(seen::add).collect(Collectors.toList());
                if (!ids.isEmpty()) {
                    MissionStageScheme copy = new MissionStageScheme();
                    copy.setStage(stage.getStage());
                    copy.setDynamic(stage.getDynamic());
                    copy.setMissions(ids);
                    stages.add(copy);
                }
            }
        }
        return stages;
    }

    /** 单一模板、排期日为一个事务；每批都重新检查配置版本与整个配置窗口内的完成记录。 */
    private int generateBatch(XdDemoDataConfig config, XdDemoDataSchedule schedule, TeamTemplateData template,
                              List<MissionStageScheme> stages, List<MissionTemplate> missions, TopoDigest digest,
                              LocalDate date, List<String> students, LocalDate cutoff) {
        return transactionTemplate.execute(status -> {
            // 不同配置也可能覆盖同一模板。模板行锁使重叠配置在查询完成记录前串行。
            if (demoDataMapper.lockTemplate(template.getResourceId()) == null) {
                return 0;
            }
            XdDemoDataConfigRecord current = demoDataMapper.lockConfig(config.getId());
            if (current == null || !Boolean.TRUE.equals(current.getEnabled())
                    || !Objects.equals(current.getRevision(), config.getRevision())) {
                return -1;
            }

            ZoneId zone = ZoneId.of(timeZone);
            String teacher = config.getRules().getTeacherId();
            List<XdDemoCompletedTask> completedTasks = demoDataMapper.selectCompletedTasks(template.getResourceId(),
                    template.getXdTemplateType(), teacher, atStartOfDay(schedule.firstDate()),
                    atStartOfDay(schedule.lastDueDate(cutoff).plusDays(1)));
            Map<String, Map<String, Set<String>>> completed = new HashMap<>();
            for (XdDemoCompletedTask task : completedTasks) {
                // SQL 先按粗略日期范围筛选，Java 再按多个年月窗口、星期和时段精确核对。
                if (schedule.allows(task.getRoomStartTime(), task.getRoomEndTime(), cutoff, zone)
                        && schedule.allows(task.getRecordStartTime(), task.getRecordEndTime(), cutoff, zone)) {
                    completed.computeIfAbsent(task.getRoomId(), key -> new HashMap<>())
                            .computeIfAbsent(task.getUserId(), key -> new HashSet<>()).add(task.getMissionTemplateId());
                }
            }
            Set<String> missionIds = missions.stream().map(MissionTemplate::getResourceId).collect(Collectors.toSet());
            Set<String> finished = new HashSet<>();
            completed.values().forEach(room -> room.forEach((user, ids) -> {
                if (ids.containsAll(missionIds)) {
                    finished.add(user);
                }
            }));
            List<String> missing = students.stream().filter(user -> !finished.contains(user)).collect(Collectors.toList());
            if (missing.isEmpty()) {
                return 0;
            }

            try {
                demoDataMapper.insertRun(date);
            } catch (DuplicateKeyException e) {
                // 达梦并发首次创建日期行时，唯一键冲突后仍需加锁。
            }
            demoDataMapper.lockRun(date);
            XdDemoDataSchedule.SessionTime time = schedule.sessionTime(date, random, zone);
            createRoom(template, stages, missions, digest, teacher, date, missing, time, config.getId());
            demoDataMapper.completeRun(date);
            return 1;
        });
    }

    private Date atStartOfDay(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.of(timeZone)).toInstant());
    }

    private void createRoom(TeamTemplateData template, List<MissionStageScheme> stages,
                            List<MissionTemplate> missions, TopoDigest digest, String teacher,
                            LocalDate date, List<String> students,
                            XdDemoDataSchedule.SessionTime time, String configId) {
        Date start = time.getStart();
        Date end = time.getEnd();
        long duration = end.getTime() - start.getTime();
        long boundaryOffset = Math.min(60_000L, duration / 4);
        String roomId = IDGeneratorUtil.getID();
        TeamRoom room = BeanUtils.copy(template, TeamRoom.class);
        room.setResourceId(roomId);
        room.setTeamTemplateId(template.getResourceId());
        room.setTeamTemplateName(template.getName());
        room.setName(date + " " + template.getName().substring(0, Math.min(template.getName().length(), 22))
                + " " + roomId.substring(0, 6));
        room.setXdType(template.getXdTemplateType());
        room.setTrainingStatus(2);
        room.setStartTime(start);
        room.setEndTime(end);
        room.setCreateUserId(teacher);
        room.setModifyUserId(teacher);
        room.setCopyedTopoId("");
        room.setTimeLineConfig("[]");
        room.setEnableRecording(false);
        stamp(room, start, end);
        teamRoomMapper.insert(room);
        demoDataMapper.insertRoom(roomId, null, date, JsonUtil.toJsonString(digest), configId);

        Map<String, Mission> copies = new LinkedHashMap<>();
        for (MissionTemplate item : missions) {
            Mission mission = BeanUtils.copy(item, Mission.class);
            mission.setResourceId(IDGeneratorUtil.getID());
            mission.setMissionTemplateId(item.getResourceId());
            mission.setRoomId(roomId);
            mission.setCreateUserId(teacher);
            mission.setShowWriteup(false);
            stamp(mission, start, end);
            missionMapper.insert(mission);
            copies.put(item.getResourceId(), mission);
        }
        CrRole teacherRole = createRole(roomId, "教员", 1, Collections.singletonList(teacher), start, end);
        crRoleMapper.insert(teacherRole);
        CrRole studentRole = createRole(roomId, "学员", 2, students, start, end);
        List<MissionStageScheme> roomStages = new ArrayList<>();
        for (MissionStageScheme stage : stages) {
            MissionStageScheme copy = BeanUtils.copy(stage, MissionStageScheme.class);
            copy.setMissions(stage.getMissions().stream().map(id -> copies.get(id).getResourceId()).collect(Collectors.toList()));
            roomStages.add(copy);
        }
        studentRole.setMissionStageSchemes(roomStages);
        crRoleMapper.insert(studentRole);
        for (String student : students) {
            int finalScore = sampleScore();
            int trainingScore = 0;
            for (Mission mission : copies.values()) {
                CrTask task = new CrTask();
                task.setResourceId(IDGeneratorUtil.getID());
                task.setRoomId(roomId);
                task.setMissionId(mission.getResourceId());
                task.setMissionTemplateId(mission.getMissionTemplateId());
                task.setRoleId(studentRole.getResourceId());
                task.setUserId(student);
                task.setBusinessType(3);
                task.setStatus(CrTask.TaskStatus.SUCCESS.getCode());
                task.setScore((int) Math.round(mission.getScore() * finalScore / 100.0));
                trainingScore += task.getScore();
                task.setUserAnswer(mission.getType() <= 2 ? mission.getAnswer() : mission.getWriteUp());
                task.setReleaseTime(start);
                task.setTaskStartTime(new Date(start.getTime() + boundaryOffset));
                task.setLastSubmitTime(new Date(start.getTime() + duration / 2));
                Date evaluated = new Date(end.getTime() - boundaryOffset);
                stamp(task, start, evaluated);
                crTaskMapper.insert(task);
                CrTaskSubmit submit = new CrTaskSubmit();
                submit.setResourceId(IDGeneratorUtil.getID());
                submit.setRoomId(roomId);
                submit.setTaskId(task.getResourceId());
                submit.setAnswer(task.getUserAnswer());
                submit.setEvaluatorId(teacher);
                submit.setEvaluateTime(evaluated);
                submit.setEvaluateStatus(CrTaskSubmit.EvaluateStatus.SUCCESS.getCode());
                submit.setScore(task.getScore());
                submit.setMissionScore(mission.getScore());
                submit.setReason(2);
                submit.setDetail("已完成");
                stamp(submit, task.getLastSubmitTime(), evaluated);
                crTaskSubmitMapper.insert(submit);
                insertLog(task, teacher, CrTaskLog.ActionCode.RELEASE, start);
                insertLog(task, student, CrTaskLog.ActionCode.SUBMIT, task.getLastSubmitTime());
                insertLog(task, teacher, CrTaskLog.ActionCode.MAN_SUCCESS, evaluated);
            }
            CrScore score = new CrScore();
            score.setResourceId(IDGeneratorUtil.getID());
            score.setRoomId(roomId);
            score.setUserId(student);
            score.setFinalScore(finalScore);
            score.setTrainingScore(trainingScore);
            score.setTrainingPercentage("30");
            score.setSkillPercentage("70");
            int abilityTotal = (int) Math.round(finalScore / 4.0);
            List<Integer> abilities = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                abilities.add(abilityTotal / 5 + (i < abilityTotal % 5 ? 1 : 0));
            }
            score.setSkillScore(JsonUtil.toJsonString(abilities));
            stamp(score, end, end);
            crScoreMapper.insert(score);
        }
        TrainRecord record = new TrainRecord();
        record.setRoomId(roomId);
        record.setRoomName(room.getName());
        record.setBusinessType(3);
        record.setBusinessTemplateId(template.getBusinessTemplateId());
        record.setUserId(teacher);
        record.setStartTime(start);
        record.setEndTime(end);
        trainRecordMapper.insert(record);
        for (CourseLessonUserRelation relation : demoDataMapper.selectCourseRelations(template.getResourceId())) {
            if (students.contains(relation.getUserId())) {
                relation.setResourceId(IDGeneratorUtil.getID());
                relation.setLessonId(roomId);
                relation.setScoredFlag(true);
                stamp(relation, start, end);
                courseLessonUserRelationMapper.insert(relation);
            }
        }
    }

    int sampleScore() {
        return (int) Math.round(Math.max(0, Math.min(100, 75 + 10 * random.nextGaussian())));
    }

    private CrRole createRole(String roomId, String name, int group, List<String> users, Date start, Date end) {
        CrRole role = new CrRole(name, group);
        role.setResourceId(IDGeneratorUtil.getID());
        role.setRoomId(roomId);
        role.setBusinessType(3);
        role.setUserIdList(users);
        role.setNodes("{\"assetNodes\":[],\"visibleNodes\":[]}");
        role.setNodesSnapshot(role.getNodes());
        role.setMissionStageSchemes(Collections.emptyList());
        stamp(role, start, end);
        return role;
    }

    private void insertLog(CrTask task, String user, CrTaskLog.ActionCode action, Date time) {
        CrTaskLog entry = new CrTaskLog();
        entry.setResourceId(IDGeneratorUtil.getID());
        entry.setRoomId(task.getRoomId());
        entry.setTaskId(task.getResourceId());
        entry.setMissionId(task.getMissionId());
        entry.setUserId(user);
        entry.setActionCode(action.getCode());
        stamp(entry, time, time);
        crTaskLogMapper.insert(entry);
    }

    private void stamp(BaseTable record, Date created, Date updated) {
        record.setId(null);
        record.setCreateTime(created);
        record.setUpdateTime(updated);
    }
}
