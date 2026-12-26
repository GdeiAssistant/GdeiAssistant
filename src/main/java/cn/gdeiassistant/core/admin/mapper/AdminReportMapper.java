package cn.gdeiassistant.core.admin.mapper;

import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface AdminReportMapper {

    @Insert("insert into content_report (module, target_id, reporter_username, reason, detail, status, created_at) " +
            "values (#{module}, #{targetId}, #{reporterUsername}, #{reason}, #{detail}, 0, now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertReport(ContentReportEntity entity);

    @Select("<script>" +
            "select id, module, target_id, reporter_username, reason, detail, status, handler_username, action_taken, created_at, handled_at " +
            "from content_report " +
            "<where>" +
            "<if test='status != null'> and status = #{status}</if>" +
            "</where>" +
            " order by created_at desc, id desc limit #{start}, #{size}" +
            "</script>")
    @Results(id = "ContentReportResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "module", column = "module"),
            @Result(property = "targetId", column = "target_id"),
            @Result(property = "reporterUsername", column = "reporter_username"),
            @Result(property = "reason", column = "reason"),
            @Result(property = "detail", column = "detail"),
            @Result(property = "status", column = "status"),
            @Result(property = "handlerUsername", column = "handler_username"),
            @Result(property = "actionTaken", column = "action_taken"),
            @Result(property = "createdAt", column = "created_at"),
            @Result(property = "handledAt", column = "handled_at")
    })
    List<ContentReportEntity> selectReportPage(@Param("status") Integer status,
                                               @Param("start") int start,
                                               @Param("size") int size);

    @Select("select count(id) from content_report where status = #{status}")
    int countByStatus(@Param("status") int status);

    @Select("select count(id) from content_report where module = #{module} and target_id = #{targetId} " +
            "and reporter_username = #{reporterUsername} and status = 0")
    int countPendingByReporter(@Param("module") String module,
                               @Param("targetId") String targetId,
                               @Param("reporterUsername") String reporterUsername);

    @Update("update content_report set status = #{status}, handler_username = #{handlerUsername}, " +
            "action_taken = #{actionTaken}, handled_at = now() where id = #{id}")
    int updateReportStatus(@Param("id") long id,
                           @Param("status") int status,
                           @Param("handlerUsername") String handlerUsername,
                           @Param("actionTaken") String actionTaken);
}
