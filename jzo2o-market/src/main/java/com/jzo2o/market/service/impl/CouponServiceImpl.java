package com.jzo2o.market.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.db.DbRuntimeException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.api.market.dto.request.CouponUseBackReqDTO;
import com.jzo2o.api.market.dto.request.CouponUseReqDTO;
import com.jzo2o.api.market.dto.response.AvailableCouponsResDTO;
import com.jzo2o.api.market.dto.response.CouponUseResDTO;
import com.jzo2o.common.expcetions.BadRequestException;
import com.jzo2o.common.expcetions.CommonException;
import com.jzo2o.common.expcetions.DBException;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.common.utils.*;
import com.jzo2o.market.enums.ActivityStatusEnum;
import com.jzo2o.market.enums.CouponStatusEnum;
import com.jzo2o.market.mapper.CouponMapper;
import com.jzo2o.market.model.domain.Activity;
import com.jzo2o.market.model.domain.Coupon;
import com.jzo2o.market.model.domain.CouponUseBack;
import com.jzo2o.market.model.domain.CouponWriteOff;
import com.jzo2o.market.model.dto.request.CouponOperationPageQueryReqDTO;
import com.jzo2o.market.model.dto.request.SeizeCouponReqDTO;
import com.jzo2o.market.model.dto.response.ActivityInfoResDTO;
import com.jzo2o.market.model.dto.response.CouponInfoResDTO;
import com.jzo2o.market.service.IActivityService;
import com.jzo2o.market.service.ICouponService;
import com.jzo2o.market.service.ICouponUseBackService;
import com.jzo2o.market.service.ICouponWriteOffService;
import com.jzo2o.market.utils.CouponUtils;
import com.jzo2o.mvc.utils.UserContext;
import com.jzo2o.mysql.utils.PageUtils;
import com.jzo2o.redis.utils.RedisSyncQueueUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import static com.jzo2o.common.constants.ErrorInfo.Code.SEIZE_COUPON_FAILD;
import static com.jzo2o.market.constants.RedisConstants.RedisKey.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author itcast
 * @since 2023-09-16
 */
@Service
@Slf4j
public class CouponServiceImpl extends ServiceImpl<CouponMapper, Coupon> implements ICouponService {

    @Resource(name = "seizeCouponScript")
    private DefaultRedisScript<String> seizeCouponScript;

    @Resource
    private RedisTemplate redisTemplate;

    @Resource
    private IActivityService activityService;

    @Resource
    private ICouponUseBackService couponUseBackService;

    @Resource
    private ICouponWriteOffService couponWriteOffService;

    /**
     * 根据活动id查询优惠券领取记录
     *
     * @param dto
     * @return
     */
    @Override
    public PageResult<CouponInfoResDTO> findByPage(CouponOperationPageQueryReqDTO dto) {
        //0. 校验
        if (dto.getActivityId() == null) {
            throw new ForbiddenOperationException("请指定活动id");
        }
        Page<Coupon> page = PageUtils.parsePageQuery(dto, Coupon.class);
        page = page(page, new LambdaQueryWrapper<Coupon>()
                .eq(dto.getActivityId() != null, Coupon::getActivityId, dto.getActivityId()));

        return PageUtils.toPage(page, CouponInfoResDTO.class);
    }

    /**
     * 已领取优惠券自动过期任务
     */
    @Override
    public void processExpireCoupon() {
        //更新到达活动时间的优惠券
        lambdaUpdate().eq(Coupon::getStatus, CouponStatusEnum.NO_USE.getStatus())
                .le(Coupon::getValidityTime, LocalDateTime.now())
                .set(Coupon::getStatus, CouponStatusEnum.INVALID.getStatus())
                .update();

    }

