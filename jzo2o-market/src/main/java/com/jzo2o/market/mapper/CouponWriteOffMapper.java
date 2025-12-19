package com.jzo2o.market.mapper;

import com.jzo2o.market.model.domain.CouponWriteOff;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jzo2o.market.model.dto.response.CountResDTO;

import java.util.List;

/**
 * <p>
 * 优惠券核销表 Mapper 接口
 * </p>
 *
 * @author itcast
 * @since 2023-09-22
 */
public interface CouponWriteOffMapper extends BaseMapper<CouponWriteOff> {

    /**
     * 统计活动领取数量
     *
     * @param idList 活动id集合
     * @return 领取数量集合
     */
    List<CountResDTO> countActivityNum(List<Long> idList);
}
