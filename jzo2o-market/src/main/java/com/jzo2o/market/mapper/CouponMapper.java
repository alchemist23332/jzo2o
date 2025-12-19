package com.jzo2o.market.mapper;

import com.jzo2o.market.model.domain.Coupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jzo2o.market.model.dto.response.CountResDTO;

import java.util.List;

/**
 * <p>
 *  Mapper 接口
 * </p>
 *
 * @author itcast
 * @since 2023-09-16
 */
public interface CouponMapper extends BaseMapper<Coupon> {

    /**
     * 统计活动领取数量
     *
     * @param idList 活动id列表
     * @return 领取数量列表
     */
    List<CountResDTO> countActivityNum(List<Long> idList);
}
