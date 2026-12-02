package cn.gdeiassistant.core.feedback.pojo.entity;

import cn.gdeiassistant.common.pojo.entity.Entity;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户反馈表 feedback 持久化实体。
 */
public class FeedbackEntity implements Serializable, Entity {

    private Integer id;
    private String username;
    private String content;
    private String contact;
    private String type;
    private String status;
    private String handlerUsername;
    private String replyContent;
    private Date repliedAt;
    private Date createTime;
    private Date updatedAt;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getHandlerUsername() { return handlerUsername; }
    public void setHandlerUsername(String handlerUsername) { this.handlerUsername = handlerUsername; }
    public String getReplyContent() { return replyContent; }
    public void setReplyContent(String replyContent) { this.replyContent = replyContent; }
    public Date getRepliedAt() { return repliedAt; }
    public void setRepliedAt(Date repliedAt) { this.repliedAt = repliedAt; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date updatedAt) { this.updatedAt = updatedAt; }
}
