package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderContractTest;
import cn.gdeiassistant.core.demo.DemoAcademicProvider;

class DemoAcademicProviderTest extends AcademicProviderContractTest {

    @Override
    protected AcademicProvider provider() {
        return new DemoAcademicProvider();
    }

    @Override
    protected String expectedSchoolId() {
        return "demo";
    }

    @Override
    protected String sessionId() {
        return "demo-session";
    }
}
