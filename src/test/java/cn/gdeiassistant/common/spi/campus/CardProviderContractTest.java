package cn.gdeiassistant.common.spi.campus;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Supply a logged-in fixture with stable card info and transactions on the requested date. */
public abstract class CardProviderContractTest {

    protected abstract CardProvider provider();

    protected abstract String sessionId();

    protected abstract String expectedSchoolId();

    protected static final LocalDate QUERY_DATE = LocalDate.of(2024, 2, 29);

    @Test
    void identifiesOneSchool() {
        assertThat(provider().schoolId()).isNotBlank().isEqualTo(expectedSchoolId());
    }

    @Test
    void cardInfoIncludesIdentityBalancesAndStatus() throws Exception {
        var info = provider().fetchCardInfo(sessionId());
        assertThat(info.getName()).isNotBlank();
        assertThat(info.getNumber()).isNotBlank();
        assertThat(info.getCardNumber()).isNotBlank();
        assertThat(info.getCardBalance()).isNotBlank();
        assertThat(info.getCardInterimBalance()).isNotBlank();
        assertThat(info.getCardLostState()).isNotBlank();
        assertThat(info.getCardFreezeState()).isNotBlank();
    }

    @Test
    void datedTransactionsIncludeTheSameCardInfoAndCompleteRows() throws Exception {
        CardProvider provider = provider();
        var result = provider.fetchTransactions(sessionId(), QUERY_DATE.getYear(),
                QUERY_DATE.getMonthValue(), QUERY_DATE.getDayOfMonth());
        assertThat(result.cardInfo()).usingRecursiveComparison().isEqualTo(provider.fetchCardInfo(sessionId()));
        assertThat(result.cardList()).isNotEmpty().allSatisfy(card -> {
            assertThat(card.getTradeTime()).isNotBlank();
            assertThat(card.getMerchantName()).isNotBlank();
            assertThat(card.getTradeName()).isNotBlank();
            assertThat(card.getTradePrice()).isNotBlank();
            assertThat(card.getAccountBalance()).isNotBlank();
        });
    }
}