    /**
     * 抢券
     *
     * @param seizeCouponReqDTO 抢券参数
     */
    @Override
    public void seizeCoupon(SeizeCouponReqDTO seizeCouponReqDTO) {
        // 1.校验当前时间是否在活动期间
        ActivityInfoResDTO activity = activityService.getActivityInfoByIdFromCache(seizeCouponReqDTO.getId());
        if (activity == null || activity.getDistributeStartTime().isAfter(LocalDateTime.now())) {
            throw new CommonException(SEIZE_COUPON_FAILD, "活动不存在或者未开始");
        }
        if (activity.getDistributeEndTime().isBefore(LocalDateTime.now())) {
            throw new CommonException(SEIZE_COUPON_FAILD, "活动不存在或者已结束");
        }
        //2. 抢券
        //2-1 准备参数
        int index = (int) (seizeCouponReqDTO.getId() % 10);
        String couponSeizeSyncRedisKey = RedisSyncQueueUtils.getQueueRedisKey(COUPON_SEIZE_SYNC_QUEUE_NAME, index);// 同步队列redisKey
        String resourceStockRedisKey = String.format(COUPON_RESOURCE_STOCK, index);// 资源库存redisKey
        String couponSeizeListRedisKey = String.format(COUPON_SEIZE_LIST, activity.getId(), index);// 抢券列表
        log.debug("seize coupon keys -> couponSeizeListRedisKey->{},resourceStockRedisKey->{},couponSeizeListRedisKey->{},seizeCouponReqDTO.getId()->{},UserContext.currentUserId():{}",
                couponSeizeListRedisKey, resourceStockRedisKey, couponSeizeListRedisKey, seizeCouponReqDTO.getId(), UserContext.currentUserId());
        //2-2 执行抢券脚本
        Object executeResult = redisTemplate.execute(
                seizeCouponScript, //脚本
                Arrays.asList(couponSeizeSyncRedisKey, resourceStockRedisKey, couponSeizeListRedisKey),//键
                seizeCouponReqDTO.getId(), UserContext.currentUserId()//参数
        );

        //3. 返回结果
        if (executeResult == null) {
            throw new CommonException(SEIZE_COUPON_FAILD, "抢券失败");
        }
        long result = NumberUtils.parseLong(executeResult.toString());
        if (result > 0) {
            return; //成功
        }else if (result == -1) {
            throw new CommonException(SEIZE_COUPON_FAILD, "限领一张");
        }else if (result == -2 || result == -4) {
            throw new CommonException(SEIZE_COUPON_FAILD, "已抢光!");
        }else{
            throw new CommonException(SEIZE_COUPON_FAILD, "抢券失败");
        }
    }

    /**
     * 我的优惠券列表
     *
     * @param lastId 最后一个优惠券id
     * @param userId 用户id
     * @param status 状态
     * @return 优惠券列表
     */
    @Override
    public List<CouponInfoResDTO> queryForList(Long lastId, Long userId, Integer status) {
        List<Coupon> list = lambdaQuery().eq(Coupon::getUserId, userId)
                .eq(status != null, Coupon::getStatus, status)
                .lt(lastId != null, Coupon::getId, lastId)
                .orderByDesc(Coupon::getCreateTime)
                .list();
        return BeanUtil.copyToList(list, CouponInfoResDTO.class);
    }

    /**
     * 获取可用优惠券
     *
     * @param totalAmount 订单金额
     * @return 可用优惠券列表
     */
    @Override
    public List<AvailableCouponsResDTO> getAvailable(BigDecimal totalAmount) {
        //1. 查询优惠券
        List<Coupon> couponList = this.lambdaQuery()
                .eq(Coupon::getUserId, UserContext.currentUserId())
                .eq(Coupon::getStatus, CouponStatusEnum.NO_USE.getStatus())
                .le(Coupon::getAmountCondition, totalAmount)
                .gt(Coupon::getValidityTime, LocalDateTime.now())
                .list();
        //2. 优惠金额：小于订单金额
        couponList = couponList.stream().map(
                e-> e.setDiscountAmount(CouponUtils.calDiscountAmount(e, totalAmount)))
                .filter(e->e.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0 &&
                        e.getDiscountAmount().compareTo(e.getAmountCondition()) < 0)
                .sorted(Comparator.comparing(Coupon::getDiscountAmount).reversed())
                .collect(Collectors.toList());

        return BeanUtil.copyToList(couponList, AvailableCouponsResDTO.class);
    }

