package cn.gdeiassistant.core.admin.pojo.entity;

import cn.gdeiassistant.common.pojo.entity.Entity;

import java.io.Serializable;
import java.util.Date;

public class UserSanctionEntity implements Serializable, Entity {

    private Long id;
    private String username;
    private String sanctionType;
    private String reason;
    private String operatorUsername;
    private Date expiresAt;
    private Boolean active;
    private Date createdAt;
    private Date liftedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getSanctionType() { return sanctionType; }
    public void setSanctionType(String sanctionType) { this.sanctionType = sanctionType; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getOperatorUsername() { return operatorUsername; }
    public void setOperatorUsername(String operatorUsername) { this.operatorUsername = operatorUsername; }
    public Date getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Date expiresAt) { this.expiresAt = expiresAt; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getLiftedAt() { return liftedAt; }
    public void setLiftedAt(Date liftedAt) { this.liftedAt = liftedAt; }
}
