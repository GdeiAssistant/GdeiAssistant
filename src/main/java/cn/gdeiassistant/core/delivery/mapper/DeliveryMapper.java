package cn.gdeiassistant.core.delivery.mapper;

import cn.gdeiassistant.core.delivery.pojo.entity.DeliveryOrderEntity;
import cn.gdeiassistant.core.delivery.pojo.entity.DeliveryTradeEntity;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

public interface DeliveryMapper {

    @Select("select username from delivery_order where order_id=#{orderId}")
    @ResultType(String.class)
    String selectDeliveryOrderUsername(Integer orderId);

    @Select("select order_id,username,order_time,name,number,phone,price,company,address,state,remarks" +
            " from delivery_order where order_id=#{orderId}")
    @Results(id = "DeliveryOrderDetail", value = {
            @Result(property = "orderId", column = "order_id"),
            @Result(property = "username", column = "username"),
            @Result(property = "orderTime", column = "order_time"),
            @Result(property = "taskName", column = "name"),
            @Result(property = "pickupCode", column = "number"),
            @Result(property = "contactPhone", column = "phone"),
            @Result(property = "price", column = "price"),
            @Result(property = "pickupLocation", column = "company"),
            @Result(property = "deliveryAddress", column = "address"),
            @Result(property = "state", column = "state"),
            @Result(property = "remarks", column = "remarks"),
    })
    DeliveryOrderEntity selectDeliveryOrderByOrderId(Integer orderId);

    @Select("select trade_id,order_id,create_time,username,state from delivery_trade where trade_id=#{tradeId}")
    @Results(id = "DeliveryTrade", value = {
            @Result(property = "tradeId", column = "trade_id"),
            @Result(property = "orderId", column = "order_id"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "username", column = "username"),
            @Result(property = "state", column = "state"),
    })
    DeliveryTradeEntity selectDeliveryTradeByTradeId(Integer tradeId);

    @Select("select trade_id,order_id,create_time,username,state from delivery_trade where order_id=#{orderId}")
    @ResultMap("DeliveryTrade")
    DeliveryTradeEntity selectDeliveryTradeByOrderId(Integer orderId);

    @Select("select username from delivery_order where order_id=#{orderId}")
    @ResultType(String.class)
    String selectDeliveryOrderUsernameByOrderId(Integer orderId);

    @Select("select username from delivery_trade where order_id=#{orderId}")
    @ResultType(String.class)
    String selectDeliveryTradeUsernameByOrderId(Integer orderId);

    @Select("select order_id,username,order_time,price,company,address,state from delivery_order where state=0 order by order_time desc,order_id desc limit #{start},#{size}")
    @ResultMap("DeliveryOrder")
    List<DeliveryOrderEntity> selectDeliveryOrderPage(@Param("start") Integer start, @Param("size") Integer size);

    /** Returns the most recent trades for the given user, capped at 200 rows. */
    @Select("select trade_id,order_id,create_time,username,state from delivery_trade" +
            " where username=#{username} order by create_time desc limit 200")
    @ResultMap("DeliveryTrade")
    List<DeliveryTradeEntity> selectDeliveryTradeByUsername(String username);

    @Select("select t.trade_id as trade_id,t.order_id as order_id,t.create_time as create_time,t.username as username,t.state as state," +
            "o.order_id as deliveryOrderId,o.username as deliveryOrderUsername,o.company as deliveryOrderCompany,o.address as deliveryOrderAddress,o.state as deliveryOrderState " +
            "from delivery_trade t,delivery_order o where t.order_id=o.order_id and o.username=#{username} and o.state!=2 " +
            "order by t.create_time desc,t.trade_id desc limit #{start},#{size}")
    @Results(id = "DeliveryInteractionTrade", value = {
            @Result(property = "tradeId", column = "trade_id"),
            @Result(property = "orderId", column = "order_id"),
            @Result(property = "createTime", column = "create_time"),
            @Result(property = "username", column = "username"),
            @Result(property = "state", column = "state"),
            @Result(property = "deliveryOrder.orderId", column = "deliveryOrderId"),
            @Result(property = "deliveryOrder.username", column = "deliveryOrderUsername"),
            @Result(property = "deliveryOrder.pickupLocation", column = "deliveryOrderCompany"),
            @Result(property = "deliveryOrder.deliveryAddress", column = "deliveryOrderAddress"),
            @Result(property = "deliveryOrder.state", column = "deliveryOrderState"),
    })
    List<DeliveryTradeEntity> selectPersonalDeliveryInteractionPage(@Param("username") String username,
            @Param("start") Integer start, @Param("size") Integer size);

