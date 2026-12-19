package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.CardProviderContractTest;
import cn.gdeiassistant.core.demo.DemoCardProvider;
import org.junit.jupiter.api.Test;

import java.time.DateTimeException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DemoCardProviderTest extends CardProviderContractTest {

    @Override
    protected CardProvider provider() {
        return new DemoCardProvider();
    }

    @Override
    protected String expectedSchoolId() {
        return "demo";
    }

    @Override
    protected String sessionId() {
        return "demo-session";
    }

    @Test
    void invalidCalendarDateRemainsAnInvalidRequest() {
        assertThatThrownBy(() -> provider().fetchTransactions(sessionId(), 2023, 2, 29))
                .isInstanceOf(IllegalArgumentException.class).hasCauseInstanceOf(DateTimeException.class);
    }
}
