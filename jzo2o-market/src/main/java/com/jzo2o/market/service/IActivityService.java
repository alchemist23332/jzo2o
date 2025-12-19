package com.jzo2o.market.service;

import com.jzo2o.common.model.PageResult;
import com.jzo2o.market.model.domain.Activity;
import com.baomidou.mybatisplus.extension.service.IService;
import com.jzo2o.market.model.dto.request.ActivityQueryForPageReqDTO;
import com.jzo2o.market.model.dto.request.ActivitySaveReqDTO;
import com.jzo2o.market.model.dto.response.ActivityInfoResDTO;
import com.jzo2o.market.model.dto.response.SeizeCouponInfoResDTO;

import java.util.List;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author itcast
 * @since 2023-09-16
 */
public interface IActivityService extends IService<Activity> {


    /**
     * 添加或修改活动
     *
     * @param dto
     */
    void saveOrUpdateActivity(ActivitySaveReqDTO dto);

    /**
     * 查询活动列表
     *
     * @param dto
     * @return
     */
    PageResult<ActivityInfoResDTO> findByPage(ActivityQueryForPageReqDTO dto);

    /**
     * 根据id查询活动
     *
     * @param id
     * @return
     */
    ActivityInfoResDTO findById(Long id);

    /**
     * 撤销活动
     *
     * @param id
     */
    void revoke(Long id);

    /**
     * 活动状态变更任务
     */
    void updateStatus();

    /**
     * 预热活动
     */
    void preHeat();

    /**
     * 用户端抢券列表分页查询活动信息
     *
     * @param tabType
     * @return
     */
    List<SeizeCouponInfoResDTO> queryForListFromCache(Integer tabType);

    /**
     * 从缓存中获取活动信息
     *
     * @param id 活动id
     * @return 活动信息
     */
    ActivityInfoResDTO getActivityInfoByIdFromCache(Long id);
}
