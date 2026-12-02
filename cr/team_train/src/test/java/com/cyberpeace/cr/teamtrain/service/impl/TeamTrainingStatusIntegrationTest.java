package com.cyberpeace.cr.teamtrain.service.impl;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.cyberpeace.common.entity.CrRole;
import com.cyberpeace.common.exception.BusinessException;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.common.model.user.UserInfoContext;
import com.cyberpeace.common.util.ConfigUtil;
import com.cyberpeace.cr.crbase.controller.req.ListQuery;
import com.cyberpeace.cr.crbase.dao.entity.TrainRecord;
import com.cyberpeace.cr.crbase.dao.mapper.TrainRecordMapper;
import com.cyberpeace.cr.crbase.service.CrRoleService;
import com.cyberpeace.cr.crbase.service.CrSceneService;
import com.cyberpeace.cr.crbase.service.CrTaskService;
import com.cyberpeace.cr.crbase.service.impl.TrainRecordServiceImpl;
import com.cyberpeace.cr.teamtrain.controller.req.TeamTrainingStatusReq;
import com.cyberpeace.cr.teamtrain.dao.entity.TeamRoom;
import com.cyberpeace.cr.teamtrain.dao.mapper.TeamRoomMapper;
import com.cyberpeace.cr.teamtrain.dao.mapper.TeamTemplateMapper;
import com.cyberpeace.cr.teamtrain.dao.mapper.TrainQueueMapper;
import com.cyberpeace.cr.teamtrain.service.TeamCommonDeviceService;
import com.cyberpeace.cr.teamtrain.service.context.TeamTrainRoomContext;
import com.cyberpeace.cs.dao.entity.LocalScene;
import com.cyberpeace.cs.service.LocalSceneService;
import com.cyberpeace.integratation.service.RemoteSceneService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategy;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 使用实际的训练 Service、MyBatis Mapper 和事务验证状态独立写入。
 * 场景服务由 mock 返回测试数据，不启动真实场景。
 */