    /**
     * 使用优惠券
     *
     * @param couponUseReqDTO 使用优惠券参数
     * @return 使用结果
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouponUseResDTO use(CouponUseReqDTO couponUseReqDTO) {
        //1. 校验优惠券
        Coupon coupon = this.lambdaQuery()
                .eq(Coupon::getId, couponUseReqDTO.getId())
                .eq(Coupon::getUserId, UserContext.currentUserId())
                .eq(Coupon::getStatus, CouponStatusEnum.NO_USE.getStatus())
                .le(Coupon::getAmountCondition, couponUseReqDTO.getTotalAmount())
                .gt(Coupon::getValidityTime, LocalDateTime.now())
                .one();
        if (ObjectUtil.isEmpty(coupon)) {
            throw new ForbiddenOperationException("优惠券不存在或者已使用");
        }
        //2. 使用优惠券,并更新两表
        coupon.setStatus(CouponStatusEnum.USED.getStatus());
        coupon.setUseTime(LocalDateTime.now());
        coupon.setOrdersId(couponUseReqDTO.getOrdersId().toString());
        this.updateById(coupon);
        CouponWriteOff couponWriteOff = CouponWriteOff.builder()
                .couponId(coupon.getId())
                .userId(UserContext.currentUserId())
                .ordersId(couponUseReqDTO.getOrdersId())
                .activityId(coupon.getActivityId())
                .writeOffTime(LocalDateTime.now())
                .writeOffManPhone(coupon.getUserPhone())
                .writeOffManName(coupon.getUserName())
                .build();
        couponWriteOffService.save(couponWriteOff);
        //3. 优惠券使用后，返回优惠金额
        BigDecimal bigDecimal = CouponUtils.calDiscountAmount(coupon, couponUseReqDTO.getTotalAmount());
        CouponUseResDTO couponUseResDTO = new CouponUseResDTO();
        couponUseResDTO.setDiscountAmount(bigDecimal);
        return couponUseResDTO;
    }

    /**
     * 退回优惠券
     *
     * @param couponUseBackReqDTO 优惠券
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void useBack(CouponUseBackReqDTO couponUseBackReqDTO) {
        //1. 检查优惠券是否有核销记录，没有则不需要退回
        CouponWriteOff writeOff = couponWriteOffService.lambdaQuery()
                .eq(CouponWriteOff::getUserId, UserContext.currentUserId())
                .eq(CouponWriteOff::getOrdersId, couponUseBackReqDTO.getOrdersId())
                .one();
        if (ObjectUtil.isEmpty(writeOff)) {
            throw new ForbiddenOperationException("优惠券不存在或者未使用");
        }
        //2. 退回优惠券
        //2.1在优惠券退回表中添加记录
        CouponUseBack couponUseBack = new CouponUseBack();
        couponUseBack.setCouponId(writeOff.getCouponId());
        couponUseBack.setUserId(couponUseBackReqDTO.getUserId());
        couponUseBack.setUseBackTime(LocalDateTime.now());
        couponUseBack.setWriteOffTime(writeOff.getWriteOffTime());
        couponUseBackService.save(couponUseBack);
        //2.2 在优惠券表中修改状态
        Coupon coupon = this.getById(writeOff.getCouponId());
        Activity activity = activityService.getById(coupon.getActivityId());
        if (ObjectUtil.isEmpty(coupon)){
            throw new ForbiddenOperationException("优惠券不存在或者未使用");
        }
        CouponStatusEnum couponStatusEnum = coupon.getValidityTime().isAfter(LocalDateTime.now())
                ? CouponStatusEnum.NO_USE : CouponStatusEnum.INVALID;
        couponStatusEnum = activity.getStatus() == ActivityStatusEnum.VOIDED.getStatus()
                ? CouponStatusEnum.VOIDED : couponStatusEnum;
        boolean b = this.lambdaUpdate().eq(Coupon::getId, coupon.getId())
                .set(Coupon::getStatus, couponStatusEnum.getStatus())
                .set(Coupon::getUseTime, null)
                .set(Coupon::getOrdersId, null)
                .update();
        if (!b) {
            throw new ForbiddenOperationException("优惠券不存在或者未使用");
        }
        //3.删除优惠券核销表中的相关记录
        boolean b1 = couponWriteOffService.removeById(writeOff.getId());
        if (!b1) {
            throw new ForbiddenOperationException("优惠券不存在或者未使用");
        }

    }
}
