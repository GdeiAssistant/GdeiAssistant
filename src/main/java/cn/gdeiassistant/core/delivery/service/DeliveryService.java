package cn.gdeiassistant.core.delivery.service;

import org.springframework.beans.factory.annotation.Qualifier;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exception.deliveryexception.DeliveryOrderStateUpdatedException;
import cn.gdeiassistant.common.exception.deliveryexception.DeliveryOrderTakenException;
import cn.gdeiassistant.common.exception.deliveryexception.NoAccessUpdatingException;
import cn.gdeiassistant.common.exception.deliveryexception.SelfTradingOrderException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.delivery.converter.DeliveryConverter;
import cn.gdeiassistant.core.delivery.mapper.DeliveryMapper;
import cn.gdeiassistant.core.delivery.pojo.dto.DeliveryPublishDTO;
import cn.gdeiassistant.core.delivery.pojo.entity.DeliveryOrderEntity;
import cn.gdeiassistant.core.delivery.pojo.entity.DeliveryTradeEntity;
import cn.gdeiassistant.core.delivery.pojo.vo.DeliveryOrderVO;
import cn.gdeiassistant.core.delivery.pojo.vo.DeliveryTradeVO;
import cn.gdeiassistant.core.message.service.InteractionNotificationService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class DeliveryService {

    private final DeliveryMapper deliveryMapper;

    private final DeliveryConverter deliveryConverter;

    private final UserCertificateService userCertificateService;

    private final InteractionNotificationService interactionNotificationService;

    private final cn.gdeiassistant.core.user.service.PublicAuthorResolver publicAuthorResolver;

    public DeliveryService(@Qualifier("deliveryMapper") DeliveryMapper deliveryMapper, DeliveryConverter deliveryConverter, UserCertificateService userCertificateService, InteractionNotificationService interactionNotificationService, cn.gdeiassistant.core.user.service.PublicAuthorResolver publicAuthorResolver) {
        this.deliveryMapper = deliveryMapper;
        this.deliveryConverter = deliveryConverter;
        this.userCertificateService = userCertificateService;
        this.interactionNotificationService = interactionNotificationService;
        this.publicAuthorResolver = publicAuthorResolver;
    }

    private DeliveryOrderVO publicOrder(DeliveryOrderEntity entity) {
        DeliveryOrderVO view = deliveryConverter.toOrderVO(entity);
        var author = publicAuthorResolver == null
                ? new cn.gdeiassistant.core.user.service.PublicAuthorResolver.AuthorPublic(null, null)
                : publicAuthorResolver.resolve(entity.getUsername());
        view.setAuthorId(author.authorId());
        view.setDisplayName(author.responseName());
        return view;
    }

    private List<DeliveryOrderVO> publicOrders(List<DeliveryOrderEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return List.of();
        }
        java.util.Map<String, cn.gdeiassistant.core.user.service.PublicAuthorResolver.AuthorPublic> resolved =
                publicAuthorResolver == null
                        ? java.util.Map.of()
                        : publicAuthorResolver.resolveAll(entities.stream()
                                .map(DeliveryOrderEntity::getUsername)
                                .toList());
        var fallback = new cn.gdeiassistant.core.user.service.PublicAuthorResolver.AuthorPublic(null, null);
        return entities.stream().map(entity -> {
            DeliveryOrderVO view = deliveryConverter.toOrderVO(entity);
            var author = resolved.getOrDefault(entity.getUsername(), fallback);
            view.setAuthorId(author.authorId());
            view.setDisplayName(author.responseName());
            return view;
        }).toList();
    }

    /**
     * 分页查询订单信息
     *
     * @param start
     * @param size
     * @return
     */
    public List<DeliveryOrderVO> queryDeliveryOrderPage(Integer start, Integer size) {
        List<DeliveryOrderEntity> list = deliveryMapper.selectDeliveryOrderPage(start, size);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        List<DeliveryOrderVO> views = publicOrders(list);
        views.forEach(DeliveryService::redactPublicOrder);
        return views;
    }

    public static void redactPublicOrder(DeliveryOrderVO view) {
        view.setPickupCode(null);
        view.setContactPhone(null);
        view.setDeliveryAddress(null);
        view.setRemarks(null);
    }

    /**
     * 查询当前用户的所有下单信息
     *
     * @param sessionId
     * @return
     */
    public List<DeliveryOrderVO> queryPersonalDeliveryOrder(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<DeliveryOrderEntity> list = deliveryMapper.selectDeliveryOrderByUsername(user.getUsername());
        if (list == null || list.isEmpty()) return new ArrayList<>();
        return publicOrders(list);
    }

    /**
     * 查询当前用户的所有接受的下单信息
     *
     * @param sessionId
     * @return
     */
    public List<DeliveryOrderVO> queryPersonalAcceptedDeliveryOrder(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        List<DeliveryOrderEntity> list = deliveryMapper.selectAcceptedDeliveryOrderByUsername(user.getUsername());
        if (list == null || list.isEmpty()) return new ArrayList<>();
        return publicOrders(list);
    }

    /**
     * 查询当前用户的所有接单信息
     *
     * @param username
     * @return
     */
    public List<DeliveryTradeVO> queryPersonalDeliveryTrade(String username) {
        List<DeliveryTradeEntity> list = deliveryMapper.selectDeliveryTradeByUsername(username);
        if (list == null || list.isEmpty()) return new ArrayList<>();
        return deliveryConverter.toTradeVOList(list);
    }

    /**
     * 查询订单详细信息
     *
     * @param orderId
     */
    public DeliveryOrderVO queryDeliveryOrderByOrderId(Integer orderId) throws DataNotExistException {
        DeliveryOrderEntity entity = deliveryMapper.selectDeliveryOrderByOrderId(orderId);
        if (entity == null) throw new DataNotExistException(Messages.get("delivery.parcelOrderMissing"));
        return publicOrder(entity);
    }

    /**
     * 查询交易详细信息
     *
     * @param orderId
     * @return
     * @throws DataNotExistException
     */
    public DeliveryTradeVO queryDeliveryTradeByOrderId(Integer orderId) throws DataNotExistException {
        DeliveryTradeEntity entity = deliveryMapper.selectDeliveryTradeByOrderId(orderId);
        if (entity == null) throw new DataNotExistException(Messages.get("delivery.parcelOrderMissing"));
        DeliveryTradeVO view = deliveryConverter.toTradeVO(entity);
        var author = publicAuthorResolver == null
                ? new cn.gdeiassistant.core.user.service.PublicAuthorResolver.AuthorPublic(null, null)
                : publicAuthorResolver.resolve(entity.getUsername());
        view.setAuthorId(author.authorId());
        view.setDisplayName(author.responseName());
        return view;
    }

    /**
     * 查询交易详细信息
     *
     * @param tradeId
     * @return
     * @throws DataNotExistException
     */
    public DeliveryTradeVO queryDeliveryTradeByTradeId(Integer tradeId) throws DataNotExistException {
        DeliveryTradeEntity entity = deliveryMapper.selectDeliveryTradeByTradeId(tradeId);
        if (entity == null) throw new DataNotExistException(Messages.get("delivery.parcelTradeMissing"));
        DeliveryTradeVO view = deliveryConverter.toTradeVO(entity);
        var author = publicAuthorResolver == null
                ? new cn.gdeiassistant.core.user.service.PublicAuthorResolver.AuthorPublic(null, null)
                : publicAuthorResolver.resolve(entity.getUsername());
        view.setAuthorId(author.authorId());
        view.setDisplayName(author.responseName());
        return view;
    }

    /**
     * 查询当前用户组对于代收交易详细信息的权限类型
     * <p>
     * 返回的数值：DetailType表示信息详细程度
     * 0表示显示所有信息且显示确认交付按钮（下单者）
     * 1表示未接单的公共摘要（第三方）
     * 2表示拒绝访问；3表示已接单者
     *
     * @param sessionId
     * @param tradeId
     * @return
     * @throws DataNotExistException
     */
    public int queryDeliveryTradeDetailType(String sessionId, int tradeId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DeliveryTradeEntity deliveryTrade = deliveryMapper.selectDeliveryTradeByTradeId(tradeId);
        if (deliveryTrade == null) throw new DataNotExistException(Messages.get("delivery.tradeMissing"));
        if (deliveryTrade.getUsername().equals(user.getUsername())) {
            //自己接受的交易单
            return 2;
        } else {
            //他人接受的交易单，检查当前用户是否为下单人
            if (checkOrderPublisher(deliveryTrade.getOrderId(), sessionId)) {
                //当前用户为下单人，可以查看详细信息和交付按钮
                return 0;
            } else {
                //没有权限查看
                return 1;
            }
        }
    }

    /**
     * 查询当前用户组对于快递订单详细信息的权限类型
     * <p>
     * DetailType表示信息详细程度
     * 0表示显示所有信息和删除按钮（发布者）
     * 1表示显示大致信息和接单按钮（被接单前的第三方）
     * 2表示没有权限查看（被接单后的第三方）
     * 3表示显示所有信息但是没有操作按钮（接单者）
     *
     * @param sessionId
     * @param orderId
     * @throws DataNotExistException
     */
    public int queryDeliveryOrderDetailType(String sessionId, int orderId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DeliveryOrderEntity deliveryOrder = deliveryMapper.selectDeliveryOrderByOrderId(orderId);
        if (deliveryOrder == null) throw new DataNotExistException(Messages.get("delivery.orderMissing"));
        if (deliveryOrder.getUsername().equals(user.getUsername())) {
            return 0;
        } else {
            if (deliveryOrder.getState().equals(0)) {
                return 1;
            } else {
                if (checkOrderAccepter(deliveryOrder.getOrderId(), sessionId)) {
                    //当前用户为接单人，可以查看详细信息
                    return 3;
                } else {
                    //没有权限查看
                    return 2;
                }
            }
        }
    }

    /**
     * 用户抢单
     *
     * @param orderId
     * @param sessionId
     */
    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void acceptOrder(Integer orderId, String sessionId) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (checkAcceptUsername(orderId, user.getUsername())) {
            throw new SelfTradingOrderException(Messages.get("delivery.selfAcceptNotAllowed"));
        }
        updateOrderAndInsertTradeRecord(orderId, user.getUsername());
    }

    /**
     * 检查接单人和下单人的身份，防止自行接单
     */
    public boolean checkAcceptUsername(Integer orderId, String username) {
        String orderUsername = deliveryMapper.selectDeliveryOrderUsername(orderId);
        return Objects.equals(username, orderUsername);
    }

    /**
     * 接单数据层操作，更新订单状态，插入交易记录
     *
     * @param orderId
     * @param username
     */
    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void updateOrderAndInsertTradeRecord(Integer orderId, String username) throws Exception {
        if (orderId == null || orderId <= 0) throw new IllegalArgumentException(Messages.get("delivery.orderIdInvalid"));
        //设置排他锁更新订单状态，并发情况下只允许一个线程修改该订单ID的订单状态
        int result = deliveryMapper.updateOrderState(orderId, 1);
        if (result > 0) {
            DeliveryTradeEntity trade = new DeliveryTradeEntity();
            trade.setUsername(username);
            trade.setOrderId(orderId);
            deliveryMapper.insertTradeRecord(trade);
            DeliveryOrderEntity order = deliveryMapper.selectDeliveryOrderByOrderId(orderId);
            String pickupLocation = order != null && StringUtils.isNotBlank(order.getPickupLocation()) ? order.getPickupLocation() : "快递代收";
            interactionNotificationService.createInteractionNotification(
                    "delivery",
                    "order_accepted",
                    order != null ? order.getUsername() : null,
                    username,
                    orderId == null ? null : String.valueOf(orderId),
                    trade.getTradeId() == null ? null : String.valueOf(trade.getTradeId()),
                    "published",
                    "订单已被接单",
                    notificationName(username) + " 接取了你发布的 " + pickupLocation + " 订单"
            );
        } else {
            //抢单失败
            throw new DeliveryOrderTakenException(Messages.get("delivery.orderTakeFailed"));
        }
    }

    /**
     * 检测该订单ID对应的接单人与提交的用户名是否匹配
     *
     * @param orderId
     * @param sessionId
     * @return
     * @throws DataNotExistException
     */
    public boolean checkOrderAccepter(Integer orderId, String sessionId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        String accepterUsername = deliveryMapper.selectDeliveryTradeUsernameByOrderId(orderId);
        if (StringUtils.isBlank(accepterUsername)) {
            throw new DataNotExistException(Messages.get("delivery.parcelTradeMissing"));
        }
        return Objects.equals(accepterUsername, user.getUsername());
    }

    /**
     * 检测该交易ID对应的下单人与提交的用户名是否匹配
     *
     * @param orderId
     * @param sessionId
     * @return
     * @throws DataNotExistException
     */
    public boolean checkOrderPublisher(Integer orderId, String sessionId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        String publisherUsername = deliveryMapper.selectDeliveryOrderUsernameByOrderId(orderId);
        if (StringUtils.isBlank(publisherUsername)) {
            throw new DataNotExistException(Messages.get("delivery.parcelOrderMissing"));
        }
        return Objects.equals(publisherUsername, user.getUsername());
    }

    /**
     * 删除订单信息
     *
     * @param orderId
     * @param sessionId
     * @throws DataNotExistException
     * @throws NoAccessUpdatingException
     */
    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void deleteOrder(Integer orderId, String sessionId) throws DataNotExistException, NoAccessUpdatingException, DeliveryOrderStateUpdatedException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DeliveryOrderEntity deliveryOrder = deliveryMapper.selectDeliveryOrderByOrderId(orderId);
        if (deliveryOrder != null) {
            if (deliveryOrder.getUsername().equals(user.getUsername())) {
                int result = deliveryMapper.deleteOrder(orderId);
                if (result == 0) {
                    throw new DeliveryOrderStateUpdatedException(Messages.get("delivery.orderStateAlreadyUpdated"));
                }
                return;
            }
            throw new NoAccessUpdatingException(Messages.get("delivery.orderStateNoAccess"));
        }
        throw new DataNotExistException(Messages.get("delivery.parcelOrderMissing"));
    }

    /**
     * 完成快递代收交易
     *
     * @param tradeId
     * @param sessionId
     * @throws DataNotExistException
     * @throws NoAccessUpdatingException
     */
    @Transactional(value = "appTransactionManager", rollbackFor = Exception.class)
    public void finishTrade(Integer tradeId, String sessionId) throws DataNotExistException, NoAccessUpdatingException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DeliveryTradeEntity deliveryTrade = deliveryMapper.selectDeliveryTradeByTradeId(tradeId);
        if (deliveryTrade != null) {
            if (deliveryTrade.getOrderId() != null) {
                DeliveryOrderEntity deliveryOrder = deliveryMapper.selectDeliveryOrderByOrderId(deliveryTrade.getOrderId());
                if (deliveryOrder != null) {
                    if (deliveryOrder.getUsername().equals(user.getUsername())) {
                        int orderResult = deliveryMapper.finishOrder(deliveryTrade.getOrderId());
                        if (orderResult <= 0) {
                            return;
                        }
                        int tradeResult = deliveryMapper.updateTradeState(tradeId, 0, 1);
                        if (tradeResult <= 0) {
                            throw new IllegalStateException(Messages.get("delivery.tradeStateUpdateFailed"));
                        }
                        String pickupLocation = StringUtils.isNotBlank(deliveryOrder.getPickupLocation()) ? deliveryOrder.getPickupLocation() : "快递代收";
                        interactionNotificationService.createInteractionNotification(
                                "delivery",
                                "order_finished",
                                deliveryTrade.getUsername(),
                                user.getUsername(),
                                deliveryTrade.getOrderId() == null ? null : String.valueOf(deliveryTrade.getOrderId()),
                                tradeId == null ? null : String.valueOf(tradeId),
                                "accepted",
                                "订单已完成",
                                notificationName(user.getUsername()) + " 已确认你接取的 " + pickupLocation + " 订单完成"
                        );
                        return;
                    }
                    throw new NoAccessUpdatingException(Messages.get("delivery.orderStateNoAccess"));
                }
            }
        }
        throw new DataNotExistException(Messages.get("delivery.parcelTradeMissing"));
    }

    /** Notification text reaches another user, so it never falls back to the campus account. */
    private String notificationName(String username) {
        var actor = publicAuthorResolver == null ? null : publicAuthorResolver.resolve(username);
        return actor != null && StringUtils.isNotBlank(actor.displayName()) ? actor.displayName() : "用户";
    }

    /**
     * 添加快递代收订单，下单操作
     */
    public void addDeliveryOrder(String sessionId, DeliveryPublishDTO dto) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        DeliveryOrderEntity order = new DeliveryOrderEntity();
        order.setUsername(user.getUsername());
        order.setTaskName(dto.getTaskName());
        order.setPickupCode(dto.getPickupCode());
        order.setContactPhone(dto.getContactPhone());
        order.setPrice(dto.getPrice());
        order.setPickupLocation(dto.getPickupLocation());
        order.setDeliveryAddress(dto.getDeliveryAddress());
        order.setRemarks(dto.getRemarks());
        deliveryMapper.insertDeliveryOrder(order);
    }
}