    @Select("select order_id,username,order_time,name,number,phone,price,company,address,state,remarks" +
            " from delivery_order where username=#{username} order by order_id desc limit 200")
    @Results(id = "DeliveryOrder", value = {
            @Result(property = "orderId", column = "order_id"),
            @Result(property = "username", column = "username"),
            @Result(property = "orderTime", column = "order_time"),
            @Result(property = "taskName", column = "name"),
            @Result(property = "pickupCode", column = "number"),
            @Result(property = "contactPhone", column = "phone"),
            @Result(property = "price", column = "price"),
            @Result(property = "pickupLocation", column = "company"),
            @Result(property = "deliveryAddress", column = "address"),
            @Result(property = "state", column = "state"),
            @Result(property = "remarks", column = "remarks")
    })
    List<DeliveryOrderEntity> selectDeliveryOrderByUsername(String username);

    @Select("select o.order_id as order_id,o.username as username,o.order_time as order_time,o.name as name,o.price as price,o.company as company,o.address as address,o.state as state" +
            " from delivery_order o,delivery_trade t where o.order_id = t.order_id and t.username=#{username}" +
            " order by o.order_id desc limit 200")
    @Results(id = "AcceptedDeliveryOrder", value = {
            @Result(property = "orderId", column = "order_id"),
            @Result(property = "username", column = "username"),
            @Result(property = "orderTime", column = "order_time"),
            @Result(property = "price", column = "price"),
            @Result(property = "pickupLocation", column = "company"),
            @Result(property = "deliveryAddress", column = "address"),
            @Result(property = "state", column = "state")
    })
    List<DeliveryOrderEntity> selectAcceptedDeliveryOrderByUsername(String username);

    @Insert("insert into delivery_order (username,order_time,name,number,phone,price,company,address,remarks,state) values(#{username}" +
            ",now(),#{taskName},#{pickupCode},#{contactPhone},#{price},#{pickupLocation},#{deliveryAddress},#{remarks},0)")
    @Options(useGeneratedKeys = true, keyProperty = "orderId")
    void insertDeliveryOrder(DeliveryOrderEntity entity);

    @Insert("insert into delivery_trade (order_id,create_time,username,state) values(#{orderId},now(),#{username},0)")
    @Options(useGeneratedKeys = true, keyProperty = "tradeId")
    void insertTradeRecord(DeliveryTradeEntity entity);

    @Update("update delivery_order set state=#{state} where order_id=#{id} and state=0")
    int updateOrderState(@Param("id") int id, @Param("state") int state);

    @Update("update delivery_trade set state=#{state} where trade_id=#{tradeId} and state=#{expectedState}")
    int updateTradeState(@Param("tradeId") Integer tradeId, @Param("expectedState") Integer expectedState,
            @Param("state") Integer state);

    @Update("update delivery_order set state=2 where order_id=#{orderId} and state=1")
    int finishOrder(@Param("orderId") Integer orderId);

    @Update("update delivery_order set state=2 where order_id=#{orderId} and state!=1")
    int deleteOrder(Integer orderId);

    // The columns are NOT NULL, so contact details are blanked instead of nulled.
    @Update("update delivery_order set username=#{newUsername},number='',phone='',address='',remarks='' where username=#{oldUsername}")
    void anonymizeOrders(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);

    @Update("update delivery_trade set username=#{newUsername} where username=#{oldUsername}")
    void anonymizeTrades(@Param("oldUsername") String oldUsername, @Param("newUsername") String newUsername);

    // Report queue summary: public task title and state only, never phone/pickup code/address.
    @Select("<script>" +
            "select order_id as id, name as title, state + 0 as state from delivery_order where order_id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>" +
            "</script>")
    List<Map<String, Object>> selectReportSummaries(@Param("ids") List<Integer> ids);
}
