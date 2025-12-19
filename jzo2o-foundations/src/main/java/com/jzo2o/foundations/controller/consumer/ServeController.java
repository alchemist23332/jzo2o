package com.jzo2o.foundations.controller.consumer;

import com.jzo2o.foundations.model.dto.response.ServeAggregationSimpleResDTO;
import com.jzo2o.foundations.model.dto.response.ServeAggregationTypeSimpleResDTO;
import com.jzo2o.foundations.model.dto.response.ServeCategoryResDTO;
import com.jzo2o.foundations.model.dto.response.ServeSimpleResDTO;
import com.jzo2o.foundations.service.IServeService;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController("consumerServeController")
@RequestMapping("/customer/serve")
@RequiredArgsConstructor
public class ServeController{
    private final IServeService serveService;

    /**
     * 查询首页信息
     *
     * @param regionId
     * @return
     */
    @GetMapping("/firstPageServeList")
    public List<ServeCategoryResDTO> firstPageServeList(Long regionId) {
        return serveService.firstPageServeList(regionId);
    }
    /**
     * 查询上架且正在热门的服务项目
     *
     * @param regionId
     * @return
     */
    @GetMapping("/hotServeList")
    public List<ServeAggregationSimpleResDTO> queryHotServeItem(Long regionId) {
        return serveService.queryHotServeItem(regionId);
    }

    /**
     * 根据id查询服务详情
     *
     * @param id
     * @return
     */
    @GetMapping("/{id}")
    public ServeAggregationSimpleResDTO findById(@PathVariable Long id) {
        return serveService.findById(id);
    }

    /**
     * 查询当前区域下上架服务对应的分类
     *
     * @param regionId
     * @return
     */
    @GetMapping("/serveTypeList")
    @ApiOperation("查询当前区域下上架服务对应的分类")
    public List<ServeAggregationTypeSimpleResDTO> serveTypeList(Long regionId) {
        return serveService.serveTypeList(regionId);
    }

    /**
     * 搜索服务
     *
     * @param
     */
    @GetMapping("/search")
    public List<ServeSimpleResDTO> search(String cityCode, String keyword, Long serveTypeId) throws IOException {
        return serveService.search(cityCode, keyword, serveTypeId);
    }
}