class TeamTrainingStatusIntegrationTest {
    private static final String ROOM_ID = "room";
    private TeamRoomServiceImpl rooms;
    private TeamSceneServiceImpl scenes;
    private TeamRoomMapper roomMapper;
    private TrainRecordServiceImpl records;
    private TeamTemplateMapper templates;
    private LocalSceneService localScenes;
    private CrTaskService taskService;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(ConfigUtil.class, "ctxPropertiesMap", Collections.emptyMap());
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        jdbc = new JdbcTemplate(dataSource);
        createTable(TeamRoom.class);
        createTable(TrainRecord.class);
        jdbc.execute("create table cr_team_template (resource_id varchar(64), duration_time int, business_template_id varchar(64))");
        jdbc.execute("create table local_scene (business_instance_id varchar(64), start_time timestamp, destroy_time timestamp, scene_status int)");
        jdbc.execute("create table cr_demo_data_room (room_id varchar(64), topo_digest varchar(16000))");

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addMapper(TeamRoomMapper.class);
        configuration.addMapper(TrainRecordMapper.class);
        MybatisPlusInterceptor pagination = new MybatisPlusInterceptor();
        pagination.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        configuration.addInterceptor(pagination);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        factory.setMapperLocations(new ClassPathResource("mapper/cr/TeamRoomMapper.xml"),
                new ClassPathResource("mapper/cr/TrainRecordMapper.xml"));
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        roomMapper = session.getMapper(TeamRoomMapper.class);
        TrainRecordMapper recordMapper = session.getMapper(TrainRecordMapper.class);
        TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));

        records = new TrainRecordServiceImpl();
        ReflectionTestUtils.setField(records, "baseMapper", recordMapper);
        ReflectionTestUtils.setField(records, "trainRecordMapper", recordMapper);
        rooms = new TeamRoomServiceImpl();
        templates = mock(TeamTemplateMapper.class);
        taskService = mock(CrTaskService.class);
        CrRoleService roles = mock(CrRoleService.class);
        CrRole teacherRole = new CrRole();
        teacherRole.setRoleGroup(1);
        when(roles.getCrRoleByRoomIdAndUserId(ROOM_ID, "teacher")).thenReturn(teacherRole);
        ReflectionTestUtils.setField(rooms, "baseMapper", roomMapper);
        ReflectionTestUtils.setField(rooms, "teamRoomMapper", roomMapper);
        ReflectionTestUtils.setField(rooms, "teamTemplateMapper", templates);
        ReflectionTestUtils.setField(rooms, "trainRecordService", records);
        ReflectionTestUtils.setField(rooms, "crTaskService", taskService);
        ReflectionTestUtils.setField(rooms, "crRoleService", roles);
        ReflectionTestUtils.setField(rooms, "transactionTemplate", transaction);

        scenes = new TeamSceneServiceImpl();
        localScenes = mock(LocalSceneService.class);
        RemoteSceneService remoteScenes = mock(RemoteSceneService.class);
        when(remoteScenes.getSceneEntityDeviceIds(anyString())).thenReturn(Collections.emptyList());
        when(localScenes.startScene(any(LocalScene.class))).thenReturn("mp-scene");
        when(localScenes.save(any(LocalScene.class))).thenReturn(true);
        ReflectionTestUtils.setField(scenes, "teamRoomService", rooms);
        ReflectionTestUtils.setField(scenes, "localSceneService", localScenes);
        ReflectionTestUtils.setField(scenes, "remoteSceneService", remoteScenes);
        ReflectionTestUtils.setField(scenes, "transactionTemplate", transaction);
        ReflectionTestUtils.setField(scenes, "trainRecordService", records);
        ReflectionTestUtils.setField(scenes, "crRoleService", roles);
        ReflectionTestUtils.setField(scenes, "trainQueueMapper", mock(TrainQueueMapper.class));
        ReflectionTestUtils.setField(scenes, "teamCommonDeviceService", mock(TeamCommonDeviceService.class));
        ReflectionTestUtils.setField(scenes, "crSceneService", mock(CrSceneService.class));

        UserInfo teacher = new UserInfo();
        teacher.setUserId("teacher");
        UserInfoContext.setUserContext(teacher);
        TeamRoom room = new TeamRoom();
        room.setResourceId(ROOM_ID);
        room.setName("综合演训");
        room.setXdType(15);
        room.setTrainingStatus(0);
        room.setTeamTemplateId("template");
        room.setCopyedTopoId("topo");
        room.setCreateUserId("teacher");
        room.setEnableRecording(false);
        room.setLocalSceneId("");
        roomMapper.insert(room);
    }

    @AfterEach
    void clearUser() {
        UserInfoContext.removeUserContext();
    }

    @Test
    void trainingStatusRequestSupportsSnakeCaseAndLegacyClients() throws Exception {
        ObjectMapper json = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategy.SNAKE_CASE);
        TeamTrainingStatusReq request = json.readValue(
                "{\"resource_id\":\"room\",\"training_status\":1}", TeamTrainingStatusReq.class);
        assertEquals(ROOM_ID, request.getResourceId());
        assertEquals(1, request.getTrainingStatus());
        assertNull(json.readValue("{\"resource_id\":\"room\"}", TeamTrainingStatusReq.class).getTrainingStatus());
    }

    @Test
    void sceneStartReturningAfterTrainingStartCannotRestoreUnopenedStatus() {
        when(localScenes.startScene(any(LocalScene.class))).thenAnswer(call -> {
            assertEquals(0, rooms.getTrainingStatus(ROOM_ID));
            assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
            assertEquals(1, rooms.getTrainingStatus(ROOM_ID));
            return "mp-scene";
        });
        scenes.startScene(ROOM_ID, "teacher");

        assertEquals(1, rooms.getTrainingStatus(ROOM_ID));
        assertFalse(roomMapper.selectById(ROOM_ID).getLocalSceneId().isEmpty());
        assertEquals(1, recordCount());
        ListQuery query = new ListQuery();
        query.setXdType(15);
        assertEquals(1, roomMapper.listTeamRoom(new Page<>(1, 10), query)
                .getRecords().get(0).getTrainingStatus());
        verify(taskService).pushStatusWs(ROOM_ID, 1);
    }

    @Test
    void trainingStartReturningAfterSceneAssociationCannotEraseSceneId() {
        when(templates.selectById("template")).thenAnswer(call -> {
            scenes.startScene(ROOM_ID, "teacher");
            return null;
        });
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(1, rooms.getTrainingStatus(ROOM_ID));
        assertFalse(roomMapper.selectById(ROOM_ID).getLocalSceneId().isEmpty());
    }

    @Test
    void delayedCleanupAndRoomEditPreserveNewStatusAndAssociation() {
        scenes.startScene(ROOM_ID, "teacher");
        TeamRoom staleRoom = roomMapper.selectById(ROOM_ID);
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(2, rooms.changeTrainingStatus(ROOM_ID, 2));
        roomMapper.update(null, new LambdaUpdateWrapper<TeamRoom>()
                .eq(TeamRoom::getResourceId, ROOM_ID)
                .set(TeamRoom::getLocalSceneId, "new-scene")
                .set(TeamRoom::getReplaySceneId, "new-replay")
                .set(TeamRoom::getSceneIdRecord, "[\"new-replay\"]"));
        scenes.clearLocal(staleRoom);
        TeamTrainRoomContext edit = new TeamTrainRoomContext();
        edit.setDescription("updated");
        rooms.updateTeamRoom(edit, staleRoom);

        TeamRoom current = roomMapper.selectById(ROOM_ID);
        assertEquals(2, current.getTrainingStatus());
        assertEquals("new-scene", current.getLocalSceneId());
        assertEquals("new-replay", current.getReplaySceneId());
        assertEquals(Collections.singletonList("new-replay"), current.getSceneIds());
        assertEquals("updated", current.getDescription());
        scenes.clearLocal(current);
        assertEquals("", roomMapper.selectById(ROOM_ID).getLocalSceneId());
        assertEquals(2, rooms.getTrainingStatus(ROOM_ID));
    }

    @Test
    void closingSceneDuringTrainingEndKeepsEndedStateAndReplayHistory() {
        rooms.changeTrainingStatus(ROOM_ID, 1);
        LocalScene localScene = new LocalScene();
        localScene.setMpSceneId("mp-scene");
        localScene.setCreateTime(new Date(System.currentTimeMillis() - 1000));
        when(localScenes.save(any(LocalScene.class))).thenAnswer(call -> {
            localScene.setResourceId(((LocalScene) call.getArgument(0)).getResourceId());
            return true;
        });
        scenes.startScene(ROOM_ID, "teacher");
        when(localScenes.getById(localScene.getResourceId())).thenReturn(localScene);
        when(localScenes.stopScene(localScene)).thenAnswer(call -> {
            rooms.changeTrainingStatus(ROOM_ID, 2);
            // 模拟场景删除回调先清理了场景关联。
            scenes.clearLocal(roomMapper.selectById(ROOM_ID));
            return true;
        });
        assertTrue(scenes.stopScene(ROOM_ID));
        TeamRoom current = roomMapper.selectById(ROOM_ID);
        assertEquals(2, current.getTrainingStatus());
        assertEquals("", current.getLocalSceneId());
        assertEquals("mp-scene", current.getReplaySceneId());
        assertEquals(Collections.singletonList("mp-scene"), current.getSceneIds());
        assertNotNull(records.getByRoomId(ROOM_ID).getEndTime());
    }

    @Test
    void explicitStartAndEndAreIdempotentAndCannotSkipOrReverseStates() {
        assertThrows(BusinessException.class, () -> rooms.changeTrainingStatus(ROOM_ID, 2));
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(1, recordCount());
        assertEquals(2, rooms.changeTrainingStatus(ROOM_ID, 2));
        Date endTime = records.getByRoomId(ROOM_ID).getEndTime();
        assertEquals(2, rooms.changeTrainingStatus(ROOM_ID, 2));
        assertEquals(endTime, records.getByRoomId(ROOM_ID).getEndTime());
        assertThrows(BusinessException.class, () -> rooms.changeTrainingStatus(ROOM_ID, 1));
        verify(taskService, times(1)).pushStatusWs(ROOM_ID, 1);
        verify(taskService, times(1)).pushStatusWs(ROOM_ID, 2);
    }

    @Test
    void concurrentStartsCreateExactlyOneTrainingRecord() throws Exception {
        CyclicBarrier bothReadUnopened = new CyclicBarrier(2);
        when(templates.selectById("template")).thenAnswer(call -> {
            bothReadUnopened.await(5, TimeUnit.SECONDS);
            return null;
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> rooms.changeTrainingStatus(ROOM_ID, 1));
            Future<Integer> second = executor.submit(() -> rooms.changeTrainingStatus(ROOM_ID, 1));
            assertEquals(1, first.get(10, TimeUnit.SECONDS));
            assertEquals(1, second.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, recordCount());
        verify(taskService, times(1)).pushStatusWs(ROOM_ID, 1);
    }

    @Test
    void retryOfPreviouslyOverwrittenStartKeepsOriginalRecord() {
        records.saveRecord("综合演训", "template", ROOM_ID, "teacher", 3);
        Date originalStart = records.getByRoomId(ROOM_ID).getStartTime();
        assertEquals(0, rooms.getTrainingStatus(ROOM_ID));
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(1, recordCount());
        assertEquals(originalStart, records.getByRoomId(ROOM_ID).getStartTime());
    }

    @Test
    void historicalEndedRecordCannotBeReopenedAndRollsBackStatus() {
        records.saveRecord("综合演训", "template", ROOM_ID, "teacher", 3);
        records.updateEndTimeByRoomId(ROOM_ID, new Date());
        assertThrows(BusinessException.class, () -> rooms.changeTrainingStatus(ROOM_ID, 1));
        assertEquals(0, rooms.getTrainingStatus(ROOM_ID));
        assertEquals(1, recordCount());
        verifyNoInteractions(taskService);
    }

    @Test
    void legacyToggleWorksEvenWhenNotificationFails() {
        doThrow(new IllegalStateException("test notification failure")).when(taskService)
                .pushStatusWs(ROOM_ID, 1);
        assertEquals(1, rooms.changeTrainingStatus(ROOM_ID));
        assertEquals(1, rooms.getTrainingStatus(ROOM_ID));
        assertEquals(2, rooms.changeTrainingStatus(ROOM_ID));
        assertThrows(BusinessException.class, () -> rooms.changeTrainingStatus(ROOM_ID));
        assertEquals(1, recordCount());
    }

    private int recordCount() {
        return jdbc.queryForObject("select count(*) from cr_train_record where room_id = ?", Integer.class, ROOM_ID);
    }

    private void createTable(Class<?> type) {
        List<String> columns = new ArrayList<>();
        for (Class<?> current = type; current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                TableField annotation = field.getAnnotation(TableField.class);
                if (annotation != null && !annotation.exist()) continue;
                String name = field.getName().replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
                String sqlType = field.getType() == String.class ? "varchar(16000)"
                        : Date.class.isAssignableFrom(field.getType()) ? "timestamp"
                        : field.getType() == Boolean.class ? "boolean" : "int";
                columns.add("`" + name + "` " + sqlType + (name.equals("id") ? " auto_increment primary key" : ""));
            }
        }
        jdbc.execute("create table " + type.getAnnotation(TableName.class).value()
                + " (" + String.join(",", columns) + ")");
    }
}
