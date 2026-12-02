package cn.gdeiassistant.core.logdata.mapper;

import cn.gdeiassistant.common.pojo.entity.ChargeLog;
import cn.gdeiassistant.core.logdata.pojo.entity.AdminAuditLogEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.type.JdbcType;

import java.util.Date;
import java.util.List;

public interface LogDataMapper {

    @Select("select amount,time from charge_log where username=#{username}")
    @Results(id = "ChargeLog", value = {
            @Result(property = "amount", column = "amount"),
            @Result(property = "time", column = "time", javaType = Date.class, jdbcType = JdbcType.TIMESTAMP)
    })
    List<ChargeLog> selectChargeLogList(String username);

    @Insert("insert into admin_audit_log (operator_username, action, target_module, target_id, reason, ip_address, created_at) " +
            "values (#{operatorUsername}, #{action}, #{targetModule}, #{targetId}, #{reason}, #{ipAddress}, now())")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insertAdminAuditLog(AdminAuditLogEntity entity);

    @Select("select id, operator_username, action, target_module, target_id, reason, ip_address, created_at " +
            "from admin_audit_log order by created_at desc, id desc limit #{start}, #{size}")
    @Results(id = "AdminAuditLog", value = {
            @Result(property = "id", column = "id"),
            @Result(property = "operatorUsername", column = "operator_username"),
            @Result(property = "action", column = "action"),
            @Result(property = "targetModule", column = "target_module"),
            @Result(property = "targetId", column = "target_id"),
            @Result(property = "reason", column = "reason"),
            @Result(property = "ipAddress", column = "ip_address"),
            @Result(property = "createdAt", column = "created_at", javaType = Date.class, jdbcType = JdbcType.TIMESTAMP)
    })
    List<AdminAuditLogEntity> selectAdminAuditLogPage(@Param("start") int start, @Param("size") int size);
}
