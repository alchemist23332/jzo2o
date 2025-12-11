package com.jzo2o.foundations.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.foundations.model.domain.Serve;
import com.jzo2o.foundations.model.domain.ServeItem;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.request.ServeUpsertReqDTO;
import com.jzo2o.foundations.model.dto.response.ServeResDTO;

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


}
