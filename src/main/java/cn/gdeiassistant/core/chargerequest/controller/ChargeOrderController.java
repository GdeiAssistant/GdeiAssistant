package cn.gdeiassistant.core.chargerequest.controller;

import cn.gdeiassistant.common.annotation.SessionId;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.core.charge.pojo.vo.ChargeOrderVO;
import cn.gdeiassistant.core.charge.service.ChargeOrderService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ChargeOrderController {

    private final ChargeOrderService chargeOrderService;

    private final UserCertificateService userCertificateService;

    public ChargeOrderController(ChargeOrderService chargeOrderService, UserCertificateService userCertificateService) {
        this.chargeOrderService = chargeOrderService;
        this.userCertificateService = userCertificateService;
    }

    @RequestMapping(value = "/api/card/charge/orders/{orderId}", method = RequestMethod.GET)
    public DataJsonResult<ChargeOrderVO> queryChargeOrder(@SessionId String sessionId,
                                                          @PathVariable("orderId") String orderId) throws Exception {
        String username = currentUsername(sessionId);
        return new DataJsonResult<>(true, chargeOrderService.queryOrder(orderId, username));
    }

    @RequestMapping(value = "/api/card/charge/orders", method = RequestMethod.GET)
    public DataJsonResult<List<ChargeOrderVO>> queryChargeOrderList(@SessionId String sessionId,
                                                                    @RequestParam(value = "page", required = false)
                                                                    Integer page,
                                                                    @RequestParam(value = "size", required = false)
                                                                    Integer size,
                                                                    @RequestParam(value = "status", required = false)
                                                                    String status) {
        String username = currentUsername(sessionId);
        return new DataJsonResult<>(true, chargeOrderService.queryRecentOrders(username, page, size, status));
    }

    private String currentUsername(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        return user.getUsername();
    }
}
