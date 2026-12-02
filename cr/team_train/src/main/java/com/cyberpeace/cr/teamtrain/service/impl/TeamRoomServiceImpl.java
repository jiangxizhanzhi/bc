package com.cyberpeace.cr.teamtrain.service.impl;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.*;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authz.UnauthenticatedException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallbackWithoutResult;
import org.springframework.transaction.support.TransactionTemplate;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cyberpeace.common.constant.ErrorCode;
import com.cyberpeace.common.context.MissionStageScheme;
import com.cyberpeace.common.context.role.CrRoleNodesData;
import com.cyberpeace.common.entity.CrRole;
import com.cyberpeace.common.enums.*;
import com.cyberpeace.common.exception.BusinessException;
import com.cyberpeace.common.exception.ResourceNotFoundException;
import com.cyberpeace.common.model.ListRsp;
import com.cyberpeace.common.model.NameCount;
import com.cyberpeace.common.model.room.DashboardFriend;
import com.cyberpeace.common.model.room.DashboardGroup;
import com.cyberpeace.common.model.room.DashboardInfo;
import com.cyberpeace.common.model.room.DashboardUser;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.common.model.user.UserInfoContext;
import com.cyberpeace.common.util.BeanUtils;
import com.cyberpeace.common.util.JsonUtil;
import com.cyberpeace.cr.crbase.constant.CrBusinessErrorCode;
import com.cyberpeace.cr.crbase.constant.CrCommonConstants;
import com.cyberpeace.cr.crbase.controller.req.ListQuery;
import com.cyberpeace.cr.crbase.dao.entity.BusinessTemplate;
import com.cyberpeace.cr.crbase.dao.entity.TrainRecord;
import com.cyberpeace.cr.crbase.service.*;
import com.cyberpeace.cr.crbase.service.context.AddTemplateMission;
import com.cyberpeace.cr.crbase.service.context.ColorMission;
import com.cyberpeace.cr.crbase.service.context.MissionSchemeObject;
import com.cyberpeace.cr.crbase.service.context.UserData;
import com.cyberpeace.cr.crbase.service.context.evaluation.EvaluationListReq;
import com.cyberpeace.cr.crbase.service.context.evaluation.EvaluationListRsp;
import com.cyberpeace.cr.crbase.service.context.mission.TimeLineData;
import com.cyberpeace.cr.crbase.service.context.mission.TimeLineEvent;
import com.cyberpeace.cr.crbase.service.context.resource.IndustrySituationConfig;
import com.cyberpeace.cr.crbase.service.context.role.BaseRole;
import com.cyberpeace.cr.crbase.service.context.role.RoleQuery;
import com.cyberpeace.cr.crbase.service.context.role.RoleUsers;
import com.cyberpeace.cr.crbase.service.context.role.UserRole;
import com.cyberpeace.cr.crbase.utils.CrCommonUtil;
import com.cyberpeace.cr.teamtrain.controller.rsp.TeamRoomRsp;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoom;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoomData;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamTemplate;
import com.cyberpeace.cr.teamtrain.dao.mapper.TeamRoomMapper;
import com.cyberpeace.cr.teamtrain.dao.mapper.TeamTemplateMapper;
import com.cyberpeace.cr.teamtrain.service.TeamRoomService;
import com.cyberpeace.cr.teamtrain.service.TeamTemplateService;
import com.cyberpeace.cr.teamtrain.service.context.RoleListContext;
import com.cyberpeace.cr.teamtrain.service.context.RoomRole;
import com.cyberpeace.cr.teamtrain.service.context.TeamTrainRoomContext;
import com.cyberpeace.cs.dao.entity.LocalScene;
import com.cyberpeace.cs.service.LocalSceneService;
import com.cyberpeace.integratation.model.scene.TopoDigest;
import com.cyberpeace.integratation.service.RemoteTopoService;
import com.cyberpeace.integratation.service.RemoteUserService;
import com.google.common.collect.Lists;

import lombok.extern.slf4j.Slf4j;

/**
 * 团队房间Service实现
 *
 * @author SN
 * @date 2024/11/14
 */
@Service
@Slf4j
public class TeamRoomServiceImpl extends ServiceImpl<TeamRoomMapper, TeamRoom> implements TeamRoomService {

	/**
	 * 团队房间Mapper
	 */
	@Autowired
	private TeamRoomMapper teamRoomMapper;

	/**
	 * 团队模板Mapper
	 */
	@Autowired
	private TeamTemplateMapper teamTemplateMapper;

	/**
	 * 训练记录Service
	 */
	@Autowired
	private TrainRecordService trainRecordService;

	/**
	 * 团队模板Service
	 */
	@Autowired
	private TeamTemplateService teamTemplateService;

	/**
	 * 业务模板Service
	 */
	@Autowired
	private BusinessTemplateService businessTemplateService;

	/**
	 * 任务Service
	 */
	@Autowired
	private MissionService missionService;

	/**
	 * 靶场岗位Service
	 */
	@Autowired
	private CrRoleService crRoleService;

	/**
	 * 靶场任务Service
	 */
	@Autowired
	private CrTaskService crTaskService;

	/**
	 * 远程用户Service
	 */
	@Autowired
	private RemoteUserService remoteUserService;

	/**
	 * 事务模板
	 */
	@Autowired
	private TransactionTemplate transactionTemplate;

	/**
	 * 远程拓扑Service
	 */
	@Autowired
	private RemoteTopoService remoteTopoService;

	/**
	 * 当地场景Service
	 */
	@Autowired
	private LocalSceneService localSceneService;

	/**
	 * 靶场时间轴Service
	 */
	@Autowired
	private CrTimelineService crTimelineService;

	/**
	 * RTKS相关Service
	 */
	@Autowired
	private RtksRelatedService rtksRelatedService;

	/**
	 * 失败日志
	 */
	private static final String FAIL_LOG="failed to get TeamRoom with Id [{}]";
	/**
	 * 许可日志
	 */
	private static final String PERMISSION_LOG="user does not have TeamRoom Permission！roomId=[{}], userId=[{}]";

