package com.jzo2o.foundations.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.jzo2o.api.foundations.dto.response.ServeAggregationResDTO;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.foundations.model.domain.Serve;
import com.jzo2o.foundations.model.domain.ServeItem;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.request.ServeUpsertReqDTO;
import com.jzo2o.foundations.model.dto.response.*;

import java.io.IOException;
import java.util.List;

public interface IServeService extends IService<Serve> {
    PageResult<ServeResDTO> pageByRegionId(ServePageQueryReqDTO servePageQueryReqDTO);

    /**
     * 在某个区域增加服务
     *
     * @param serveUpsertReqDTOS
     */
    void addServe(List<ServeUpsertReqDTO> serveUpsertReqDTOS);

    /**
     * 根据id查询服务
     *
     * @param id
     * @return
     */
    void deleteServeById(Long id);

    /**
     * 启用服务
     *
     * @param id
     */
    void onSale(Long id);

    /**
     * 停用服务
     *
     * @param id
     */
    void offSale(Long id);


    /**
     * 查询首页信息
     *
     * @param regionId
     * @return
     */
    List<ServeCategoryResDTO> firstPageServeList(Long regionId);

    /**
     * 查询上架且正在热门的服务项目
     *
     * @param regionId
     * @return
     */
    List<ServeAggregationSimpleResDTO> queryHotServeItem(Long regionId);

    /**
     * 根据id查询服务
     *
     * @param id
     * @return
     */
    ServeAggregationSimpleResDTO findById(Long id);

    /**
     * 查询当前区域下上架服务对应的分类
     *
     * @param regionId
     * @return
     */
    List<ServeAggregationTypeSimpleResDTO> serveTypeList(Long regionId);

    /**
     * 搜索服务
     *
     * @param cityCode
     * @param keyword
     * @param serveTypeId
     * @return
     */
    List<ServeSimpleResDTO> search(String cityCode, String keyword, Long serveTypeId) throws IOException;

    /**
     * 查询服务详情
     *
     * @param id
     * @return
     */
    ServeAggregationResDTO findServeDetailById(Long id);
}
