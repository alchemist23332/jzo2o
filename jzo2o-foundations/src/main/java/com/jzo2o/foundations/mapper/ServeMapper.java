package com.jzo2o.foundations.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.jzo2o.api.foundations.dto.response.ServeAggregationResDTO;
import com.jzo2o.foundations.model.domain.Serve;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.response.ServeAggregationSimpleResDTO;
import com.jzo2o.foundations.model.dto.response.ServeAggregationTypeSimpleResDTO;
import com.jzo2o.foundations.model.dto.response.ServeCategoryResDTO;
import com.jzo2o.foundations.model.dto.response.ServeResDTO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * Mapper 接口
 * </p>
 *
 * @author itcast
 * @since 2023-07-03
 */
public interface ServeMapper extends BaseMapper<Serve> {
    /**
     * 服务分页查询
     *
     * @param regionId
     * @return
     */
    List<ServeResDTO> queryPageByRegionId(Long regionId);

    /**
     * 查询服务类型与服务项
     *
     * @param regionId
     * @return
     */
    List<ServeCategoryResDTO> queryActiveServeItemCategory(Long regionId);

    /**
     * 查询上架且正在热门的服务项目
     *
     * @param regionId
     * @return
     */
    List<ServeAggregationSimpleResDTO> queryHotServeItem(Long regionId);


    /**
     * 查询服务聚合信息
     *
     * @param regionId
     * @return
     */
    List<ServeAggregationTypeSimpleResDTO> serveTypeList(Long regionId);

    /**
     * 查询服务详情
     *
     * @param id
     * @return
     */
    ServeAggregationResDTO findServeDetailById(Long id);
}
