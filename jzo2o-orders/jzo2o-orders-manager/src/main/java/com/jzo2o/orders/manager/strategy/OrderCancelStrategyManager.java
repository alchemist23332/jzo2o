package com.jzo2o.orders.manager.strategy;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.utils.ObjectUtils;
import com.jzo2o.orders.base.enums.OrderStatusEnum;
import com.jzo2o.orders.base.mapper.OrdersMapper;
import com.jzo2o.orders.base.model.domain.Orders;
import com.jzo2o.orders.manager.model.dto.OrderCancelDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;

@Component
public class OrderCancelStrategyManager {
    @Autowired
    private OrdersMapper ordersMapper;

    Map<String, OrderCancelStrategy> list = new HashMap<>();
    @PostConstruct
    void init(){
        list = SpringUtil.getBeansOfType(OrderCancelStrategy.class);
    }
    public void cancel(OrderCancelDTO orderCancelDTO) {
        // 组装对应key值
        Orders orders = ordersMapper.selectById(orderCancelDTO.getId());
        if (ObjectUtils.isEmpty(orders)) {
            throw new ForbiddenOperationException("订单不存在");
        }
        // 将数据库数据拷贝到DTO中,补足信息
        BeanUtil.copyProperties(orders, orderCancelDTO);
        String key = orderCancelDTO.getCurrentUserType() + ":" + OrderStatusEnum.codeOf(orders.getOrdersStatus());
        OrderCancelStrategy orderCancelStrategy = list.get(key);
        if (ObjectUtils.isEmpty(orderCancelStrategy)) {
            throw new ForbiddenOperationException("该功能未开发");
        }
        orderCancelStrategy.cancel(orderCancelDTO);
    }
}
