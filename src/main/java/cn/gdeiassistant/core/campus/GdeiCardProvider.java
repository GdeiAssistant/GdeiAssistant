package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.entity.Card;
import cn.gdeiassistant.common.pojo.entity.CardInfo;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.cardquery.pojo.CardQuery;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.card.CardClient;
import cn.gdeiassistant.integration.httpclient.HttpClientSession;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import org.apache.http.client.CookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

@Component
public class GdeiCardProvider implements CardProvider {

    private final Logger logger = LoggerFactory.getLogger(GdeiCardProvider.class);
    private final HttpClientUtils httpClientUtils;
    private final UserCertificateService userCertificateService;
    private final CardClient cardClient;

    public GdeiCardProvider(HttpClientUtils httpClientUtils, UserCertificateService userCertificateService,
                            CardClient cardClient) {
        this.httpClientUtils = httpClientUtils;
        this.userCertificateService = userCertificateService;
        this.cardClient = cardClient;
    }

    @Override
    public String schoolId() {
        return SchoolId.GDEI;
    }

    @Override
    public CardInfo fetchCardInfo(String sessionId) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException {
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
            Document document = cardClient.fetchCardBasicInfoDocument(sessionId);
            return parseCardInfoFromDocument(document);
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("cardquery.passwordIncorrect"));
        } catch (ServerErrorException e) {
            logger.error("查询饭卡基本信息异常：", e);
            throw new ServerErrorException(Messages.get("charge.paymentSystemError"));
        } catch (IOException e) {
            logger.error("查询饭卡基本信息异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (Exception e) {
            logger.error("查询饭卡基本信息异常", e);
            throw new ServerErrorException(Messages.get("charge.paymentSystemError"));
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭饭卡基本信息查询 HttpClient 失败", e);
                }
            }
        }
    }

    @Override
    public Transactions fetchTransactions(String sessionId, int year, int month, int day) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException {
        CardQuery cardQuery = new CardQuery();
        cardQuery.setYear(year);
        cardQuery.setMonth(month);
        cardQuery.setDate(day);
        LegacyCampus.checkSession(userCertificateService, sessionId);
        UserCertificateEntity userCertificate = userCertificateService.getUserSessionCertificate(sessionId);
        CloseableHttpClient httpClient = null;
        CookieStore cookieStore = null;
        try {
            HttpClientSession httpClientSession = httpClientUtils.getHttpClient(sessionId, true, 15);
            httpClient = httpClientSession.getCloseableHttpClient();
            cookieStore = httpClientSession.getCookieStore();
            cardClient.establishCardSession(httpClient, userCertificate.getUser().getUsername(),
                    userCertificate.getUser().getPassword(), true);
            httpClientUtils.syncHttpClientCookieStore(sessionId, cookieStore);
            CardInfo cardInfo = parseCardInfoFromDocument(cardClient.fetchCardBasicInfoDocument(sessionId));
            List<Card> cardList = queryCardListViaClient(sessionId, cardQuery);
            return new Transactions(cardInfo, cardList);
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("cardquery.passwordIncorrect"));
        } catch (IOException e) {
            logger.error("查询消费流水异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (Exception e) {
            logger.error("查询消费流水异常：", e);
            throw new ServerErrorException(Messages.get("charge.paymentSystemError"));
        } finally {
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭消费流水查询 HttpClient 失败", e);
                }
            }
        }
    }

    private static CardInfo parseCardInfoFromDocument(Document document) {
        String name = document.getElementsByClass("Jbinfo").first().select("em").first().text();
        String number = document.getElementsByClass("Jbinfo").first().select("em").get(1).text();
        String cardNumber = document.getElementsByClass("Jbinfo").get(1).select("em").get(0).text().replace(" ", "");
        String cardBalance = document.getElementsByClass("Jbinfo").get(1).select("em").get(1).text();
        String cardInterimBalance = document.getElementsByClass("Jbinfo").get(2).select("em").text();
        String cardLostState = document.getElementsByClass("careful").get(0).select("em").get(0).text().replace(" ", "");
        String cardFreezeState = document.getElementsByClass("careful").get(0).select("em").get(1).text();
        CardInfo cardInfo = new CardInfo();
        cardInfo.setName(name);
        cardInfo.setNumber(number);
        cardInfo.setCardNumber(cardNumber);
        cardInfo.setCardBalance(cardBalance);
        cardInfo.setCardInterimBalance(cardInterimBalance);
        cardInfo.setCardLostState(cardLostState);
        cardInfo.setCardFreezeState(cardFreezeState);
        return cardInfo;
    }

    private List<Card> queryCardListViaClient(String sessionId, CardQuery cardQuery) throws IOException, ServerErrorException {
        Calendar currentTime = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        boolean isToday = false;
        if (currentTime.get(Calendar.YEAR) == cardQuery.getYear()) {
            if (currentTime.get(Calendar.MONTH) == cardQuery.getMonth() - 1) {
                if (currentTime.get(Calendar.DAY_OF_MONTH) == cardQuery.getDate()) {
                    isToday = true;
                }
            }
        }
        if (isToday) {
            Document document = cardClient.fetchCardTrjnListDocument(sessionId, 0, 1);
            List<Card> cardList = new ArrayList<>();
            Element table = document.getElementsByClass("table_show").get(0);
            Elements trs = table.select("tr");
            if (trs.get(1).select("td").text().equals("当前查询条件内没有流水记录")) {
                return cardList;
            }
            String[] strings = trs.get(1).select("td").text().split(" ");
            int listsCount = Integer.valueOf(strings[2].substring(6));
            int pagesCount = listsCount % 10 != 0 ? listsCount / 10 + 1 : listsCount / 10;
            for (int i = 1; i <= pagesCount; i++) {
                Document pageDoc = i == 1 ? document : cardClient.fetchCardTrjnListDocument(sessionId, 0, i);
                table = pageDoc.getElementsByClass("table_show").get(0);
                trs = table.select("tr");
                for (int j = 2; j < trs.size(); j++) {
                    String tradeTime = trs.get(j).select("td").get(0).text();
                    String merchantName = trs.get(j).select("td").get(1).text();
                    String tradeName = trs.get(j).select("td").get(3).text();
                    String tradePrice = trs.get(j).select("td").get(4).text();
                    String accountBalance = trs.get(j).select("td").get(5).text();
                    Card card = new Card();
                    card.setTradeTime(tradeTime);
                    card.setMerchantName(merchantName);
                    card.setTradeName(tradeName);
                    card.setTradePrice(tradePrice);
                    card.setAccountBalance(accountBalance);
                    cardList.add(card);
                }
            }
            return cardList;
        } else {
            Document document = cardClient.fetchCardTrjnListByDateDocument(sessionId, cardQuery.getYear(), cardQuery.getMonth(), cardQuery.getDate(), 1);
            List<Card> cardList = new ArrayList<>();
            Element table = document.getElementsByClass("table_show").get(0);
            Elements trs = table.select("tr");
            if (trs.get(1).select("td").text().equals("当前查询条件内没有流水记录")) {
                return cardList;
            }
            String[] strings = trs.get(1).select("td").text().split(" ");
            int listsCount = Integer.valueOf(strings[4].substring(6));
            int pagesCount = listsCount % 10 != 0 ? listsCount / 10 + 1 : listsCount / 10;
            for (int i = 1; i <= pagesCount; i++) {
                Document pageDoc = i == 1 ? document : cardClient.fetchCardTrjnListByDateDocument(sessionId, cardQuery.getYear(), cardQuery.getMonth(), cardQuery.getDate(), i);
                table = pageDoc.getElementsByClass("table_show").get(0);
                trs = table.select("tr");
                for (int j = 2; j < trs.size(); j++) {
                    String tradeTime = trs.get(j).select("td").get(0).text();
                    String merchantName = trs.get(j).select("td").get(1).text();
                    String tradeName = trs.get(j).select("td").get(3).text();
                    String tradePrice = trs.get(j).select("td").get(4).text();
                    String accountBalance = trs.get(j).select("td").get(5).text();
                    Card card = new Card();
                    card.setTradeTime(tradeTime);
                    card.setMerchantName(merchantName);
                    card.setTradeName(tradeName);
                    card.setTradePrice(tradePrice);
                    card.setAccountBalance(accountBalance);
                    cardList.add(card);
                }
            }
            return cardList;
        }
    }
}
