package com.cyberpeace.cr.teamtrain.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.cr.teamtrain.dao.mapper.XdDemoDataMapper;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataConfigService;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataPresetService;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import com.cyberpeace.cr.teamtrain.service.context.XdDemoDataSchedule;
import com.cyberpeace.integratation.service.RemoteOrganizationService;
import com.cyberpeace.integratation.service.RemoteUserService;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class XdDemoDataPresetTest {
    private static final String LI_PRESET = "preset-2026-cloud";
    private static final String SHEN_PRESET = "preset-2026-new-network";
    private static final List<String> EXPECTED_STUDENTS = Arrays.asList("student-a", "student-child");
    private XdDemoDataMapper mapper;
    private XdDemoDataConfigService configService;
    private XdDemoDataPresetService presets;
    private RemoteOrganizationService organizations;
    private RemoteUserService users;
    private TransactionTemplate transaction;
    private JdbcTemplate jdbc;
    private String migrationDirectory;

    @BeforeEach
    void setUp() throws Exception {
        prepareDatabase("bc");
    }

    private void prepareDatabase(String dialect) throws Exception {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:preset-" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        jdbc = new JdbcTemplate(ds);
        migrationDirectory = "../../template/src/main/resources/static/sql/" + dialect + "/";
        new ResourceDatabasePopulator(
                new FileSystemResource(migrationDirectory + "V5.6.0.20261109.1__demo_data.sql"),
                new FileSystemResource(migrationDirectory + "V5.6.0.20261110.1__annual_demo_data.sql"),
                new FileSystemResource(migrationDirectory + "V5.6.0.20261202.1__demo_data_config.sql")).execute(ds);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(ds));
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addMapper(XdDemoDataMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfiguration(configuration);
        factory.setMapperLocations(new ClassPathResource("mapper/cr/XdDemoDataMapper.xml"));
        mapper = new SqlSessionTemplate(factory.getObject()).getMapper(XdDemoDataMapper.class);

        organizations = mock(RemoteOrganizationService.class);
        Map<String, String> orgNames = new HashMap<>();
        orgNames.put("school", "研究生院");
        orgNames.put("grade25", "25届研究生");
        orgNames.put("grade26", "26届研究生");
        orgNames.put("grade26-child", "一班");
        when(organizations.getAllOrgNames()).thenReturn(orgNames);

        users = mock(RemoteUserService.class);
        UserInfo student = user("student-a", "student-a", "grade26");
        UserInfo child = user("student-child", "student-child", "another-primary-org");
        UserInfo oldGrade = user("old-student", "old-student", "grade25");
        UserInfo staff = user("staff", "staff", "grade26");
        UserInfo li = user("teacher-li", "liuwenyan", "staff-org");
        UserInfo shen = user("teacher-shen", "shenjuan", "staff-org");
        Map<String, UserInfo> userMap = Arrays.asList(student, child, oldGrade, staff, li, shen).stream()
                .collect(Collectors.toMap(UserInfo::getUserId, user -> user));
        when(users.getUserIdsByRoleName("学员")).thenReturn(Arrays.asList("student-a", "student-child", "old-student"));
        when(users.getUserIdsByRoleName("教员")).thenReturn(Arrays.asList("teacher-li", "teacher-shen"));
        when(users.ListByOrgId("grade26", true)).thenReturn(Arrays.asList(student, child, student, staff));
        when(users.getIdUserInfoMap(anyList())).thenAnswer(call -> {
            List<String> ids = call.getArgument(0);
            return ids.stream().distinct().filter(userMap::containsKey)
                    .collect(Collectors.toMap(id -> id, userMap::get));
        });
        configService = new XdDemoDataConfigService();
        ReflectionTestUtils.setField(configService, "demoDataMapper", mapper);
        ReflectionTestUtils.setField(configService, "remoteUserService", users);
        ReflectionTestUtils.setField(configService, "timeZone", "Asia/Shanghai");
        presets = newPresetService();
    }

    private void migratePresets() {
        new ResourceDatabasePopulator(new FileSystemResource(
                migrationDirectory + "V5.6.0.20261202.2__demo_data_presets.sql")).execute(jdbc.getDataSource());
    }

    private XdDemoDataPresetService newPresetService() {
        XdDemoDataPresetService service = new XdDemoDataPresetService();
        ReflectionTestUtils.setField(service, "demoDataMapper", mapper);
        ReflectionTestUtils.setField(service, "remoteOrganizationService", organizations);
        ReflectionTestUtils.setField(service, "remoteUserService", users);
        ReflectionTestUtils.setField(service, "transactionTemplate", transaction);
        return service;
    }

    @Test
    void presetsUseLegacyWindowsTeachersAndFull2026StudentOrganizationByDefault() {
        migratePresets();
        presets.initializePresets();
        assertEquals(2, configService.list().size());
        assertEquals(2, mapper.selectEnabledConfigs().size());
        assertPreset(configService.get(LI_PRESET), "teacher-li", "2026-10", "2026-12", Arrays.asList(1, 2, 3, 4, 5));
        assertPreset(configService.get(SHEN_PRESET), "teacher-shen", "2026-04", "2026-06", Arrays.asList(6, 7));
        assertTrue(mapper.selectPendingPresets().isEmpty());
        verify(users).ListByOrgId("grade26", true);
        assertEquals(0, jdbc.queryForObject("select count(*) from cr_demo_data_room", Integer.class));
    }

    @Test
    void migrationPreservesCustomConfigurationAndPresetEditsAndDeletesArePermanent() {
        XdDemoDataConfig custom = new XdDemoDataConfig();
        custom.setName("原有配置");
        custom.setEnabled(false);
        custom.getRules().setTeacherId("teacher-li");
        custom.getRules().setStudentIds(Collections.singletonList("old-student"));
        custom.getRules().setExperimentTypes(Collections.singletonList(1));
        custom.getRules().setMonthWindows(Collections.singletonList(new XdDemoDataConfig.MonthWindow("2025-01", "2025-01")));
        custom = configService.create(custom);
        migratePresets();
        presets.initializePresets();
        assertEquals(3, configService.list().size());
        assertEquals(custom, configService.get(custom.getId()));

        XdDemoDataConfig li = configService.get(LI_PRESET);
        li.setName("教员修改后的配置");
        li = configService.update(LI_PRESET, li);
        li = configService.updateEnabled(LI_PRESET, false, li.getRevision());
        XdDemoDataConfig shen = configService.get(SHEN_PRESET);
        configService.delete(SHEN_PRESET, shen.getRevision());
        clearInvocations(organizations, users);
        presets.initializePresets();
        assertEquals(2, configService.list().size());
        assertEquals(li, configService.get(LI_PRESET));
        assertNull(mapper.selectConfig(SHEN_PRESET));
        verifyNoInteractions(organizations, users);
    }

    @Test
    void missingOrAmbiguousOrganizationDoesNotFallBackToAllStudents() {
        migratePresets();
        when(organizations.getAllOrgNames()).thenReturn(Collections.singletonMap("grade25", "25届研究生"));
        presets.initializePresets();
        assertTrue(configService.list().isEmpty());
        Map<String, String> ambiguous = new HashMap<>();
        ambiguous.put("grade26", "26届研究生");
        ambiguous.put("another-grade26", "2026届研究生");
        when(organizations.getAllOrgNames()).thenReturn(ambiguous);
        presets.initializePresets();
        assertEquals(2, mapper.selectPendingPresets().size());
        verify(users, never()).ListByOrgId(anyString(), anyBoolean());
        when(organizations.getAllOrgNames()).thenReturn(Collections.singletonMap("grade26", "2026 研究生"));
        presets.initializePresets();
        assertEquals(2, configService.list().size());
    }

    @Test
    void missingTeacherOrStudentsAreRetriedWithoutChangingInitializedRule() {
        migratePresets();
        when(users.ListByOrgId("grade26", true)).thenReturn(Collections.emptyList());
        presets.initializePresets();
        assertTrue(configService.list().isEmpty());
        when(users.ListByOrgId("grade26", true)).thenReturn(Arrays.asList(
                user("student-a", "student-a", "grade26"),
                user("student-child", "student-child", "grade26-child")));
        when(users.getUserIdsByRoleName("教员")).thenReturn(Collections.singletonList("teacher-li"));
        presets.initializePresets();
        assertEquals(1, configService.list().size());
        assertEquals(Collections.singletonList(SHEN_PRESET), mapper.selectPendingPresets());
        XdDemoDataConfig li = configService.get(LI_PRESET);
        li = configService.updateEnabled(LI_PRESET, false, li.getRevision());
        when(users.getUserIdsByRoleName("教员")).thenReturn(Arrays.asList("teacher-li", "teacher-shen"));
        presets.initializePresets();
        assertEquals(li, configService.get(LI_PRESET));
        assertTrue(configService.get(SHEN_PRESET).getEnabled());
        assertTrue(mapper.selectPendingPresets().isEmpty());
    }

    @Test
    void simultaneousInitializersCreateEachPresetOnce() throws Exception {
        migratePresets();
        XdDemoDataPresetService secondInstance = newPresetService();
        CyclicBarrier bothPending = new CyclicBarrier(2);
        when(organizations.getAllOrgNames()).thenAnswer(call -> {
            bothPending.await(5, TimeUnit.SECONDS);
            return Collections.singletonMap("grade26", "26届研究生");
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(presets::initializePresets);
            Future<?> second = executor.submit(secondInstance::initializePresets);
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertEquals(2, configService.list().size());
        assertTrue(mapper.selectPendingPresets().isEmpty());
    }

    @Test
    void damengSchemaCanInitializeBothPresets() throws Exception {
        prepareDatabase("bc_dm");
        migratePresets();
        presets.initializePresets();
        assertEquals(2, configService.list().size());
        assertEquals(2, mapper.selectEnabledConfigs().size());
        assertTrue(mapper.selectPendingPresets().isEmpty());
    }

    private void assertPreset(XdDemoDataConfig config, String teacher, String start, String end, List<Integer> types) {
        assertTrue(config.getEnabled());
        assertEquals(1, config.getRevision());
        assertEquals(0, config.getGeneratedRooms());
        XdDemoDataConfig.Rules rules = config.getRules();
        assertEquals(teacher, rules.getTeacherId());
        assertEquals(EXPECTED_STUDENTS, rules.getStudentIds());
        assertEquals(types, rules.getExperimentTypes());
        assertEquals(Collections.singletonList(new XdDemoDataConfig.MonthWindow(start, end)), rules.getMonthWindows());
        assertEquals(Arrays.asList(1, 2, 3, 4, 5), rules.getWeekdays());
        assertEquals(Arrays.asList(new XdDemoDataConfig.TimeWindow("08:00", "11:30"),
                new XdDemoDataConfig.TimeWindow("14:40", "17:40")), rules.getTimeWindows());
        List<LocalDate> dates = new XdDemoDataSchedule(rules).eligibleDates();
        assertTrue(dates.stream().allMatch(date -> date.getYear() == 2026 && date.getDayOfWeek().getValue() <= 5));
    }

    private UserInfo user(String id, String username, String orgId) {
        UserInfo user = new UserInfo();
        user.setUserId(id);
        user.setUserName(username);
        user.setOrganizationId(orgId);
        return user;
    }
}
