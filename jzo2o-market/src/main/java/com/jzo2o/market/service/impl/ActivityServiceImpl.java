package com.jzo2o.market.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.common.expcetions.BadRequestException;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.common.utils.*;
import com.jzo2o.market.constants.RedisConstants;
import com.jzo2o.market.constants.TabTypeConstants;
import com.jzo2o.market.enums.ActivityStatusEnum;
import com.jzo2o.market.enums.CouponStatusEnum;
import com.jzo2o.market.mapper.ActivityMapper;
import com.jzo2o.market.mapper.CouponMapper;
import com.jzo2o.market.mapper.CouponWriteOffMapper;
import com.jzo2o.market.model.domain.Activity;
import com.jzo2o.market.model.domain.Coupon;
import com.jzo2o.market.model.dto.request.ActivityQueryForPageReqDTO;
import com.jzo2o.market.model.dto.request.ActivitySaveReqDTO;
import com.jzo2o.market.model.dto.response.ActivityInfoResDTO;
import com.jzo2o.market.model.dto.response.CountResDTO;
import com.jzo2o.market.model.dto.response.SeizeCouponInfoResDTO;
import com.jzo2o.market.service.IActivityService;
import com.jzo2o.market.service.ICouponService;
import com.jzo2o.market.service.ICouponWriteOffService;
import com.jzo2o.mysql.utils.PageUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.jzo2o.market.constants.RedisConstants.RedisKey.*;
import static com.jzo2o.market.enums.ActivityStatusEnum.*;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author itcast
 * @since 2023-09-16
 */
@Service
public class ActivityServiceImpl extends ServiceImpl<ActivityMapper, Activity> implements IActivityService {
    private static final int MILLION = 1000000;
    private static final String ACTIVITY_LIST_CACHE_KEY = "activity:list";

    @Resource
    private RedisTemplate redisTemplate;

    @Resource
    private ICouponService couponService;

    @Resource
    private ICouponWriteOffService couponWriteOffService;

    @Autowired
    private CouponMapper couponMapper;
    @Autowired
    private CouponWriteOffMapper couponWriteOffMapper;

    @Resource(name = "activityListCache")
    private Cache<String, List<SeizeCouponInfoResDTO>> activityListCache;

    @Resource(name = "activityInfoCache")
    private Cache<Long, ActivityInfoResDTO> activityInfoCache;


    /**
     * 添加或修改活动
     *
     * @param dto
     */
    @Override
    public void saveOrUpdateActivity(ActivitySaveReqDTO dto) {
        //参数校验
        dto.check();
        Activity activity = BeanUtil.toBean(dto, Activity.class);
        activity.setStatus(NO_DISTRIBUTE.getStatus());
        activity.setStockNum(activity.getTotalNum());
        saveOrUpdate(activity);
    }

    /**
     * 查询活动列表
     *
     * @param dto
     * @return
     */
    @Override
    public PageResult<ActivityInfoResDTO> findByPage(ActivityQueryForPageReqDTO dto) {
        //构建分页对象
        Page<Activity> page = PageUtils.parsePageQuery(dto, Activity.class);
        page = page(page, new LambdaQueryWrapper<Activity>()
                .eq(dto.getStatus() != null, Activity::getStatus, dto.getStatus())
                .eq(dto.getId() != null, Activity::getId, dto.getId())
                .eq(dto.getType() != null, Activity::getType, dto.getType())
                .like(StringUtils.isNotEmpty(dto.getName()),Activity::getName, dto.getName()));
        if (CollectionUtil.isEmpty(page.getRecords())){
            return new PageResult<ActivityInfoResDTO>(0L, 0L, List.of());
        }
        //转换类型
        List<ActivityInfoResDTO> list = page.getRecords().stream().map(item -> {
            ActivityInfoResDTO bean = BeanUtil.toBean(item, ActivityInfoResDTO.class);
            return bean;
        }).collect(Collectors.toList());
        //提前查询本页所有活动id对应的优惠券领取数量, 封装到一个Map<活动id,优惠券领取数量>集合中备用
        List<Long> idList = list.stream().map(ActivityInfoResDTO::getId).collect(Collectors.toList());
        List<CountResDTO> countList = couponMapper.countActivityNum(idList);
        Map<Long, Integer> countMap = countList.stream().collect(Collectors.toMap(CountResDTO::getActivityId, CountResDTO::getNum));
        //提前查询本页所有活动id对应的优惠券核销数量, 封装到一个Map<活动id,优惠券核销数量>集合中备用
        List<CountResDTO> writeOffList = couponWriteOffMapper.countActivityNum(idList);
        Map<Long, Integer> writeOffMap = writeOffList.stream().collect(Collectors.toMap(CountResDTO::getActivityId, CountResDTO::getNum));
        //封装数据
        list.forEach(item -> {
            item.setReceiveNum(countMap.getOrDefault(item.getId(), 0));
            item.setWriteOffNum(writeOffMap.getOrDefault(item.getId(), 0));
        });
        return new PageResult<>(page.getPages(),page.getTotal(), list);
    }

