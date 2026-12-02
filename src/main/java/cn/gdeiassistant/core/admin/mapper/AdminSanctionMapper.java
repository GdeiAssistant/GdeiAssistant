package cn.gdeiassistant.core.admin.mapper;

import cn.gdeiassistant.core.admin.pojo.entity.UserSanctionEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface AdminSanctionMapper {

    @Insert("insert into user_sanction (username, sanction_type, reason, operator_username, expires_at, active, created_at) " +
            "values (#{username}, #{sanctionType}, #{reason}, #{operatorUsername}, #{expiresAt}, 1, now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertSanction(UserSanctionEntity entity);

    @Select("<script>" +
            "select id, username, sanction_type, reason, operator_username, expires_at, active, created_at, lifted_at " +
            "from user_sanction " +
            "<where>" +
            "<if test='username != null and username != \"\"'> and username = #{username}</if>" +
            "<if test='activeOnly != null and activeOnly'> and active = 1</if>" +
            "</where>" +
            " order by created_at desc, id desc limit #{start}, #{size}" +
            "</script>")
    @Results(id = "UserSanctionResult", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "username", column = "username"),
            @Result(property = "sanctionType", column = "sanction_type"),
            @Result(property = "reason", column = "reason"),
            @Result(property = "operatorUsername", column = "operator_username"),
            @Result(property = "expiresAt", column = "expires_at"),
            @Result(property = "active", column = "active"),
            @Result(property = "createdAt", column = "created_at"),
            @Result(property = "liftedAt", column = "lifted_at")
    })
    List<UserSanctionEntity> selectSanctions(@Param("username") String username,
                                             @Param("activeOnly") Boolean activeOnly,
                                             @Param("start") int start,
                                             @Param("size") int size);

    @Update("update user_sanction set active = 0, lifted_at = now() where username = #{username} and active = 1")
    int liftActiveSanctions(@Param("username") String username);

    @Select("select count(id) from user_sanction " +
            "where username = #{username} and active = 1 and sanction_type = 'MUTE' " +
            "and (expires_at is null or expires_at > now())")
    int countActiveMute(@Param("username") String username);
}
