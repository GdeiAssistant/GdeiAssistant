package cn.gdeiassistant.core.admin.pojo.entity;

import cn.gdeiassistant.common.pojo.entity.Entity;

import java.io.Serializable;
import java.util.Date;

public class ContentReportEntity implements Serializable, Entity {

    private Long id;
    private String module;
    private String targetId;
    private String reporterUsername;
    private String reason;
    private String detail;
    private Integer status;
    private String handlerUsername;
    private String actionTaken;
    private String targetSummary;
    private Boolean targetExists;
    private Date createdAt;
    private Date handledAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getModule() { return module; }
    public void setModule(String module) { this.module = module; }
    public String getTargetId() { return targetId; }
    public void setTargetId(String targetId) { this.targetId = targetId; }
    public String getReporterUsername() { return reporterUsername; }
    public void setReporterUsername(String reporterUsername) { this.reporterUsername = reporterUsername; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public String getHandlerUsername() { return handlerUsername; }
    public void setHandlerUsername(String handlerUsername) { this.handlerUsername = handlerUsername; }
    public String getActionTaken() { return actionTaken; }
    public void setActionTaken(String actionTaken) { this.actionTaken = actionTaken; }
    public String getTargetSummary() { return targetSummary; }
    public void setTargetSummary(String targetSummary) { this.targetSummary = targetSummary; }
    public Boolean getTargetExists() { return targetExists; }
    public void setTargetExists(Boolean targetExists) { this.targetExists = targetExists; }
    public Date getCreatedAt() { return createdAt; }
    public void setCreatedAt(Date createdAt) { this.createdAt = createdAt; }
    public Date getHandledAt() { return handledAt; }
    public void setHandledAt(Date handledAt) { this.handledAt = handledAt; }
}
