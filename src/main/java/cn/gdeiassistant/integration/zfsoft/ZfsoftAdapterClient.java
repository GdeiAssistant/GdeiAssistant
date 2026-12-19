package cn.gdeiassistant.integration.zfsoft;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

public interface ZfsoftAdapterClient {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record School(String host, int port, boolean ssl, @JsonProperty("captcha_type") String captchaType,
                  @JsonProperty("login_url_path") String loginUrlPath) { }

    /** Return only the confirmed student number. Adapter cookies never leave the transport. */
    String login(School school, String username, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException;
}
