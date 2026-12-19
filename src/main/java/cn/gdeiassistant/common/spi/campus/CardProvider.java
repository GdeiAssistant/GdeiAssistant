package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.pojo.entity.Card;
import cn.gdeiassistant.common.pojo.entity.CardInfo;

import java.util.List;

/** Read-only campus card data for a logged-in session at one school. */
public interface CardProvider {

    String schoolId();

    CardInfo fetchCardInfo(String sessionId) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException;

    /** Month is one-based. The school handles date validation and returns all pages. */
    Transactions fetchTransactions(String sessionId, int year, int month, int day) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException;

    /** Card info and transactions from the same query. */
    record Transactions(CardInfo cardInfo, List<Card> cardList) { }
}
