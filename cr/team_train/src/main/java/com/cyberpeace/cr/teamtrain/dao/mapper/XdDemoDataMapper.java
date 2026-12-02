package com.cyberpeace.cr.teamtrain.dao.mapper;

import com.cyberpeace.cr.teamtrain.dao.entity.TeamTemplateData;
import com.cyberpeace.cr.teamtrain.dao.entity.CourseLessonUserRelation;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoCompletedTask;
import com.cyberpeace.cr.teamtrain.dao.entity.XdDemoDataConfigRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;

@Mapper
@Repository
public interface XdDemoDataMapper {

    List<TeamTemplateData> selectTemplates();

    List<XdDemoCompletedTask> selectCompletedTasks(@Param("templateId") String templateId, @Param("type") int type,
                                     @Param("teacherId") String teacherId, @Param("start") Date start,
                                     @Param("end") Date end);

    List<XdDemoDataConfigRecord> selectConfigs();

    List<XdDemoDataConfigRecord> selectEnabledConfigs();

    XdDemoDataConfigRecord selectConfig(@Param("id") String id);

    XdDemoDataConfigRecord lockConfig(@Param("id") String id);

    void insertConfig(XdDemoDataConfigRecord record);

    int updateConfig(XdDemoDataConfigRecord record);

    int updateConfigEnabled(@Param("id") String id, @Param("enabled") boolean enabled,
                            @Param("revision") int revision);

    int deleteConfig(@Param("id") String id, @Param("revision") int revision);

    List<String> selectPendingPresets();

    Integer lockPreset(@Param("id") String id);

    int completePreset(@Param("id") String id);

    String lockTemplate(@Param("templateId") String templateId);

    List<CourseLessonUserRelation> selectCourseRelations(@Param("templateId") String templateId);

    void insertRun(@Param("businessDate") LocalDate businessDate);

    int lockRun(@Param("businessDate") LocalDate businessDate);

    void completeRun(@Param("businessDate") LocalDate businessDate);

    void insertRoom(@Param("roomId") String roomId, @Param("sourceRoomId") String sourceRoomId,
                    @Param("businessDate") LocalDate businessDate, @Param("topoDigest") String topoDigest,
                    @Param("configId") String configId);
}
