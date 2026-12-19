package cn.gdeiassistant.core.graduateexam.service;

import cn.gdeiassistant.common.spi.SessionCertificateProvider;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.enums.recognition.CheckCodeTypeEnum;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.ErrorQueryConditionException;
import cn.gdeiassistant.common.exception.recognitionexception.RecognitionException;
import cn.gdeiassistant.common.pojo.entity.Postgraduate;
import cn.gdeiassistant.core.imagerecognition.service.ImageRecognitionService;
import cn.gdeiassistant.common.tools.utils.ImageEncodeUtils;
import cn.gdeiassistant.integration.chsi.ChsiClient;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class GraduateExamService {

    private final ImageRecognitionService imageRecognitionService;

    private final ChsiClient chsiClient;

    private final SessionCertificateProvider userCertificateService;

    public GraduateExamService(ImageRecognitionService imageRecognitionService, ChsiClient chsiClient,
            SessionCertificateProvider userCertificateService) {
        this.userCertificateService = userCertificateService;
        this.imageRecognitionService = imageRecognitionService;
        this.chsiClient = chsiClient;
    }

    private final Logger logger = LoggerFactory.getLogger(GraduateExamService.class);

    /**
     * 查询考研初试成绩
     */
    public Postgraduate queryPostgraduateScore(String sessionId, String name, String examNumber, String idNumber) throws NetWorkTimeoutException, ServerErrorException, ErrorQueryConditionException, RecognitionException {
        LegacyCampus.checkSession(userCertificateService, sessionId);
        try {
            Document document = chsiClient.fetchPostgraduateCjcxPage();
            Element cjcxForm = document.getElementsByAttributeValue("name", "cjcxForm").first();
            String checkcode = null;
            if (cjcxForm.getElementById("checkcode") != null) {
                String imageURL = "https://yz.chsi.com.cn" + cjcxForm.select("td[align='left']").get(5)
                        .select("img").first().attr("src");
                byte[] imageBytes = chsiClient.fetchPostgraduateCaptchaImage(imageURL);
                String base64 = ImageEncodeUtils.convertToBase64(new ByteArrayInputStream(imageBytes));
                checkcode = imageRecognitionService.checkCodeRecognize(base64, CheckCodeTypeEnum.NUMBER, 4);
            }
            document = chsiClient.submitPostgraduateQuery(name, examNumber, idNumber, checkcode);
            Element ch_alert_message = document.getElementsByClass("ch-alert-message").first();
            if (ch_alert_message != null) {
                throw new ErrorQueryConditionException(Messages.get("graduateexam.conditionInvalid"));
            }
            Element container_clearfix = document.getElementsByClass("container clearfix").first();
            Element zx_no_answer = container_clearfix.getElementsByClass("zx-no-answer").first();
            if (zx_no_answer != null) {
                return null;
            }
            Elements data = container_clearfix.getElementsByClass("cjxx-info").select("tr");
            Postgraduate postgraduate = new Postgraduate();
            postgraduate.setName(data.get(0).select("td").get(1).text());
            postgraduate.setSignUpNumber(data.get(1).select("td").get(1).text());
            postgraduate.setExamNumber(data.get(2).select("td").get(1).text());
            postgraduate.setTotalScore(data.get(4).select("td").get(1).text());
            postgraduate.setFirstScore(data.get(5).select("td").get(1).text().replace(" ", ""));
            postgraduate.setSecondScore(data.get(6).select("td").get(1).text().replace(" ", ""));
            postgraduate.setThirdScore(data.get(7).select("td").get(1).text().replace(" ", ""));
            postgraduate.setFourthScore(data.get(8).select("td").get(1).text().replace(" ", ""));
            return postgraduate;
        } catch (IOException e) {
            logger.error("查询考研成绩异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (ErrorQueryConditionException e) {
            logger.error("查询考研成绩异常：", e);
            throw new ErrorQueryConditionException(Messages.get("graduateexam.conditionInvalid"));
        } catch (RecognitionException e) {
            logger.error("查询考研成绩验证码识别异常：", e);
            throw new RecognitionException(Messages.get("graduateexam.recognitionUnavailable"));
        } catch (Exception e) {
            logger.error("查询考研成绩异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        }
    }
}
