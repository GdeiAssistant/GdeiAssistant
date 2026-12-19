package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.SessionCertificateProvider;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import org.springframework.beans.factory.annotation.Value;

import cn.gdeiassistant.common.enums.recognition.CheckCodeTypeEnum;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.recognitionexception.RecognitionException;
import cn.gdeiassistant.integration.httpclient.HttpClientSession;
import cn.gdeiassistant.core.imagerecognition.service.ImageRecognitionService;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.common.tools.utils.ImageEncodeUtils;
import org.apache.http.HttpResponse;
import org.apache.http.client.CookieStore;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class TeacherLoginService {

    private final String eduBaseUrl;

    private final HttpClientUtils httpClientUtils;

    private final ImageRecognitionService imageRecognitionService;

    private final SessionCertificateProvider userCertificateService;

    public TeacherLoginService(@Value("${campus.upstream.edu-base-url:http://jwgl.gdei.edu.cn}") String eduBaseUrl, HttpClientUtils httpClientUtils, ImageRecognitionService imageRecognitionService,
            SessionCertificateProvider userCertificateService) {
        this.userCertificateService = userCertificateService;
        this.eduBaseUrl = eduBaseUrl;
        this.httpClientUtils = httpClientUtils;
        this.imageRecognitionService = imageRecognitionService;
    }

    private final Logger logger = LoggerFactory.getLogger(TeacherLoginService.class);

    /**
     * 教师用户登录
     *
     * @param sessionId
     * @param username
     * @param password
     * @return
     */
    public void teacherLogin(String sessionId, String username, String password) throws NetWorkTimeoutException, ServerErrorException, PasswordIncorrectException, RecognitionException {
        LegacyCampus.checkSession(userCertificateService, sessionId);
        CloseableHttpClient httpClient = null;
        CookieStore cookieStore = null;
        try {
            HttpClientSession httpClientSession = httpClientUtils.getHttpClient(sessionId, false, 15);
            httpClient = httpClientSession.getCloseableHttpClient();
            cookieStore = httpClientSession.getCookieStore();
            HttpGet httpGet = new HttpGet(eduBaseUrl + "/");
            HttpResponse httpResponse = httpClient.execute(httpGet);
            Document document = Jsoup.parse(EntityUtils.toString(httpResponse.getEntity()));
            if (httpResponse.getStatusLine().getStatusCode() == 200 && document.title().equals("欢迎使用正方教务管理系统！请登录")) {
                //获取验证码图片
                httpGet = new HttpGet(eduBaseUrl + "/CheckCode.aspx");
                httpResponse = httpClient.execute(httpGet);
                if (httpResponse.getStatusLine().getStatusCode() == 200) {
                    InputStream checkCodeImage = httpResponse.getEntity().getContent();
                    String checkCode = imageRecognitionService.checkCodeRecognize(ImageEncodeUtils.convertToBase64(checkCodeImage)
                            , CheckCodeTypeEnum.ENGLISH_WITH_NUMBER, 4);
                    HttpPost httpPost = new HttpPost(eduBaseUrl + "/default2.aspx");
                    List<BasicNameValuePair> basicNameValuePairList = new ArrayList<>();
                    basicNameValuePairList.add(new BasicNameValuePair("__VIEWSTATE", document
                            .getElementsByAttributeValue("name", "__VIEWSTATE").val()));
                    basicNameValuePairList.add(new BasicNameValuePair("txtUserName", username));
                    basicNameValuePairList.add(new BasicNameValuePair("txtSecretCode", checkCode));
                    basicNameValuePairList.add(new BasicNameValuePair("Textbox1", ""));
                    basicNameValuePairList.add(new BasicNameValuePair("TextBox2", password));
                    basicNameValuePairList.add(new BasicNameValuePair("RadioButtonList1", "教师"));
                    basicNameValuePairList.add(new BasicNameValuePair("Button1", ""));
                    basicNameValuePairList.add(new BasicNameValuePair("lbLanguage", ""));
                    basicNameValuePairList.add(new BasicNameValuePair("hidPdrs", ""));
                    basicNameValuePairList.add(new BasicNameValuePair("hidsc", ""));
                    httpPost.setEntity(new UrlEncodedFormEntity(basicNameValuePairList, StandardCharsets.UTF_8));
                    httpResponse = httpClient.execute(httpPost);
                    document = Jsoup.parse(EntityUtils.toString(httpResponse.getEntity()));
                    if (httpResponse.getStatusLine().getStatusCode() == 302) {
                        httpGet = new HttpGet(eduBaseUrl + "/js_main.aspx?xh=" + username);
                        httpResponse = httpClient.execute(httpGet);
                        document = Jsoup.parse(EntityUtils.toString(httpResponse.getEntity()));
                        if (httpResponse.getStatusLine().getStatusCode() == 200 && document.title().equals("正方教务管理系统")) {
                            return;
                        }
                        throw new ServerErrorException(Messages.get("userlogin.teacherHomeFailed"));
                    } else if (httpResponse.getStatusLine().getStatusCode() == 200 && document.title().equals("欢迎使用正方教务管理系统！请登录")) {
                        throw new PasswordIncorrectException(Messages.get("userlogin.credentialsIncorrect"));
                    } else {
                        throw new ServerErrorException(Messages.get("userlogin.loginSystemError"));
                    }
                }
                throw new ServerErrorException(Messages.get("userlogin.captchaImageFailed"));
            }
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        } catch (IOException e) {
            logger.error("教师登录异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (RecognitionException e) {
            logger.error("教师登录验证码识别异常：", e);
            throw new RecognitionException(Messages.get("graduateexam.recognitionUnavailable"));
        } catch (ServerErrorException e) {
            logger.error("教师登录异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("userlogin.passwordIncorrect"));
        } catch (Exception e) {
            logger.error("教师登录异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭教师登录 HttpClient 失败", e);
                }
            }
            if (cookieStore != null) {
                httpClientUtils.syncHttpClientCookieStore(sessionId, cookieStore);
            }
        }
    }
}
