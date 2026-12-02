package cn.gdeiassistant.core.social.pojo.dto;

import java.io.Serializable;

public class SocialUserDTO implements Serializable {
    private String id;
    private String nickname;
    private String avatarUrl;
    private String introduction;
    private Integer faculty;
    private String major;
    private Integer enrollment;
    private String location;
    private String hometown;
    private Integer age;
    private int followingCount;
    private int followerCount;
    private int friendCount;
    private String relationship;
    private boolean blockedByMe;
    private boolean canMessage;
    private String messagePermissionReason;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getIntroduction() { return introduction; }
    public void setIntroduction(String introduction) { this.introduction = introduction; }
    public Integer getFaculty() { return faculty; }
    public void setFaculty(Integer faculty) { this.faculty = faculty; }
    public String getMajor() { return major; }
    public void setMajor(String major) { this.major = major; }
    public Integer getEnrollment() { return enrollment; }
    public void setEnrollment(Integer enrollment) { this.enrollment = enrollment; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getHometown() { return hometown; }
    public void setHometown(String hometown) { this.hometown = hometown; }
    public Integer getAge() { return age; }
    public void setAge(Integer age) { this.age = age; }
    public int getFollowingCount() { return followingCount; }
    public void setFollowingCount(int followingCount) { this.followingCount = followingCount; }
    public int getFollowerCount() { return followerCount; }
    public void setFollowerCount(int followerCount) { this.followerCount = followerCount; }
    public int getFriendCount() { return friendCount; }
    public void setFriendCount(int friendCount) { this.friendCount = friendCount; }
    public String getRelationship() { return relationship; }
    public void setRelationship(String relationship) { this.relationship = relationship; }
    public boolean isBlockedByMe() { return blockedByMe; }
    public void setBlockedByMe(boolean blockedByMe) { this.blockedByMe = blockedByMe; }
    public boolean isCanMessage() { return canMessage; }
    public void setCanMessage(boolean canMessage) { this.canMessage = canMessage; }
    public String getMessagePermissionReason() { return messagePermissionReason; }
    public void setMessagePermissionReason(String messagePermissionReason) { this.messagePermissionReason = messagePermissionReason; }
}
