package com.jzo2o.orders.manager.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.api.customer.AddressBookApi;
import com.jzo2o.api.customer.dto.response.AddressBookResDTO;
import com.jzo2o.api.foundations.ServeApi;
import com.jzo2o.api.foundations.dto.response.ServeAggregationResDTO;
import com.jzo2o.api.market.CouponApi;
import com.jzo2o.api.market.dto.request.CouponUseReqDTO;
import com.jzo2o.api.market.dto.response.AvailableCouponsResDTO;
import com.jzo2o.api.market.dto.response.CouponUseResDTO;
import com.jzo2o.api.trade.NativePayApi;
import com.jzo2o.api.trade.TradingApi;
import com.jzo2o.api.trade.dto.request.NativePayReqDTO;
import com.jzo2o.api.trade.dto.response.NativePayResDTO;
import com.jzo2o.api.trade.dto.response.TradingResDTO;
import com.jzo2o.api.trade.enums.PayChannelEnum;
import com.jzo2o.api.trade.enums.TradingStateEnum;
import com.jzo2o.common.expcetions.CommonException;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.utils.DateUtils;
import com.jzo2o.common.utils.StringUtils;
import com.jzo2o.mvc.utils.UserContext;
import com.jzo2o.orders.base.config.OrderStateMachine;
import com.jzo2o.orders.base.constants.RedisConstants;
import com.jzo2o.orders.base.enums.OrderPayStatusEnum;
import com.jzo2o.orders.base.enums.OrderStatusChangeEventEnum;
import com.jzo2o.orders.base.enums.OrderStatusEnum;
import com.jzo2o.orders.base.mapper.OrdersMapper;
import com.jzo2o.orders.base.model.domain.Orders;
import com.jzo2o.orders.base.model.dto.OrderSnapshotDTO;
import com.jzo2o.orders.manager.model.dto.request.OrdersPayReqDTO;
import com.jzo2o.orders.manager.model.dto.request.PlaceOrderReqDTO;
import com.jzo2o.orders.manager.model.dto.response.OrdersPayResDTO;
import com.jzo2o.orders.manager.model.dto.response.PlaceOrderResDTO;
import com.jzo2o.orders.manager.porperties.TradeProperties;
import com.jzo2o.orders.manager.service.IOrdersCreateService;
import com.jzo2o.redis.annotations.Lock;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 下单服务类
 * </p>
 *
 * @author itcast
 * @since 2023-07-10
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrdersCreateServiceImpl extends ServiceImpl<OrdersMapper, Orders> implements IOrdersCreateService {
    private final ServeApi serveApi;
    private final AddressBookApi addressBookApi;
    private final RedisTemplate redisTemplate;
    private final NativePayApi nativePayApi;
    private final TradeProperties tradeProperties;
    private final TradingApi tradingApi;
    private final CouponApi couponApi;
    @Autowired
    private IOrdersCreateService owner;
    @Autowired
    private OrderStateMachine orderStateMachine;

    @Override
    public List<AvailableCouponsResDTO> getAvailableCoupons(Long serveId, Integer purNum) {
        ServeAggregationResDTO dto = serveApi.findById(serveId);
        List<AvailableCouponsResDTO> coupons = new ArrayList<>();
        if (ObjectUtil.isNotNull(dto)) {
            BigDecimal totalAmount = dto.getPrice().multiply(new BigDecimal(purNum));
            //查询用户可用优惠券
            coupons = couponApi.getAvailable(totalAmount);
        }
        return coupons;
    }

    @Override
    public OrdersPayResDTO getPayResultFromTradServer(Long id) {
        //1. 查询订单信息
        Orders orders = getById(id);
        if (ObjectUtil.isNull(orders)) {
            throw new ForbiddenOperationException("订单不存在");
        }
        if (orders.getPayStatus() == 2 && orders.getTradingOrderNo() != null) {
            //2.查询支付结果
            TradingResDTO tradingResDTO = tradingApi.findTradResultByTradingOrderNo(orders.getTradingOrderNo());
            TradingStateEnum tradingState = tradingResDTO.getTradingState();

            if (ObjectUtil.equal(tradingState, TradingStateEnum.YJS)) {
                OrderSnapshotDTO orderSnapshotDTO = OrderSnapshotDTO.builder()
                        .payTime(LocalDateTime.now())
                        .tradingOrderNo(tradingResDTO.getTradingOrderNo())
                        .tradingChannel(tradingResDTO.getTradingChannel())
                        .thirdOrderId(tradingResDTO.getTransactionId())
                        .build();
                orderStateMachine.changeStatus(orders.getUserId(), orders.getId().toString(), OrderStatusChangeEventEnum.PAYED, orderSnapshotDTO);
            } else {
                //todo
            }

        }
        //3. 返回支付结果
        Orders newOrders = getById(id);
        OrdersPayResDTO ordersPayResDTO = new OrdersPayResDTO();
        ordersPayResDTO.setProductOrderNo(newOrders.getId());
        ordersPayResDTO.setTradingOrderNo(newOrders.getTradingOrderNo());
        ordersPayResDTO.setTradingChannel(newOrders.getTradingChannel());
        ordersPayResDTO.setPayStatus(newOrders.getPayStatus());
        return ordersPayResDTO;
    }

    @Override
    public OrdersPayResDTO pay(Long id, OrdersPayReqDTO ordersPayReqDTO) {
        //1. 根据订单号查询订单是否存在，如果不存在，直接返回错误提示
        Orders orders = getById(id);
        if (ObjectUtil.isNull(orders)) {
            throw new ForbiddenOperationException("订单不存在");
        }
        //2. 判断订单是否已完成支付，如果已完成支付，直接返回错误提示
        if (orders.getOrdersStatus() == 2 && StringUtils.isNotEmpty(orders.getTransactionId())) {
            throw new ForbiddenOperationException("订单已支付");
        }
        //3. 使用nativePayApi远程调用创建支付记录，获取支付二维码地址，返回前端
        NativePayReqDTO nativeDto = new NativePayReqDTO();
        //3.1设置商户号
        if (ObjectUtil.equal(ordersPayReqDTO.getTradingChannel(), PayChannelEnum.WECHAT_PAY)) {
            nativeDto.setEnterpriseId(tradeProperties.getWechatEnterpriseId());
        }
        if (ObjectUtil.equal(ordersPayReqDTO.getTradingChannel(), PayChannelEnum.ALI_PAY)) {
            nativeDto.setEnterpriseId(tradeProperties.getAliEnterpriseId());
        }
        nativeDto.setProductAppId("jzo2o.orders");
        nativeDto.setProductOrderNo(id);
        nativeDto.setTradingChannel(ordersPayReqDTO.getTradingChannel());
        nativeDto.setTradingAmount(orders.getTotalAmount());
        nativeDto.setMemo(orders.getServeItemName());
        //3.2设置支付渠道是否改变
        if (StringUtils.isNotEmpty(orders.getTradingChannel()) &&
        !ObjectUtil.equal(orders.getTradingChannel(), ordersPayReqDTO.getTradingChannel())){
            nativeDto.setChangeChannel(true);
        } else {
            nativeDto.setChangeChannel(false);
        }
        NativePayResDTO resDTO = nativePayApi.createDownLineTrading(nativeDto);
        //4. 更新订单中的部分字段信息（支付服务交易订单号、支付渠道）
        orders.setTradingOrderNo(resDTO.getTradingOrderNo());
        orders.setTradingChannel(ordersPayReqDTO.getTradingChannel().toString());
        updateById(orders);
        //5. 返回支付信息
        OrdersPayResDTO bean = BeanUtil.toBean(resDTO, OrdersPayResDTO.class);
        bean.setPayStatus(2);
        return bean;
    }

    /**
     * 创建订单
     *
     * @param placeOrderReqDTO 订单参数
     * @return 订单id
     */
    @Override
    public PlaceOrderResDTO placeOrder(PlaceOrderReqDTO placeOrderReqDTO) {
        return owner.placeOrder2(UserContext.currentUserId(), placeOrderReqDTO);
    }

    @Lock(formatter = "ORDERS:CREATE:LOCK:#{userId}:#{placeOrderReqDTO.serveId}", time = 30, waitTime = 1,unlock=false)
    public PlaceOrderResDTO placeOrder2(Long userId,PlaceOrderReqDTO placeOrderReqDTO) {
        //1. 调用运营微服务, 根据服务id查询
        ServeAggregationResDTO serveDto = serveApi.findById(placeOrderReqDTO.getServeId());
        if (ObjectUtil.isNull(serveDto) || serveDto.getSaleStatus() != 2) {
            throw new ForbiddenOperationException("服务不存在或者状态有误");
        }

        //2. 调用customer微服务, 根据地址id查询信息
        AddressBookResDTO addressDto = addressBookApi.detail(placeOrderReqDTO.getAddressBookId());
        if (ObjectUtil.isNull(addressDto)) {
            throw new ForbiddenOperationException("服务地址有误");
        }

        //3. 准备Orders实体类对象
        Orders orders = new Orders();
        orders.setId(generateOrderId());//订单id
        orders.setUserId(UserContext.currentUserId());//下单人id
        orders.setServeId(placeOrderReqDTO.getServeId());//服务id

        //运营数据微服务
        orders.setServeTypeId(serveDto.getServeTypeId());//服务类型id
        orders.setServeTypeName(serveDto.getServeTypeName());//服务类型名称
        orders.setServeItemId(serveDto.getServeItemId());//服务项id
        orders.setServeItemName(serveDto.getServeItemName());//服务项名称
        orders.setServeItemImg(serveDto.getServeItemImg());//服务项图片
        orders.setUnit(serveDto.getUnit());//服务单位
        orders.setPrice(serveDto.getPrice());//服务单价
        orders.setCityCode(serveDto.getCityCode());//城市编码

        orders.setOrdersStatus(0);//订单状态: 待支付
        orders.setPayStatus(2);//支付状态: 待支付

        orders.setPurNum(placeOrderReqDTO.getPurNum());//购买数量
        orders.setTotalAmount(serveDto.getPrice().multiply(new BigDecimal(placeOrderReqDTO.getPurNum())));//总金额: 价格 * 购买数量
        orders.setDiscountAmount(new BigDecimal(0));//优惠金额
        orders.setRealPayAmount(orders.getTotalAmount().subtract(orders.getDiscountAmount()));//实付金额 订单总金额 - 优惠金额

        //地址
        orders.setServeAddress(addressDto.getAddress());//服务详细地址
        orders.setContactsPhone(addressDto.getPhone());//联系人手机号
        orders.setContactsName(addressDto.getName());//联系人名字
        orders.setLon(addressDto.getLon());//经度
        orders.setLat(addressDto.getLat());//纬度

        orders.setServeStartTime(placeOrderReqDTO.getServeStartTime());//服务开始时间
        orders.setDisplay(1);//用户端是否展示 1 展示
        orders.setSortBy(DateUtils.toEpochMilli(placeOrderReqDTO.getServeStartTime()) + orders.getId() % 100000);//排序字段

        //4. 保存到数据表
        if (placeOrderReqDTO.getCouponId() != null) {
            saveOrdersWithCoupon(orders, placeOrderReqDTO.getCouponId());
        } else {
            saveOrdersWithOutCoupon(orders);
        }

        //5.返回
        return new PlaceOrderResDTO(orders.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveOrdersWithOutCoupon(Orders orders) {
        save(orders);
        //开启状态机
        OrderSnapshotDTO snapshotDTO = BeanUtil.toBean(this.getById(orders.getId()), OrderSnapshotDTO.class);
        orderStateMachine.start(orders.getUserId(), orders.getId().toString(),snapshotDTO);
    }

    /**
     * 保存订单(带优惠券)
     *
     * @param orders   订单信息
     * @param couponId 优惠券id
     */
    @Override
    @GlobalTransactional
    public void saveOrdersWithCoupon(Orders orders, Long couponId) {
        //1. 调用优惠券微服务核销优惠券
        CouponUseReqDTO dto = new CouponUseReqDTO();
        dto.setId(couponId);
        dto.setTotalAmount(orders.getTotalAmount());
        dto.setOrdersId(orders.getId());
        CouponUseResDTO resDTO = couponApi.use(dto);
        //2. 修改订单的优惠金额和实付金额
        orders.setDiscountAmount(resDTO.getDiscountAmount());
        orders.setRealPayAmount(orders.getTotalAmount().subtract(orders.getDiscountAmount()));
        //3. 创建订单
        save(orders);
        //开启状态机
        OrderSnapshotDTO snapshotDTO = BeanUtil.toBean(this.getById(orders.getId()), OrderSnapshotDTO.class);
        orderStateMachine.start(orders.getUserId(), orders.getId().toString(),snapshotDTO);

    }

    private Long generateOrderId() {
        Long yyMMdd = DateUtils.getFormatDate(LocalDateTime.now(), "yyMMdd");
        Long num = redisTemplate.opsForValue().increment(RedisConstants.Lock.ORDERS_SHARD_KEY_ID_GENERATOR, 1);
        return yyMMdd * 10000000000000L + num;
    }


}