	/**
	 * 获取团队房间数据由房间id
	 *
	 * @param resourceId 资源id
	 * @return {@code TeamRoomData }
	 */
	@Override
	public TeamRoomData getTeamRoomDataByRoomId(String resourceId) {

		TeamRoomData teamRoomData = teamRoomMapper.getTeamRoomRspByRoomId(resourceId);
		if (teamRoomData == null) {
			throw new ResourceNotFoundException(resourceId);
		}

		return teamRoomData;
	}

	@Override
	public TeamRoom create(TeamTrainRoomContext teamTrainRoomContext, String userId) {
		if (userId == null) {
			userId = UserInfoContext.getUserContext().getUserId();
		}

		TeamTemplate template = teamTemplateService.getById(teamTrainRoomContext.getTemplate());
		if (template == null) {
			throw new ResourceNotFoundException(teamTrainRoomContext.getTemplate());
		}
		validateName(teamTrainRoomContext.getName());

		BusinessTemplate businessTemplate = businessTemplateService
				.getById(template.getBusinessTemplateId());

		TeamRoom teamRoom = new TeamRoom(teamTrainRoomContext, template);
		teamRoom.setCreateUserId(userId);
		teamRoom.setCopyedTopoId(localSceneService.copyTopo(businessTemplate.getTopoId(), teamRoom.getName()));
		teamRoom.setTeamTemplateName(businessTemplate.getName());
		teamRoom.setTrainingStatus(TeamRoom.TrainingStatusCode.UNOPENED.getCode());
		// 行业态势-攻击路径
		if (StringUtils.isNotBlank(template.getSituationConfig())) {
			IndustrySituationConfig config = JsonUtil.toJsonObject(template.getSituationConfig(),
					IndustrySituationConfig.class);
			teamRoom.setAreaPath(JsonUtil.arrayToString(config.getStage_path()));
		}

		String finalUserId = userId;
		transactionTemplate.execute(new TransactionCallbackWithoutResult() {

			@Override
			protected void doInTransactionWithoutResult(TransactionStatus transactionStatus) {
				save(teamRoom);

				List<RoleListContext> originRoles = JsonUtil
						.toJsonObjectArray(template.getRoleConfig(), RoleListContext.class);
				List<RoomRole> users = teamTrainRoomContext.getRoleConfig();
				int index = 0;
				RoleListContext<MissionStageScheme> teacherRole = new RoleListContext<>();
				// 教员
				teacherRole.setName(TeamRoleGroup.TEACHER.getDesc());
				teacherRole.setRoleGroup(TeamRoleGroup.TEACHER);
				originRoles.add(0, teacherRole);

				for (RoleListContext<MissionStageScheme> originRole : originRoles) {
					originRole.setId(null);

					CrRole crRole = BeanUtils.deepCopy(originRole, CrRole.class);
					if (users.get(index).getUsers().isEmpty()) {
						log.error("role users cannot be empty！teamRoomName=[{}]",
								teamRoom.getName());
						throw new BusinessException(CrBusinessErrorCode.ROLE_USERS_NOT_BE_EMPTY);
					}
					crRole.setUserIdList(users.get(index).getUsers());
					crRole.setRoomId(teamRoom.getResourceId());
					crRole.setBusinessType(BusinessType.TRAINING_TEAM.getCode());
					List<MissionStageScheme> copyMission = getNewRoomScheme(
							JsonUtil.toJsonString(originRole.getMissionsScheme()),
							teamRoom.getResourceId(), finalUserId);
					crRole.setMissionStageSchemes(copyMission);
					// 学员
					if (crRole.getRoleGroup() == null) {
						crRole.setRoleGroup(TeamRoleGroup.STUDENT);
					}
					CrRoleNodesData nodesData = new CrRoleNodesData();
					nodesData.setAssetNodes(originRole.getAssetNodes());
					nodesData.setVisibleNodes(originRole.getVisibleNodes());
					crRole.setNodesData(nodesData);
					// 创建房间时保存原始节点配置快照，用于动态更新场景后恢复
					crRole.setNodesSnapshot(crRole.getNodes());
					crRoleService.save(crRole);

					index++;
				}

			}

		});

		return teamRoom;
	}

	/**
	 * 创建
	 *
	 * @param teamTrainRoomContext 团队训练房间上下文
	 * @return {@code TeamRoom }
	 */
	@Override
	public TeamRoom create(TeamTrainRoomContext teamTrainRoomContext) {
		return create(teamTrainRoomContext, null);
	}

	/**
	 * 根据模板的任务id，复制任务并获取新的id，返回新的json字符串
	 *
	 * @param missionsScheme
	 * @param roomId         房间id
	 * @return
	 */
	private List<MissionStageScheme> getNewRoomScheme(String missionsScheme, String roomId, String userId) {
		ColorMission<AddTemplateMission> colorMission = JSON.parseObject(missionsScheme,
				new TypeReference<ColorMission<AddTemplateMission>>() {});
		if (null == colorMission || null == colorMission.getSchemeData()) {
			return new ArrayList<>();
		}

		List<MissionStageScheme> missionStageSchemes = Lists.newArrayList();
		List<String> originMissionIds = Lists.newArrayList();
		// 遍历每个阶段
		for (MissionSchemeObject<AddTemplateMission> schemeDatum : colorMission.getSchemeData()) {

			List<AddTemplateMission> missions = schemeDatum.getMissions();
			// 遍历每个任务
			for (AddTemplateMission mission : missions) {
				originMissionIds.add(mission.getResourceId());
			}
		}

		Map<String, String> originMissionMaps = missionService.copyScheme(originMissionIds,
				userId, roomId);

		// 遍历每个阶段设置新的任务id
		for (MissionSchemeObject<AddTemplateMission> schemeDatum : colorMission.getSchemeData()) {
			MissionStageScheme missionStageScheme = new MissionStageScheme();

			List<String> targetMissionIds = Lists.newArrayList();

			// 遍历每个任务设置新的任务id
			for (AddTemplateMission mission : schemeDatum.getMissions()) {
				targetMissionIds.add(originMissionMaps.getOrDefault(mission.getResourceId(),
						mission.getResourceId()));
			}
			missionStageScheme.setStage(schemeDatum.getStage());
			missionStageScheme.setDynamic(schemeDatum.getDynamic());
			missionStageScheme.setMissions(targetMissionIds);

			missionStageSchemes.add(missionStageScheme);
		}
		return missionStageSchemes;
	}

