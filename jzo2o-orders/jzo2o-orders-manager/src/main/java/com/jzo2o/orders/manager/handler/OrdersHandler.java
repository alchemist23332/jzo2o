package com.jzo2o.orders.manager.handler;

import cn.hutool.core.collection.CollectionUtil;
import com.jzo2o.api.trade.RefundRecordApi;
import com.jzo2o.api.trade.dto.response.ExecutionResultResDTO;
import com.jzo2o.common.constants.UserType;
import com.jzo2o.common.utils.ObjectUtils;
import com.jzo2o.orders.base.enums.OrderPayStatusEnum;
import com.jzo2o.orders.base.enums.OrderRefundStatusEnum;
import com.jzo2o.orders.base.enums.OrderStatusEnum;
import com.jzo2o.orders.base.model.domain.Orders;
import com.jzo2o.orders.base.model.domain.OrdersRefund;
import com.jzo2o.orders.manager.model.dto.OrderCancelDTO;
import com.jzo2o.orders.manager.service.IOrdersManagerService;
import com.jzo2o.orders.manager.service.IOrdersRefundService;
import com.jzo2o.orders.manager.strategy.OrderCancelStrategyManager;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
public class OrdersHandler {
    @Autowired
    private IOrdersRefundService ordersRefundService;
    @Autowired
    private RefundRecordApi refundRecordApi;
    @Autowired
    private IOrdersManagerService ordersManagerService;
    @Autowired
    private OrdersHandler owner;
    @Autowired
    private OrderCancelStrategyManager orderCancelStrategyManager;

    @XxlJob("cancelOverTimePayOrder")
    public void cancelOverTimePayOrder() {
        // 查询超时未支付订单
        List<Orders> ordersList = ordersManagerService.lambdaQuery()
                .eq(Orders::getOrdersStatus, OrderStatusEnum.NO_PAY.getStatus())//orders_status = 0
                .eq(Orders::getPayStatus, OrderPayStatusEnum.NO_PAY.getStatus())//pay_status = 2
                .lt(Orders::getCreateTime, LocalDateTime.now().minusMinutes(15))//create_time < 当前时间 - 15分钟
                .last("limit 100")//限制每次最多查100条
                .list();

        if (CollectionUtil.isEmpty(ordersList)) {
            return;
        }
        for (Orders orders : ordersList) {
            // 订单取消
            OrderCancelDTO dto = new OrderCancelDTO();
            dto.setId(orders.getId());
            dto.setCurrentUserId(0L);
            dto.setCurrentUserName("定时任务");
            dto.setCurrentUserType(UserType.SYSTEM);
            dto.setCancelReason("支付超时");
            orderCancelStrategyManager.cancel(dto);
        }
    }


    @XxlJob(value = "handleRefundOrders")
    public void handleRefundOrders() {
        // 查询待处理订单
        List<OrdersRefund> refundList = ordersRefundService.queryRefundOrderListByCount(100);
        if (CollectionUtil.isEmpty(refundList)){
            return;
        }
        for (OrdersRefund r : refundList) {
            // 调用退款接口
            ExecutionResultResDTO resDTO = refundRecordApi.refundTrading(r.getTradingOrderNo(), r.getRealPayAmount());
            if (ObjectUtils.isNotNull(resDTO)) {
                if (resDTO.getRefundStatus() == OrderRefundStatusEnum.REFUNDING.getStatus()) {
                    continue; //如果返回值是退款中, 不做后续处理
                }
                owner.afterRefund(r, resDTO);
            }
        }
    }
    @Transactional(rollbackFor = Exception.class)
    public void afterRefund(OrdersRefund r, ExecutionResultResDTO resDTO) {
        // 更新订单状态中的退款状态
        Orders orders = new Orders();
        orders.setId(r.getId());
        orders.setRefundStatus(resDTO.getRefundStatus());
        orders.setRefundId(resDTO.getRefundId());
        orders.setRefundNo(resDTO.getRefundNo());
        boolean flag = ordersManagerService.updateById(orders);
        if (flag) {
            // 删除退款记录
            ordersRefundService.removeById(r.getId());
        }
    }
}