    /**
     * 根据id查询活动
     *
     * @param id
     * @return
     */
    @Override
    public ActivityInfoResDTO findById(Long id) {
        Activity activity = getById(id);
        if (ObjectUtils.isEmpty(activity)) {
            throw new ForbiddenOperationException("活动不存在");
        }
        ActivityInfoResDTO dto = BeanUtil.toBean(activity, ActivityInfoResDTO.class);
        List<CountResDTO> counted = couponMapper.countActivityNum(Arrays.asList(id));
        if (CollectionUtil.isNotEmpty(counted)) {
            dto.setReceiveNum(counted.get(0).getNum());
        }else {
            dto.setReceiveNum(0);
        }
        List<CountResDTO> writeOffed = couponWriteOffMapper.countActivityNum(Arrays.asList(id));
        if (CollectionUtil.isNotEmpty(writeOffed)) {
            dto.setWriteOffNum(writeOffed.get(0).getNum());
        }else {
            dto.setWriteOffNum(0);
        }
        return dto;
    }

    /**
     * 撤销活动
     *
     * @param id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(Long id) {
        //查询活动是否存在且处于待发布或生效状态
        Activity activity = getById(id);
        if (ObjectUtils.isEmpty(activity) || !activity.getStatus().equals(NO_DISTRIBUTE.getStatus())
                && !activity.getStatus().equals(DISTRIBUTING.getStatus())) {
            throw new ForbiddenOperationException("活动不存在或状态异常");
        }
        activity.setStatus(VOIDED.getStatus());
        updateById(activity);
        //更新已被领取但未使用的优惠券的领取状态
        couponService.lambdaUpdate()
                .eq(Coupon::getActivityId, id)
                .eq(Coupon::getStatus, CouponStatusEnum.NO_USE.getStatus())
                .set(Coupon::getStatus, CouponStatusEnum.VOIDED.getStatus())
                .update();
    }

    /**
     * 定时活动状态变更任务
     */
    @Override
    public void updateStatus() {
        // 更新处于活动时间的活动状态
        lambdaUpdate().eq(Activity::getStatus, NO_DISTRIBUTE.getStatus())
                .le(Activity::getDistributeStartTime, LocalDateTime.now())
                .ge(Activity::getDistributeEndTime, LocalDateTime.now())
                .set(Activity::getStatus, DISTRIBUTING.getStatus())
                .update();
        // 更新已过期的活动状态
        lambdaUpdate().in(Activity::getStatus, DISTRIBUTING.getStatus(), NO_DISTRIBUTE.getStatus())
                .le(Activity::getDistributeEndTime, LocalDateTime.now())
                .set(Activity::getStatus, VOIDED.getStatus())
                .update();
    }

    /**
     * 预热活动
     */
    @Override
    public void preHeat() {
        // 查询所有符合条件的活动
        List<Activity> activityList = lambdaQuery().in(Activity::getStatus, NO_DISTRIBUTE.getStatus(), DISTRIBUTING.getStatus())
                .lt(Activity::getDistributeStartTime, LocalDateTime.now().plusMonths(1))
                .orderByAsc(Activity::getDistributeStartTime)
                .list();
        if (CollectionUtil.isEmpty(activityList)) {
            activityList = new ArrayList<>();
        }
        List<SeizeCouponInfoResDTO> list = BeanUtil.copyToList(activityList, SeizeCouponInfoResDTO.class);
        redisTemplate.opsForValue().set(ACTIVITY_CACHE_LIST,JsonUtils.toJsonStr(list));
        activityListCache.put(ACTIVITY_LIST_CACHE_KEY, list);
        activityInfoCache.invalidateAll();
        // 到Redis中同步库存相关信息
//        对于待生效的活动更新库存
        list.stream().filter(item -> item.getStatus().equals(NO_DISTRIBUTE.getStatus())).forEach(
                item -> {
                    //更新库存
                    redisTemplate.opsForHash().put(String.format(COUPON_RESOURCE_STOCK, item.getId() % 10),
                            item.getId(), item.getStockNum());
                }
        );
        // 对于已生效的活动如果库存已经同步则不再同步
        list.stream().filter(item -> item.getStatus().equals(DISTRIBUTING.getStatus())).forEach(
                item ->{
                    redisTemplate.opsForHash().putIfAbsent(String.format(COUPON_RESOURCE_STOCK, item.getId() % 10),
                            item.getId(), item.getStockNum());
                }
        );
    }