	/**
	 * 更新 Team Room
	 *
	 * @param teamTrainRoomContext 团队训练房间上下文
	 * @param teamRoom             团队会议室
	 */
	@Override
	public void updateTeamRoom(TeamTrainRoomContext teamTrainRoomContext, TeamRoom teamRoom) {

		// 房间编辑不得回写此前读取的训练状态、场景关联或复盘记录。
		LambdaUpdateWrapper<TeamRoom> changes = new LambdaUpdateWrapper<TeamRoom>()
				.eq(TeamRoom::getResourceId, teamRoom.getResourceId())
				.set(TeamRoom::getUpdateTime, new Date());
		if (!StringUtils.isBlank(teamTrainRoomContext.getName())
				&& !teamRoom.getName().equals(teamTrainRoomContext.getName())) {
			validateName(teamTrainRoomContext.getName());
			changes.set(TeamRoom::getName, teamTrainRoomContext.getName());
			teamRoom.setName(teamTrainRoomContext.getName());
		}
		if (teamTrainRoomContext.getCategory() != null) {
			changes.set(TeamRoom::getSubType, teamTrainRoomContext.getCategory());
		}
		if (!StringUtils.isBlank(teamTrainRoomContext.getDescription())) {
			changes.set(TeamRoom::getDescription, teamTrainRoomContext.getDescription());
		}
		if (teamTrainRoomContext.getPreSkill() != null
				&& teamTrainRoomContext.getPreSkill().size() > 0) {
			changes.set(TeamRoom::getPreSkills, JsonUtil.toJsonString(teamTrainRoomContext.getPreSkill()));
		}
		if (teamTrainRoomContext.getTrainSkill() != null
				&& teamTrainRoomContext.getTrainSkill().size() > 0) {
			changes.set(TeamRoom::getTrainSkills, JsonUtil.toJsonString(teamTrainRoomContext.getTrainSkill()));
		}
		if (teamTrainRoomContext.getStartTime() != null) {
			changes.set(TeamRoom::getStartTime, teamTrainRoomContext.getStartTime());
		}
		if (teamTrainRoomContext.getEndTime() != null) {
			changes.set(TeamRoom::getEndTime, teamTrainRoomContext.getEndTime());
		}
		if (teamTrainRoomContext.getEnableRecording() != null) {
			changes.set(TeamRoom::getEnableRecording, teamTrainRoomContext.getEnableRecording());
		}
		if (teamTrainRoomContext.getLogo() != null) {
			changes.set(TeamRoom::getLogo, teamTrainRoomContext.getLogo());
		}

		transactionTemplate.execute(new TransactionCallbackWithoutResult() {

			@Override
			protected void doInTransactionWithoutResult(TransactionStatus transactionStatus) {
				update(changes);
				if (teamTrainRoomContext.getRoleConfig() != null
						&& teamTrainRoomContext.getRoleConfig().size() > 0) {

					Map<String, RoomRole> roomRoleMap = teamTrainRoomContext.getRoleConfig()
							.stream().collect(Collectors.toMap(RoomRole::getResourceId, bo -> bo));

					RoleQuery roleQuery = new RoleQuery();
					roleQuery.setRoomId(teamRoom.getResourceId());
					List<CrRole> crRoleList = crRoleService.selectCrRoleByRoomId(roleQuery);

					crRoleList.forEach(crRole -> {
						List<String> users = roomRoleMap.get(crRole.getResourceId()).getUsers();
						if (users.size() == 0) {
							log.error("role users cannot be empty！teamRoomName=[{}]",
									teamRoom.getName());
							throw new BusinessException(
									CrBusinessErrorCode.ROLE_USERS_NOT_BE_EMPTY);
						}
						crRole.setUserIdList(users);
						crRoleService.updateById(crRole);

					});
				}
			}
		});

	}

	@Override
	public IPage<TeamRoomData> list(ListQuery listQuery) {
		return this.list(listQuery, false);
	}

	/**
	 * 列表
	 *
	 * @param listQuery 列表查询
	 * @return {@code IPage<TeamRoomData> }
	 */
	@Override
	public IPage<TeamRoomData> list(ListQuery listQuery, boolean isOut) {
		Page<TeamRoomData> page = listQuery.toPageParam();
		if (!isOut) {
			String userId = UserInfoContext.getUserContext().getUserId();
			listQuery.setIds(crRoleService.getRoomIdsByUserId(userId));
		} else {
			listQuery.setIds(getReadableRoomIds());
		}

		return teamRoomMapper.listTeamRoom(page, listQuery);
	}

	@Override
	public List<String> getReadableRoomIds() {
		UserInfo user = UserInfoContext.getUserContext();
		if (user == null) {
			throw new UnauthenticatedException();
		}
		return user.isAdmin() || user.isSuperuser() ? null
				: teamRoomMapper.selectParticipatingRoomIds(user.getUserId());
	}

	@Override
	public void checkReadPermission(String roomId) {
		List<String> roomIds = getReadableRoomIds();
		if (roomIds != null && !roomIds.contains(roomId)) {
			throw new BusinessException(CrBusinessErrorCode.PERMISSION_DENIED);
		}
	}

