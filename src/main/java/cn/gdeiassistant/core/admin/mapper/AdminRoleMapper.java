package cn.gdeiassistant.core.admin.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface AdminRoleMapper {

    @Select("select role_code from user_role where username = #{username}")
    List<String> selectRoleCodesByUsername(@Param("username") String username);

    @Select("select count(*) from user_role where role_code = 'SUPER_ADMIN'")
    int countSuperAdmins();

    @Select("select count(*) from user_role where username = #{username} and role_code = #{roleCode}")
    int countRoleGrant(@Param("username") String username, @Param("roleCode") String roleCode);

    @Insert("insert ignore into user_role (username, role_code, granted_by, created_at) " +
            "values (#{username}, #{roleCode}, #{grantedBy}, now())")
    void insertUserRole(@Param("username") String username,
                        @Param("roleCode") String roleCode,
                        @Param("grantedBy") String grantedBy);

    @Delete("delete from user_role where username = #{username} and role_code = #{roleCode}")
    void deleteUserRole(@Param("username") String username, @Param("roleCode") String roleCode);

    @Delete("delete from user_role where username = #{username}")
    void deleteAllRolesByUsername(@Param("username") String username);
}