    /**
     * 用户端抢券列表分页查询活动信息
     *
     * @param tabType
     * @return
     */
    @Override
    public List<SeizeCouponInfoResDTO> queryForListFromCache(Integer tabType) {
        List<SeizeCouponInfoResDTO> list = activityListCache.getIfPresent(ACTIVITY_LIST_CACHE_KEY);
        if (CollectionUtil.isEmpty(list)) {
            String object = (String) redisTemplate.opsForValue().get(ACTIVITY_CACHE_LIST);
            list = JsonUtils.toList(object, SeizeCouponInfoResDTO.class);
            if (!CollectionUtil.isEmpty(list)) {
                activityListCache.put(ACTIVITY_LIST_CACHE_KEY, list);
            }
        }
        if (CollectionUtil.isEmpty(list)) {
            return List.of();
        }
        return list.stream().filter(item -> {
            int status = getStatus(item.getDistributeStartTime(), item.getDistributeEndTime(), item.getStatus());
            if (tabType == 1) {
                return status == DISTRIBUTING.getStatus();
            } else {
                return status == NO_DISTRIBUTE.getStatus();
            }
        }).map(item -> {
            SeizeCouponInfoResDTO copy = BeanUtil.toBean(item, SeizeCouponInfoResDTO.class);
            copy.setRemainNum(copy.getStockNum());
            return copy;
        }).collect(Collectors.toList());
    }
    /**
     * 根据活动的目前状态、开始、结束时间 对比当前时间来获取到活动的真实状态
     * 1. 状态在待生效, 但是 活动开始时间 <=当前时间 < 活动结束时间  真实状态应该是 进行中
     * 2. 状态在待生效, 但是 活动结束时间 < 当前时间               真实状态应该是 已结束
     * 3. 状态在进行中, 但是 活动结束时间 < 当前时间               真实状态应该是 已结束
     * 4. 其它情况, 当前状态就是真实状态
     *
     * @param distributeStartTime 活动开始时间
     * @param distributeEndTime   活动结束时间
     * @param status              当前状态
     * @return 活动的真实状态
     */
    private int getStatus(LocalDateTime distributeStartTime, LocalDateTime distributeEndTime, Integer status) {
        if (NO_DISTRIBUTE.getStatus() == status && distributeStartTime.isBefore(DateUtils.now()) && distributeEndTime.isAfter(LocalDateTime.now())) {
            //状态在待生效, 但是 活动开始时间<=当前时间<活动结束时间  真实状态应该是 进行中
            return DISTRIBUTING.getStatus();
        } else if (NO_DISTRIBUTE.getStatus() == status && distributeEndTime.isBefore(LocalDateTime.now())) {
            //状态在待生效, 但是 活动结束时间 < 当前时间   真实状态应该是 已结束
            return LOSE_EFFICACY.getStatus();
        } else if (DISTRIBUTING.getStatus() == status && distributeEndTime.isBefore(LocalDateTime.now())) {
            //状态在进行中, 但是 活动结束时间 < 当前时间   真实状态应该是 已结束
            return LOSE_EFFICACY.getStatus();
        }
        return status;
    }

    /**
     * 从缓存中获取活动信息
     *
     * @param id 活动id
     * @return 活动信息
     */
    @Override
    public ActivityInfoResDTO getActivityInfoByIdFromCache(Long id) {
        ActivityInfoResDTO cached = activityInfoCache.getIfPresent(id);
        if (cached != null) {
            return cached;
        }
        //1. 缓存中获取活动信息
        String jsonString = (String) redisTemplate.opsForValue().get(ACTIVITY_CACHE_LIST);
        if (StringUtils.isEmpty(jsonString)) {
            return null;
        }

        //2. 字符串转换为集合
        List<ActivityInfoResDTO> activityInfoResDTOList = JSONUtil.toList(jsonString, ActivityInfoResDTO.class);
        if (CollUtil.isEmpty(activityInfoResDTOList)) {
            return null;
        }

        //3. 过滤出指定id的活动
        ActivityInfoResDTO result = activityInfoResDTOList.stream()
                .filter(e -> e.getId().equals(id))
                .findFirst().orElse(null);
        if (result != null) {
            activityInfoCache.put(id, result);
        }
        return result;
    }
}
