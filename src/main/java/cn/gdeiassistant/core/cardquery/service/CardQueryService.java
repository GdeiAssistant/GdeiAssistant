package cn.gdeiassistant.core.cardquery.service;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.enums.recognition.CheckCodeTypeEnum;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.recognitionexception.RecognitionException;
import cn.gdeiassistant.core.cardquery.pojo.CardQuery;
import cn.gdeiassistant.core.cardquery.pojo.CardQueryResult;
import cn.gdeiassistant.common.pojo.entity.CardInfo;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.CardProviderRegistry;
import cn.gdeiassistant.integration.card.CardClient;
import cn.gdeiassistant.integration.httpclient.HttpClientSession;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.imagerecognition.service.ImageRecognitionService;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.common.tools.utils.ImageEncodeUtils;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.apache.http.client.CookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class CardQueryService {

    private final HttpClientUtils httpClientUtils;

    private final Logger logger = LoggerFactory.getLogger(CardQueryService.class);

    private final ImageRecognitionService imageRecognitionService;

    private final UserCertificateService userCertificateService;

    private final CardClient cardClient;

    private final CardProviderRegistry providers;

    @Autowired
    public CardQueryService(HttpClientUtils httpClientUtils, ImageRecognitionService imageRecognitionService,
                            UserCertificateService userCertificateService, CardClient cardClient,
                            CardProviderRegistry providers) {
        this.httpClientUtils = httpClientUtils;
        this.imageRecognitionService = imageRecognitionService;
        this.userCertificateService = userCertificateService;
        this.cardClient = cardClient;
        this.providers = providers;
    }

    /**
     * 查询饭卡基本信息
     */
    public CardInfo cardInfoQuery(String sessionId) throws Exception {
        return providerForSession(sessionId).fetchCardInfo(sessionId);
    }

    /**
     * 查询消费流水
     */
    public CardQueryResult cardQuery(String sessionId, CardQuery cardQuery) throws Exception {
        CardProvider.Transactions transactions = providerForSession(sessionId).fetchTransactions(
                sessionId, cardQuery.getYear(), cardQuery.getMonth(), cardQuery.getDate());
        CardQueryResult result = new CardQueryResult();
        result.setCardQuery(cardQuery);
        result.setCardInfo(transactions.cardInfo());
        result.setCardList(transactions.cardList());
        return result;
    }

    private CardProvider providerForSession(String sessionId) {
        User user = LegacyCampus.loginCertificate(userCertificateService, sessionId);
        return providers.forUser(user == null ? null : user.getUsername());
    }

    /**
     * 校园卡挂失
     */
    public void cardLost(String sessionId, String cardPassword) throws Exception {
        LegacyCampus.checkSession(userCertificateService, sessionId);
        UserCertificateEntity userCertificate = userCertificateService.getUserSessionCertificate(sessionId);
        CloseableHttpClient httpClient = null;
        CookieStore cookieStore = null;
        try {
            HttpClientSession httpClientSession = httpClientUtils.getHttpClient(sessionId, true, 15);
            httpClient = httpClientSession.getCloseableHttpClient();
            cookieStore = httpClientSession.getCookieStore();
            cardClient.establishCardSession(httpClient, userCertificate.getUser().getUsername()
                    , userCertificate.getUser().getPassword(), true);
            httpClientUtils.syncHttpClientCookieStore(sessionId, cookieStore);
            submitCardLostViaClient(sessionId, cardPassword);
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("cardquery.passwordIncorrect"));
        } catch (RecognitionException e) {
            logger.error("校园卡挂失图像识别异常：", e);
            throw new RecognitionException(Messages.get("graduateexam.recognitionUnavailable"));
        } catch (IOException e) {
            logger.error("校园卡挂失异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (Exception e) {
            logger.error("校园卡挂失异常：", e);
            throw new ServerErrorException(Messages.get("charge.paymentSystemError"));
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭校园卡挂失 HttpClient 失败", e);
                }
            }
        }
    }

    private void submitCardLostViaClient(String sessionId, String cardPassword) throws ServerErrorException, RecognitionException, IOException, PasswordIncorrectException {
        Document document = cardClient.fetchLossCardPageDocument(sessionId);
        int i = 1;
        int j = 1;
        while (i <= 3) {
            byte[] keyPadBytes = cardClient.fetchKeyPadImage(sessionId);
            String safeKeyBoard = imageRecognitionService.characterNumberRecognize(ImageEncodeUtils.convertToBase64(new ByteArrayInputStream(keyPadBytes)));
            if (safeKeyBoard.length() != 10 || !safeKeyBoard.matches("^[0-9]*$")) {
                i++;
                continue;
            }
            while (j <= 3) {
                String checkcodePath = document.getElementById("imgCheckCode").attr("src");
                byte[] checkcodeBytes = cardClient.fetchCheckcodeImage(sessionId, checkcodePath);
                String checkCode = imageRecognitionService.checkCodeRecognize(ImageEncodeUtils.convertToBase64(new ByteArrayInputStream(checkcodeBytes), ImageEncodeUtils.ImageFormTypeEnum.PNG), CheckCodeTypeEnum.NUMBER, 4);
                if (checkCode.length() != 4 || !checkCode.matches("^[0-9]*$")) {
                    j++;
                    continue;
                }
                Map<Integer, Integer> safeKeyBoardMap = new HashMap<>();
                for (int m = 0; m < 10; m++) {
                    safeKeyBoardMap.put(Integer.valueOf(String.valueOf(safeKeyBoard.charAt(m))), m);
                }
                StringBuilder builder = new StringBuilder();
                for (int n = 0; n < cardPassword.length(); n++) {
                    builder.append(safeKeyBoardMap.get(Integer.valueOf(String.valueOf(cardPassword.charAt(n)))));
                }
                String password = builder.reverse().toString();
                String jsonStr = cardClient.submitSetCardLost(sessionId, password, checkCode);
                JSONObject jsonObject = JSON.parseObject(jsonStr);
                if (jsonObject.containsKey("ret") && jsonObject.containsKey("msg")) {
                    if (jsonObject.getBoolean("ret")) {
                        return;
                    }
                    String message = jsonObject.getString("msg");
                    if ("验证码不正确".equals(message)) {
                        throw new RecognitionException(Messages.get("cardquery.captchaOcrFailed"));
                    } else if ("查询密码错误".equals(message)) {
                        throw new PasswordIncorrectException(Messages.get("cardquery.cardPasswordIncorrect"));
                    }
                    throw new ServerErrorException(Messages.get("cardquery.paymentPlatformError"));
                }
                throw new ServerErrorException(Messages.get("cardquery.paymentPlatformError"));
            }
            throw new RecognitionException(Messages.get("cardquery.captchaOcrFailed"));
        }
        throw new RecognitionException(Messages.get("cardquery.secureKeyboardOcrFailed"));
    }
}
