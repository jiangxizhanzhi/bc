package com.cyberpeace.cr.teamtrain.service;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.cyberpeace.common.model.ListRsp;
import com.cyberpeace.common.model.room.DashboardInfo;
import com.cyberpeace.common.model.room.DashboardUser;
import com.cyberpeace.cr.crbase.controller.req.ListQuery;
import com.cyberpeace.common.entity.CrRole;
import com.cyberpeace.cr.crbase.service.context.evaluation.EvaluationListReq;
import com.cyberpeace.cr.crbase.service.context.evaluation.EvaluationListRsp;
import com.cyberpeace.cr.crbase.service.context.mission.TimeLineData;
import com.cyberpeace.cr.crbase.service.context.role.UserRole;
import com.cyberpeace.cr.teamtrain.controller.rsp.TeamRoomRsp;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoom;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoomData;
import com.cyberpeace.cr.teamtrain.service.context.TeamTrainRoomContext;

/**
 * 团队房间Service
 *
 * @author SN
 * @date 2024/11/14
 */
public interface TeamRoomService extends IService<TeamRoom> {

	/** 当前登录人员可访问的实验；管理员返回 null，表示不限制。 */
	List<String> getReadableRoomIds();

	void checkReadPermission(String roomId);

	/**
	 * 通过id获取团队训练
	 *
	 * @param resourceId 训练实例id
	 * @return 团队训练实例数据
	 */
	TeamRoomData getTeamRoomDataByRoomId(String resourceId);

	/**
	 * 创建实例
	 *
	 * @param teamTrainRoomContext 团队训练实例数据
	 * @return 团队训练实例
	 */
	TeamRoom create(TeamTrainRoomContext teamTrainRoomContext);
	/**
	 * 创建实例
	 *
	 * @param teamTrainRoomContext 团队训练实例数据
	 * @return 团队训练实例
	 */
	TeamRoom create(TeamTrainRoomContext teamTrainRoomContext, String userId);

	/**
	 * 更新实例
	 *
	 * @param teamTrainRoomContext 团队训练实例数据
	 * @param teamRoom             目标团队实例
	 */
	void updateTeamRoom(TeamTrainRoomContext teamTrainRoomContext, TeamRoom teamRoom);

	/**
	 * 列表查询团队训练
	 *
	 * @param listQuery 分页查询体
	 * @return 团队训练实例分页数据
	 */
	IPage<TeamRoomData> list(ListQuery listQuery);

	IPage<TeamRoomData> list(ListQuery listQuery, boolean isOut);

	/**
	 * 修改团队训练状态
	 *
	 * @param roomId 团队训练实例id
	 * @return 团队训练实例状态
	 */
	default Integer changeTrainingStatus(String roomId) {
		return changeTrainingStatus(roomId, null);
	}

	/**
	 * 按目标状态开始或结束训练；未指定目标状态时兼容旧版切换接口。
	 */
	Integer changeTrainingStatus(String roomId, Integer targetStatus);

	/**
	 * 获取团队训练状态
	 *
	 * @param roomId 团队训练实例id
	 * @return 团队训练实例状态
	 */
	Integer getTrainingStatus(String roomId);

	/**
	 * 通过businessInstanceId获取学员id
	 *
	 * @param roomId 团队训练实例id
	 * @return 学员列表
	 */
	List<UserRole> getUserList(String roomId);

	/**
	 * 教员获取时间线
	 *
	 * @param roomId 团队训练实例id
	 * @return 教员时间线数据
	 */
	TimeLineData getTimeLine(String roomId);

	/**
	 * 检查是否有教员权限
	 *
	 * @param roomId 团队训练实例id
	 * @param userId 用户id
	 */
	void checkTeacherPermission(String roomId, String userId);

	/**
	 * 检查团队训练是否是已启动状态
	 *
	 * @param roomId 团队训练实例id
	 */
	void checkRoomOpening(String roomId);

	/**
	 * 学员获取时间线
	 *
	 * @param roomId 团队训练实例id
	 * @return 学员时间线数据
	 */
	TimeLineData getStudentsTimeLine(String roomId);

	/**
	 * 获取由当地场景id
	 *
	 * @param localSceneId 当地场景id
	 * @return {@code TeamRoom }
	 */
	TeamRoom getByLocalSceneId(String localSceneId);

	/**
	 * 根据id获取团队训练实例
	 *
	 * @param roomId 团队训练实例id
	 * @return 团队训练实例
	 */
	TeamRoom getById(String roomId);

	/**
	 * 检查是否有学员权限
	 *
	 * @param roomId 团队训练实例id
	 * @param userId 用户id
	 */
	void checkStudentPermission(String roomId, String userId);

	/**
	 * 获取学员角色
	 *
	 * @param roomId 房间id
	 * @return {@code List<CrRole>}
	 */
	List<CrRole> getStudentsRoles(String roomId);

	/**
	 * 获取评估列表
	 *
	 * @param req 请求体
	 * @return {@code List<EvaluationListRsp>}
	 */
	List<EvaluationListRsp> getEvaluationList(EvaluationListReq req);

	/**
	 * 获取推荐训练时长
	 *
	 * @param roomId 房间id
	 * @return {@code Integer}
	 */
	Integer getDuration(String roomId);


	/**
	 * 获取聊天框用户列表
	 *
	 * @param myRole        当前用户角色
	 * @param roomId        房间id
	 * @param currentUserId 当前用户id
	 * @return 聊天面板信息
	 */
	DashboardInfo getDashboardInfo(CrRole myRole, String roomId, String currentUserId);

	/**
	 * 检查房间权限
	 *
	 * @param resourceId 资源id
	 * @param userId     用户id
	 * @return {@code CrRole }
	 */
	CrRole checkRoomPermission(String resourceId, String userId);

	/**
	 * 获取聊天面板用户列表
	 *
	 * @param roleId 角色id
	 * @param roomId 红蓝对抗实例id
	 * @return 聊天面板用户列表
	 */
	List<DashboardUser> getMembersInfo(String roleId, String roomId);

	/**
	 * 获取或异常
	 *
	 * @param roomId 房间id
	 * @return {@code TeamRoom}
	 */
	TeamRoom getOrExceptionById(String roomId);

	/**
	 * 获取时间轴
	 *
	 * @param roomId 房间id
	 * @param userId 用户id
	 * @return {@code TimeLineData}
	 */
	TimeLineData getTimeLine(String roomId, String userId);

	/**
	 * 房间列表
	 *
	 * @param listQuery 列表查询
	 * @return {@code ListRsp<TeamRoomRsp>}
	 */
	ListRsp<TeamRoomRsp> listRoom(ListQuery listQuery);
	ListRsp<TeamRoomRsp> listRoom(ListQuery listQuery, boolean isOut);
}
