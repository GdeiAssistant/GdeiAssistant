package cn.gdeiassistant.core.feedback.mapper;

import cn.gdeiassistant.core.feedback.pojo.entity.FeedbackEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 用户反馈表 persistence。
 */
public interface FeedbackMapper {

    @Insert("insert into feedback (username, content, contact, type, status, create_time) " +
            "values (#{username}, #{content}, #{contact}, #{type}, 'PENDING', now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertFeedback(FeedbackEntity entity);

    @Select("select id, username, content, contact, type, status, handler_username, reply_content, replied_at, create_time, updated_at " +
            "from feedback where id = #{id}")
    @Results(id = "FeedbackResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "username", column = "username"),
            @Result(property = "content", column = "content"),
            @Result(property = "contact", column = "contact"),
            @Result(property = "type", column = "type"),
            @Result(property = "status", column = "status"),
            @Result(property = "handlerUsername", column = "handler_username"),
            @Result(property = "replyContent", column = "reply_content"),
            @Result(property = "repliedAt", column = "replied_at"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "updatedAt", column = "updated_at")
    })
    FeedbackEntity selectFeedbackById(@Param("id") int id);

    @Select("select id, username, content, contact, type, status, handler_username, reply_content, replied_at, create_time, updated_at " +
            "from feedback where username = #{username} order by create_time desc, id desc limit #{start}, #{size}")
    @ResultMap("FeedbackResult")
    List<FeedbackEntity> selectMyFeedbackPage(@Param("username") String username,
                                              @Param("start") int start,
                                              @Param("size") int size);

    @Select("<script>" +
            "select id, username, content, contact, type, status, handler_username, reply_content, replied_at, create_time, updated_at " +
            "from feedback " +
            "<where>" +
            "<if test='status != null and status != \"\"'> and status = #{status}</if>" +
            "</where>" +
            " order by create_time desc, id desc limit #{start}, #{size}" +
            "</script>")
    @ResultMap("FeedbackResult")
    List<FeedbackEntity> selectFeedbackAdminPage(@Param("status") String status,
                                                 @Param("start") int start,
                                                 @Param("size") int size);

    @Select("select count(id) from feedback where status = #{status}")
    int countFeedbackByStatus(@Param("status") String status);

    @Update("update feedback set status = #{status}, handler_username = #{handlerUsername}, " +
            "reply_content = #{replyContent}, replied_at = now(), updated_at = now() where id = #{id}")
    int replyFeedback(@Param("id") int id,
                      @Param("status") String status,
                      @Param("handlerUsername") String handlerUsername,
                      @Param("replyContent") String replyContent);

    @Update("update feedback set username = #{newUsername}, contact = null where username = #{oldUsername}")
    int anonymizeByUsername(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);
}
