package com.jzo2o.orders.manager.strategy;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.jzo2o.api.market.CouponApi;
import com.jzo2o.api.market.dto.request.CouponUseBackReqDTO;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.utils.ObjectUtils;
import com.jzo2o.orders.base.enums.OrderStatusEnum;
import com.jzo2o.orders.base.mapper.OrdersMapper;
import com.jzo2o.orders.base.model.domain.Orders;
import com.jzo2o.orders.manager.model.dto.OrderCancelDTO;
import io.seata.spring.annotation.GlobalTransactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Component
public class OrderCancelStrategyManager {
    @Autowired
    private OrdersMapper ordersMapper;
    @Autowired
    private CouponApi couponApi;

    Map<String, OrderCancelStrategy> list = new HashMap<>();
    @PostConstruct
    @GlobalTransactional(rollbackFor = Exception.class)
    void init(){
        list = SpringUtil.getBeansOfType(OrderCancelStrategy.class);
    }
    public void cancel(OrderCancelDTO orderCancelDTO) {
        Orders orders = ordersMapper.selectById(orderCancelDTO.getId());
        if (ObjectUtils.isEmpty(orders)) {
            throw new ForbiddenOperationException("订单不存在");
        }
        // 将数据库数据拷贝到DTO中,补足信息
        BeanUtil.copyProperties(orders, orderCancelDTO);

        // 如果使用了优惠券,退回优惠券
        if (orders.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
            CouponUseBackReqDTO dto = new CouponUseBackReqDTO();
            dto.setOrdersId(orders.getId());
            dto.setUserId(orders.getUserId());
            couponApi.useBack(dto);
        }

        // 组装对应key值
        String key = orderCancelDTO.getCurrentUserType() + ":" + OrderStatusEnum.codeOf(orders.getOrdersStatus());
        OrderCancelStrategy orderCancelStrategy = list.get(key);
        if (ObjectUtils.isEmpty(orderCancelStrategy)) {
            throw new ForbiddenOperationException("该功能未开发");
        }
        orderCancelStrategy.cancel(orderCancelDTO);
    }
}
