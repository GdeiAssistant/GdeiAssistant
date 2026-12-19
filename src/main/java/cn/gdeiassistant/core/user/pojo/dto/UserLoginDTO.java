package cn.gdeiassistant.core.user.pojo.dto;

import cn.gdeiassistant.common.validgroup.user.UserLoginValidGroup;
import org.apache.ibatis.type.Alias;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.Serializable;

/**
 * 登录接口入参 DTO（主库 App 使用，别名固定为 UserLoginDTO 供 MyBatis 多数据源下唯一）。
 */
@Alias("UserLoginDTO")
public class UserLoginDTO implements Serializable {

    @NotBlank(message = "用户名不能为空", groups = {UserLoginValidGroup.class})
    @Size(min = 1, max = 20, message = "用户名长度超过限制", groups = {UserLoginValidGroup.class})
    private String username;

    private String schoolId;

    @NotBlank(message = "密码不能为空", groups = {UserLoginValidGroup.class})
    @Size(min = 1, max = 35, message = "密码长度超过限制", groups = {UserLoginValidGroup.class})
    private String password;

    private Boolean campusCredentialConsent;

    private String consentScene;

    private String policyDate;

    private String effectiveDate;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getSchoolId() { return schoolId; }
    public void setSchoolId(String schoolId) { this.schoolId = schoolId; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Boolean getCampusCredentialConsent() { return campusCredentialConsent; }
    public void setCampusCredentialConsent(Boolean campusCredentialConsent) { this.campusCredentialConsent = campusCredentialConsent; }
    public String getConsentScene() { return consentScene; }
    public void setConsentScene(String consentScene) { this.consentScene = consentScene; }
    public String getPolicyDate() { return policyDate; }
    public void setPolicyDate(String policyDate) { this.policyDate = policyDate; }
    public String getEffectiveDate() { return effectiveDate; }
    public void setEffectiveDate(String effectiveDate) { this.effectiveDate = effectiveDate; }
}