	/**
	 * 改变训练状态
	 *
	 * @param roomId 房间id
	 * @return {@code Integer }
	 */
	@Override
	public Integer changeTrainingStatus(String roomId, Integer requestedStatus) {
		TeamRoom teamRoom = getById(roomId);
		Integer previousStatus = teamRoom.getTrainingStatus();
		Integer opening = TeamRoom.TrainingStatusCode.OPENING.getCode();
		Integer ended = TeamRoom.TrainingStatusCode.ENDED.getCode();
		Integer targetStatus = requestedStatus == null
				? (teamRoom.isUnopened() ? opening : ended) : requestedStatus;

		if (!opening.equals(targetStatus) && !ended.equals(targetStatus)) {
			throw new BusinessException(ErrorCode.DIRECT_MSG_EXCEPTION, "无效的目标训练状态");
		}
		if (requestedStatus != null && Objects.equals(previousStatus, targetStatus)) {
			// 同一个操作重复提交，不再切换状态或重复创建记录。
			return targetStatus;
		}
		if (teamRoom.isEnded()) {
			log.error("teamTrain is over! roomId=[{}]", roomId);
			throw new BusinessException(CrBusinessErrorCode.TRAIN_IS_OVER);
		}
		if (teamRoom.isUnopened() && ended.equals(targetStatus)) {
			throw new BusinessException(CrBusinessErrorCode.TRAIN_NOT_BEGIN);
		}
		if (!(teamRoom.isUnopened() && opening.equals(targetStatus))
				&& !(teamRoom.isOpening() && ended.equals(targetStatus))) {
			throw new BusinessException(ErrorCode.DIRECT_MSG_EXCEPTION, "当前训练状态不允许该操作");
		}

		// 模板可能已删除，保留原有业务模板 ID 回退规则。
		TeamTemplate teamTemplate = opening.equals(targetStatus)
				? teamTemplateMapper.selectById(teamRoom.getTeamTemplateId()) : null;
		String businessTemplateId = teamTemplate == null
				? teamRoom.getTeamTemplateId() : teamTemplate.getBusinessTemplateId();
		Boolean changed = transactionTemplate.execute(transactionStatus -> {
			// 只修改训练状态，并使用原状态作为更新条件，避免同时开始/结束造成重复记录。
			boolean updated = update(new LambdaUpdateWrapper<TeamRoom>()
					.eq(TeamRoom::getResourceId, roomId)
					.eq(TeamRoom::getTrainingStatus, previousStatus)
					.set(TeamRoom::getTrainingStatus, targetStatus)
					.set(TeamRoom::getUpdateTime, new Date()));
			if (!updated) {
				return false;
			}
			if (opening.equals(targetStatus)) {
				TrainRecord record = trainRecordService.getByRoomId(roomId);
				if (record == null) {
					trainRecordService.saveRecord(teamRoom.getName(), businessTemplateId, roomId,
							teamRoom.getCreateUserId(),
							BusinessType.TRAINING_TEAM.getCode());
				} else if (record.getEndTime() != null) {
					throw new BusinessException(CrBusinessErrorCode.TRAIN_IS_OVER);
				}
				// 兼容历史状态被覆盖为未开始、但已有未结束训练记录的房间，保留实际开始时间。
			} else {
				trainRecordService.updateEndTimeByRoomId(roomId, new Date());
			}
			return true;
		});
		if (!Boolean.TRUE.equals(changed)) {
			// 更新竞争失败后重新读取已提交的状态，不进行第二次切换。
			if (Objects.equals(getTrainingStatus(roomId), targetStatus)) {
				return targetStatus;
			}
			throw new BusinessException(ErrorCode.DIRECT_MSG_EXCEPTION, "训练状态已变化，请刷新后重试");
		}
		// 事务提交后通知前端；通知失败不应把已成功的状态变更报告为失败。
		try {
			crTaskService.pushStatusWs(roomId, targetStatus);
		} catch (RuntimeException e) {
			log.warn("Failed to push training status, roomId=[{}], status=[{}]", roomId, targetStatus, e);
		}
		return targetStatus;
	}

	/**
	 * 获取训练状态
	 *
	 * @param roomId 房间id
	 * @return {@code Integer }
	 */
	@Override
	public Integer getTrainingStatus(String roomId) {
		TeamRoom room = teamRoomMapper.selectById(roomId);
		if (room == null) {
			throw new ResourceNotFoundException(roomId);
		}
		return room.getTrainingStatus();
	}

	/**
	 * 获取用户列表
	 *
	 * @param roomId 房间id
	 * @return {@code List<UserRole> }
	 */
	@Override
	public List<UserRole> getUserList(String roomId) {
		List<UserRole> userRoleList = Lists.newArrayList();

		RoleQuery roleQuery = new RoleQuery();
		roleQuery.setRoomId(roomId);
		List<String> userList = Lists.newArrayList();

		List<CrRole> crRoles = crRoleService.selectCrRoleByRoomId(roleQuery);
		for (CrRole crRole : crRoles) {
			// 获取每个学员用户，以及学员id
			if (crRole.isTeamStudent()) {
				List<String> users = crRole.getUserIdList();
				users.forEach(user -> {
					UserRole userRole = new UserRole();
					userRole.setResourceId(user);
					userRole.setRoleName(crRole.getName());
					userRole.setRoleDesc(crRole.getDescription());
					userRoleList.add(userRole);
					userList.add(user);
				});

			}
		}

		List<UserInfo> userInfoList = remoteUserService.getByIdList(userList);
		if (userInfoList.size() != userList.size()) {
			log.error("user_info_missing！userList=[{}]", JsonUtil.toJsonString(userList));
			throw new BusinessException(ErrorCode.USER_INFO_MISSING);
		}

		Map<String, UserInfo> userInfoMap = userInfoList.stream()
				.collect(Collectors.toMap(UserInfo::getUserId, bo -> bo));

		for (UserRole userRole : userRoleList) {
			userRole.setName(userInfoMap.get(userRole.getResourceId()).getName());
			userRole.setUsername(userInfoMap.get(userRole.getResourceId()).getUserName());
			userRole.setLogo(userInfoMap.get(userRole.getResourceId()).getAvatarUrl());
		}

		return userRoleList;
	}

