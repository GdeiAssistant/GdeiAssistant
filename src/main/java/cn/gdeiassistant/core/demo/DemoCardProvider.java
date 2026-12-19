package cn.gdeiassistant.core.demo;

import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.entity.CardInfo;
import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.LocalDate;

@Component
public class DemoCardProvider implements CardProvider {

    @Override
    public String schoolId() {
        return SchoolId.DEMO;
    }

    @Override
    public CardInfo fetchCardInfo(String sessionId) {
        return DemoCampusData.cardInfo();
    }

    @Override
    public Transactions fetchTransactions(String sessionId, int year, int month, int day) {
        LocalDate date;
        try {
            date = LocalDate.of(year, month, day);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(Messages.get("request.invalid"), e);
        }
        return new Transactions(DemoCampusData.cardInfo(), DemoCampusData.cardTransactions(date));
    }
}