	/**
	 * 获取由当地场景id
	 *
	 * @param localSceneId 当地场景id
	 * @return {@code TeamRoom }
	 */
	@Override
	public TeamRoom getByLocalSceneId(String localSceneId) {
		TeamRoom room = teamRoomMapper.selectByLocalSceneId(localSceneId);
		if (room == null) {
			log.error("failed to get TeamRoom with localSceneId [{}]", localSceneId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}
		return room;
	}

	/**
	 * 获取由id
	 *
	 * @param roomId 房间id
	 * @return {@code TeamRoom }
	 */
	@Override
	public TeamRoom getById(String roomId) {
		TeamRoom room = teamRoomMapper.selectById(roomId);
		if (room == null) {
			log.error(FAIL_LOG, roomId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}
		return room;
	}

	/**
	 * 获取学员时间线
	 *
	 * @param roomId 房间id
	 * @return {@code TimeLineData }
	 */
	@Override
	public TimeLineData getStudentsTimeLine(String roomId) {
		TimeLineData timeLineData = new TimeLineData();
		setTime(timeLineData, roomId);

		List<TimeLineEvent> timeLineEventList = crTimelineService.getReplayEvents(roomId,
				UserInfoContext.getUserContext().getUserId());

		timeLineData.setData(timeLineEventList);
		return timeLineData;
	}

	/**
	 * 获取时间线
	 *
	 * @param roomId 房间id
	 * @return {@code TimeLineData }
	 */
	@Override
	public TimeLineData getTimeLine(String roomId) {
		TimeLineData timeLineData = new TimeLineData();
		// 设置开始时间、结束时间
		setTime(timeLineData, roomId);
		// 获取事件列表
		List<TimeLineEvent> timeLineEventList = crTimelineService.getTimelineEventsByRoomId(roomId);
		timeLineData.setUserTimeLineConfig(timeLineEventList);
		return timeLineData;
	}

	/**
	 * 检查学员许可
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 */
	@Override
	public void checkStudentPermission(String roomId, String userId) {
		permissionCheck(roomId, userId);
	}

	/**
	 * 获取学员角色
	 *
	 * @param roomId 房间id
	 * @return {@code List<CrRole> }
	 */
	@Override
	public List<CrRole> getStudentsRoles(String roomId) {
		return crRoleService.getRolesByRoomAndGroups(roomId,
				Lists.newArrayList(TeamRoleGroup.STUDENT.getCode()));
	}

	/**
	 * 获取评估列表
	 *
	 * @param req 请求体
	 * @return {@code List<EvaluationListRsp> }
	 */
	@Override
	public List<EvaluationListRsp> getEvaluationList(EvaluationListReq req) {
		return crTaskService.getEvaluationList(req);
	}

	/**
	 * 获取持续时间
	 * 取模板里的设置时长，模板被删除则取创建房间时设置的小时数
	 *
	 * @param roomId 房间id
	 * @return {@code Integer}
	 */
	@Override
	public Integer getDuration(String roomId) {
		TeamRoom room = getById(roomId);
		TeamTemplate template = teamTemplateService.getById(room.getTeamTemplateId());
		if (null != template) {
			return template.getDurationTime();
		} else {
			return (int) ((room.getEndTime().getTime() - room.getStartTime().getTime()) / 3600000);
		}
	}

	/**
	 * 获取挡泥板信息
	 *
	 * @param myRole        我的岗位
	 * @param roomId        房间id
	 * @param currentUserId 当前用户id
	 * @return {@code DashboardInfo }
	 */
	@Override
	public DashboardInfo getDashboardInfo(CrRole myRole, String roomId, String currentUserId) {
		DashboardInfo dashboardInfo = new DashboardInfo();
		// 添加常量供前端使用
		crRoleService.combineRoleConst(dashboardInfo);

		RoleQuery roleQuery = new RoleQuery();
		roleQuery.setRoomId(roomId);

		List<CrRole> crRoles = crRoleService.selectCrRoleByRoomId(roleQuery);
		List<String> userIds = Lists.newArrayList();
		crRoles.forEach(role -> userIds.addAll(role.getUserIdList()));
		// 获取全部用户
		Map<String, UserInfo> userInfoMap = remoteUserService.getIdUserInfoMap(userIds);

		// 自己
		final DashboardUser[] mineArr = new DashboardUser[1];
		// 好友列表
	 	final List<DashboardUser> friend = Lists.newArrayList();
		// 团队群组
		List<String> teamMembers = Lists.newArrayList();

		crRoles.forEach(role -> {
			List<String> userIdList = role.getUserIdList();
			// 过滤不存在用户
			userIdList = userIdList.stream()
					.filter(userInfoMap::containsKey)
					.collect(Collectors.toList());
			role.setUserIdList(userIdList);

			teamMembers.addAll(userIdList);


			// 将自己的信息单独列出来
			Optional<String> first = userIdList.stream()
					.filter(userId -> userId.equals(currentUserId))
					.findFirst();
			String myUserId = first.orElse("");
			if(StringUtils.isNotEmpty(myUserId)) {
				mineArr[0] = (buildDashboardUser(role, myUserId, userInfoMap));
			}

			userIds.addAll(role.getUserIdList());

			userIdList = userIdList.stream()
					.filter(item -> !currentUserId.equals(item))
					.collect(Collectors.toList());
			role.setUserIdList(userIdList);
			// 添加所有人作为好友列表
			friend.addAll(buildDashboardUser(role, userInfoMap));
		});

		DashboardUser mine = mineArr[0];
		mine.username(userInfoMap.get(mine.getId()).getUserName())
				.name(userInfoMap.get(mine.getId()).getName())
				.avatar(userInfoMap.get(mine.getId()).getAvatarUrl());

		// 好友列表封装
		DashboardFriend dashboardFriend = new DashboardFriend();
		dashboardFriend.setId(1);
		dashboardFriend.setGroupname(DashboardFriend.GROUP_NAME.FRIEND_LIST.getDesc());
		dashboardFriend.setList(friend);

		// 群组封装
		List<DashboardGroup> groups = Lists.newArrayList();
		confirmAvatarFile(CrCommonConstants.TEAM_GROUP_AVATAR, CrCommonConstants.TEAM_GROUP_JAR_AVATAR);
		DashboardGroup teamGroup = new DashboardGroup(RbRoleGroup.TEAM_GROUP.getMsg(),
				RbRoleGroup.TEAM.getCode(),
				CrCommonConstants.TEAM_GROUP_AVATAR);
		teamGroup.setMembers(teamMembers);
		teamGroup.setId(roomId);
		groups.add(teamGroup);


		dashboardInfo.setMine(mine);
		dashboardInfo.setFriend(Lists.newArrayList(dashboardFriend));
		dashboardInfo.setGroup(groups);

		return dashboardInfo;
	}

	/**
	 * 检查房间权限
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 * @return {@code CrRole }
	 */
	@Override
	public CrRole checkRoomPermission(String roomId, String userId) {
		TeamRoom rbRoom = getById(roomId);
		if (rbRoom == null) {
			log.error(FAIL_LOG, roomId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}

		CrRole crRole = crRoleService.getCrRoleByRoomIdAndUserId(roomId, userId);
		if (crRole == null) {
			log.error(PERMISSION_LOG, roomId,
					userId);
			throw new BusinessException(CrBusinessErrorCode.PERMISSION_DENIED);
		}
		return crRole;
	}

	/**
	 * 获取成员信息
	 *
	 * @param roleId 岗位id
	 * @param roomId 房间id
	 * @return {@code List<DashboardUser> }
	 */
	@Override
	public List<DashboardUser> getMembersInfo(String roleId, String roomId) {
		List<DashboardUser> friend = Lists.newArrayList();
		//团队训练目前只有一个群,默认设置为大群所有人
		Integer roleGroup = 2;
		List<CrRole> crRoles = crRoleService.selectCrRoleByRoomIdAndRoleId(roomId, roleId, roleGroup, BusinessType.TRAINING_TEAM.getCode());
		final List<String> userIds = new ArrayList<>();
		crRoles.forEach(role -> userIds.addAll(role.getUserIdList()));

		// 获取全部用户
		Map<String, UserInfo> userInfoMap = remoteUserService.getIdUserInfoMap(userIds);

		crRoles.forEach(role -> {
			List<String> userIdList = role.getUserIdList();
			// 过滤不存在用户
			userIdList = userIdList.stream()
					.filter(userInfoMap::containsKey)
					.collect(Collectors.toList());
			role.setUserIdList(userIdList);

			List<DashboardUser> dashboardUsers = buildDashboardUser(role, userInfoMap);
			friend.addAll(dashboardUsers);
		});

		return friend;
	}

	/**
	 * 获取或例外由id
	 *
	 * @param roomId 房间id
	 * @return {@code TeamRoom }
	 */
	@Override
	public TeamRoom getOrExceptionById(String roomId) {
		TeamRoom room = getById(roomId);
		if (null == room) {
			log.error("failed to get team room by room_id: [{}]", roomId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}
		return room;
	}

	/**
	 * 获取时间线
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 * @return {@code TimeLineData }
	 */
	@Override
	public TimeLineData getTimeLine(String roomId, String userId) {
		TimeLineData timeLineData = new TimeLineData();
		setTime(timeLineData, roomId);
		// 传入用户id，则展示事件，否则只提供开始时间、结束时间
		if (StringUtils.isNotBlank(userId)) {
			List<TimeLineEvent> eventList = crTimelineService.getReplayEvents(roomId, userId);
			timeLineData.setEvents(eventList);
		}
		return timeLineData;
	}

	/**
	 *
	 * @param listQuery
	 * @param isOut 是否外部接口
	 * @return
	 */
	@Override
	public ListRsp<TeamRoomRsp> listRoom(ListQuery listQuery, boolean isOut) {
		String userId = "";
		if (!isOut) {
			userId = UserInfoContext.getUserContext().getUserId();
		}

		// 默认时间排序
		listQuery.setSort("cr_team_room.name");

		IPage<TeamRoomData> data = this.list(listQuery, isOut);

		// 训练场景拓扑节点数量获取
		List<String> topoIds = data.getRecords().stream()
				.filter(room -> room.getDemoTopoDigest() == null)
				.map(TeamRoomData::getCopyedTopoId).collect(Collectors.toList());
		Map<String, TopoDigest> topologyNodesStats = topoIds.isEmpty() ? Collections.emptyMap()
				: remoteTopoService.batchGetTopoDigest(topoIds);
		ListRsp<TeamRoomRsp> teamRoomRspListRsp = new ListRsp<>();

		List<TeamRoomRsp> teamRoomRspList = Lists.newArrayList();

		// attack engage relation
		List<String> businessTemplateIds = data.getRecords().stream()
				.map(TeamRoomData::getBusinessTemplateId).collect(Collectors.toList());

		Map<String, List<NameCount>> attackRelCount = rtksRelatedService
				.countAttackRel(businessTemplateIds);
		Map<String, List<NameCount>> icsRelCount = rtksRelatedService
				.countAttackRel(businessTemplateIds);
		Map<String, List<NameCount>> engageRelCount = rtksRelatedService
				.countEngageRel(businessTemplateIds);

		// get roles and users
		List<String> roomIdList = data.getRecords().stream().map(TeamRoomData::getResourceId)
				.collect(Collectors.toList());
		Map<String, List<CrRole>> roomRoleMap = crRoleService
				.getRoomRoleMapByRoomIdList(roomIdList);
		List<String> userIds = Lists.newArrayList();
		for (List<CrRole> roleList : roomRoleMap.values()) {
			for (CrRole role : roleList) {
				userIds.addAll(role.getUserIdList());
			}
		}
		Map<String, UserInfo> userInfoMap = remoteUserService.getIdUserInfoMap(userIds);

		// 填充数据
		for (TeamRoomData teamRoomData : data.getRecords()) {
			TopoDigest topoDigest = teamRoomData.getDemoTopoDigest() == null
					? topologyNodesStats.get(teamRoomData.getCopyedTopoId())
					: JsonUtil.toJsonObject(teamRoomData.getDemoTopoDigest(), TopoDigest.class);
			RoleQuery roleQuery = new RoleQuery();
			roleQuery.setRoomId(teamRoomData.getResourceId());

			List<CrRole> crRoles = roomRoleMap.get(teamRoomData.getResourceId());

			TeamRoomRsp teamRoomRsp = BeanUtils.copy(teamRoomData, TeamRoomRsp.class);
			XdBusinessType xdBusinessType = XdBusinessType.getByCode(teamRoomRsp.getXdType());
			teamRoomRsp.setTrainXdType(xdBusinessType.getType());
			teamRoomRsp.setTrainXdSubType(xdBusinessType.getDesc());
			if (!isOut || (UserInfoContext.getUserContext()!= null && StringUtils.isNotEmpty(UserInfoContext.getUserContext().getUserId()))) {
				teamRoomRsp.setTrainingRoleData(getSelfRoleUsers(crRoles, UserInfoContext.getUserContext().getUserId(), userInfoMap));
			}
			teamRoomRsp.setRolesData(Lists.newArrayList());
			// node count ,differs by role
			if (!isOut || (UserInfoContext.getUserContext()!= null && StringUtils.isNotEmpty(UserInfoContext.getUserContext().getUserId()))) {
				CrRole selfRole = crRoles.stream().filter(role -> role.containsUser(
						UserInfoContext.getUserContext().getUserId())).findFirst().orElse(null);
				if (null == selfRole || selfRole.isTeamTeacher()) {
					teamRoomRsp.setNodesCount(
							topoDigest.getNodeCounts());
				} else {
					teamRoomRsp.setNodesCount(selfRole.getVisibleNodeCount());
				}
			}

			teamRoomRsp.setResourceOccupiedNums(topoDigest.getResourceOccupiedNums());
			teamRoomRsp.setPreSkill(
					JsonUtil.toJsonObjectArray(teamRoomData.getPreSkill(), String.class));
			teamRoomRsp.setTrainSkill(
					JsonUtil.toJsonObjectArray(teamRoomData.getTrainSkill(), String.class));
			// set attack engage relation
			teamRoomRsp.setIsAttackRelated(
					attackRelCount.containsKey(teamRoomRsp.getBusinessTemplateId()));
			teamRoomRsp.setAttackCount(attackRelCount
					.getOrDefault(teamRoomRsp.getBusinessTemplateId(), Lists.newArrayList()));
			teamRoomRsp
					.setIsIcsRelated(icsRelCount.containsKey(teamRoomRsp.getBusinessTemplateId()));
			teamRoomRsp.setIcsCount(icsRelCount.getOrDefault(teamRoomRsp.getBusinessTemplateId(),
					Lists.newArrayList()));
			teamRoomRsp.setIsEngageRelated(
					engageRelCount.containsKey(teamRoomRsp.getBusinessTemplateId()));
			teamRoomRsp.setEngageCount(engageRelCount
					.getOrDefault(teamRoomRsp.getBusinessTemplateId(), Lists.newArrayList()));

			teamRoomRspList.add(teamRoomRsp);
		}

		teamRoomRspListRsp.setList(teamRoomRspList);
		teamRoomRspListRsp.setTotal(data.getTotal());
		teamRoomRspListRsp.setLastPage(data.getPages());
		teamRoomRspListRsp.setCurrentPage(data.getCurrent());

		return teamRoomRspListRsp;
	}

	/**
	 * 列表室
	 *
	 * @param listQuery 列表查询
	 * @return {@code ListRsp<TeamRoomRsp> }
	 */
	@Override
	public ListRsp<TeamRoomRsp> listRoom(ListQuery listQuery) {
		return listRoom(listQuery, false);
	}

	/**
	 * 确认头像文件
	 *
	 * @param filePath    文件路径
	 * @param jarFilePath jar 文件路径
	 */
	private void confirmAvatarFile(String filePath, String jarFilePath) {
		File file = new File(filePath);
		if(file.exists()) {
			return ;
		}
		if(!file.getParentFile().exists()) {
			file.getParentFile().mkdirs();
		}

		try(
				InputStream inputStream = this.getClass().getClassLoader().getResourceAsStream(jarFilePath);
				OutputStream outputStream = new FileOutputStream(file);
		) {
			int read = 0;
			byte[] bytes = new byte[2048];
			while((read = inputStream.read(bytes)) > 0) {
				outputStream.write(bytes, 0, read);
			}
		} catch (Exception e) {
			log.error("file not found in directory{}",
					filePath);
			throw new BusinessException(
					CrBusinessErrorCode.NOT_PATH);
		}
	}

	/**
	 * Build Dashboard 用户
	 *
	 * @param role        岗位
	 * @param userInfoMap 用户信息映射
	 * @return {@code List<DashboardUser> }
	 */
	private List<DashboardUser> buildDashboardUser(CrRole role, Map<String, UserInfo> userInfoMap) {
		return role.getUserIdList().stream()
				.map(userId -> buildDashboardUser(role, userId, userInfoMap))
				.collect(Collectors.toList());
	}

	/**
	 * Build Dashboard 用户
	 *
	 * @param role        岗位
	 * @param userId      用户id
	 * @param userInfoMap 用户信息映射
	 * @return {@code DashboardUser }
	 */
	private DashboardUser buildDashboardUser(CrRole role, String userId, Map<String, UserInfo> userInfoMap) {
		UserInfo userInfo = userInfoMap.get(userId);

		DashboardUser dashboardUser = new DashboardUser();
		dashboardUser
				.id(userId)
				.status("online")
				.sign("")
				.avatar(userInfo.getAvatarUrl())
				.name(userInfo.getName())
				.username(userInfo.getUserName());
		if(role.isTeamTeacher()) {
			dashboardUser.role(TeamRoleGroup.TEACHER.getMsg());
		}
		if(role.isTeamStudent()) {
			dashboardUser.role(TeamRoleGroup.STUDENT.getMsg());
		}
		return dashboardUser;
	}

	/**
	 * 检查教员许可
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 */
	@Override
	public void checkTeacherPermission(String roomId, String userId) {
		permissionCheck(roomId, userId, TeamRoleGroup.TEACHER.getCode());

	}

	/**
	 * 检查房间开放情况
	 *
	 * @param roomId 房间id
	 */
	@Override
	public void checkRoomOpening(String roomId) {
		TeamRoom teamRoom = getById(roomId);

		if (teamRoom.isUnopened()) {
			log.error("teamTrain not begin! roomId=[{}]", roomId);
			throw new BusinessException(CrBusinessErrorCode.TRAIN_NOT_BEGIN);

		}
		if (teamRoom.isEnded()) {
			log.error("teamTrain is over! roomId=[{}]", roomId);
			throw new BusinessException(CrBusinessErrorCode.TRAIN_IS_OVER);

		}
	}

	/**
	 * 权限检查
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 */
	private void permissionCheck(String roomId, String userId) {
		TeamRoom teamRoom = getById(roomId);
		if (teamRoom == null) {
			log.error(FAIL_LOG, roomId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}

		try {
			crRoleService.getCrRoleByRoomIdAndUserId(roomId, userId);
		} catch (Exception e) {
			log.error(PERMISSION_LOG, roomId,
					userId);
			throw new BusinessException(CrBusinessErrorCode.PERMISSION_DENIED);
		}
	}

	/**
	 * 权限检查
	 *
	 * @param roomId    房间id
	 * @param userId    用户id
	 * @param roleGroup 岗位组
	 */
	private void permissionCheck(String roomId, String userId, Integer roleGroup) {
		TeamRoom teamRoom = getById(roomId);
		if (teamRoom == null) {
			log.error(FAIL_LOG, roomId);
			throw new BusinessException(CrBusinessErrorCode.ROOM_NOT_EXIST);
		}

		try {
			CrRole crRole = crRoleService.getCrRoleByRoomIdAndUserId(roomId, userId);

			if (!roleGroup.equals(crRole.getRoleGroup())) {
				log.error("permission denied！roomId=[{}]", roomId);
				throw new BusinessException(CrBusinessErrorCode.PERMISSION_DENIED);
			}

		} catch (Exception e) {
			log.error(PERMISSION_LOG, roomId,
					userId);
			throw new BusinessException(CrBusinessErrorCode.PERMISSION_DENIED);
		}

	}

	/**
	 * 获取当地场景
	 *
	 * @param teamRoomId 团队房间id
	 * @return {@code LocalScene }
	 */
	public LocalScene getLocalScene(String teamRoomId) {
		TeamRoom teamRoom = teamRoomMapper.selectById(teamRoomId);

		LocalScene localScene = new LocalScene();
		localScene.setUserId(UserInfoContext.getUserContext().getUserId());
		localScene.setSceneStatus(SceneStatusEnum.INIT.getCode());
		localScene.setBusinessCode(BusinessCode.TEAM_TRAINING.getCode());

		localScene.setDestroyMode(LocalScene.DestroyMode.MANUAL.getCode());
		localScene.setBusinessInstanceId(teamRoomId);
		localScene.setTopoId(teamRoom.getCopyedTopoId());

		return localScene;
	}

	/**
	 * 设置时间
	 *
	 * @param timeLineData 时间线数据
	 * @param roomId       房间id
	 */
	private void setTime(TimeLineData timeLineData, String roomId) {
		TeamRoomData teamRoom = getTeamRoomDataByRoomId(roomId);
		// 团队训练结束后，时间轴中蓝条（current_time）设为结束时间
		timeLineData.setCurrentTime(new Date());
		timeLineData.setStartTime(teamRoom.getSceneStartTime() == null ? teamRoom.getStartTime()
				: teamRoom.getSceneStartTime());

		Date endTime = teamRoom.getEndTime();

		if (teamRoom.getSceneStartTime() != null) {
			if (teamRoom.getSceneEndTime() == null) {
				long startToEnd = teamRoom.getEndTime().getTime()
						- teamRoom.getStartTime().getTime();
				long now = new Date().getTime();
				long sceneStartToNow = new Date().getTime()
						- teamRoom.getSceneStartTime().getTime();
				// 训练时长大于实际开始时间到当前时间的时长，时间间隔取训练时长,否则取当前时间
				if (startToEnd >= sceneStartToNow) {
					endTime = new Date(startToEnd + teamRoom.getSceneStartTime().getTime());
				} else {
					endTime = new Date(now);
				}
			}
			if (teamRoom.getSceneEndTime() != null
					&& teamRoom.getSceneEndTime().compareTo(teamRoom.getSceneStartTime()) > 0) {
				endTime = teamRoom.getSceneEndTime();

			}
		}

		timeLineData.setEndTime(endTime);
	}

	/**
	 * 验证名称
	 *
	 * @param name 名称
	 */
	private void validateName(String name) {
		// check if duplicate
		if (teamRoomMapper.existByName(name)) {
			log.error("training name duplicate！name=[{}]", name);
			throw new BusinessException(CrBusinessErrorCode.TRAINING_NAME_DUPLICATE);
		}
	}

	/**
	 * 获取自我岗位用户
	 *
	 * @param crRoles     靶场角色
	 * @param userId      用户id
	 * @param userInfoMap 用户信息映射
	 * @return {@code BaseRole }
	 */// 先获取实例列表中自己的角色，再获取所有的学员角色
	private BaseRole getSelfRoleUsers(List<CrRole> crRoles, String userId,
			Map<String, UserInfo> userInfoMap) {
		BaseRole baseRole = new BaseRole();
		List<RoleUsers> roleUsersList = Lists.newArrayList();
		crRoles.forEach(crRole -> {
			if (crRole.containsUser(userId)) {
				baseRole.setResourceId(crRole.getResourceId());
				baseRole.setName(crRole.getName());
				baseRole.setDescription(crRole.getDescription());
				baseRole.setRoleGroup(crRole.getRoleGroup());
			}
			RoleUsers roleUsers = new RoleUsers();
			roleUsers.setRoleName(crRole.getName());
			roleUsers.setRoleGroup(crRole.getRoleGroup());
			List<String> userNamesByRoleUsers = CrCommonUtil
					.getUserNamesByUserIds(crRole.getUserIdList(), userInfoMap);
			List<UserData> userDataList = CrCommonUtil.getUserDataList(crRole.getUserIdList(),
					userInfoMap);
			roleUsers.setUsers(userNamesByRoleUsers);
			roleUsers.setUserInfos(userDataList);
			roleUsersList.add(roleUsers);
		});

		baseRole.setRoleDataList(roleUsersList);

		return baseRole;
	}

}
