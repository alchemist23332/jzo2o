package com.jzo2o.foundations.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.api.foundations.dto.response.ServeAggregationResDTO;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.common.utils.StringUtils;
import com.jzo2o.foundations.constants.RedisConstants;
import com.jzo2o.foundations.mapper.*;
import com.jzo2o.foundations.model.domain.*;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.request.ServeUpsertReqDTO;
import com.jzo2o.foundations.model.dto.response.*;
import com.jzo2o.foundations.service.IServeService;
import com.jzo2o.mysql.utils.PageHelperUtils;
import lombok.RequiredArgsConstructor;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.sort.SortOrder;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.codehaus.groovy.runtime.DefaultGroovyMethods.collect;

@Service
@RequiredArgsConstructor
public class ServeServiceImpl extends ServiceImpl<ServeMapper, Serve> implements IServeService {
    private final ServeItemMapper serveItemMapper;
    private final RegionMapper regionMapper;
    private final ServeTypeMapper serveTypeMapper;
    private final ServeSyncMapper serveSyncMapper;
    private final RestHighLevelClient client;
    /**
     * 服务分页查询
     *
     * @param servePageQueryReqDTO
     * @return
     */
    @Override
    public PageResult<ServeResDTO> pageByRegionId(ServePageQueryReqDTO servePageQueryReqDTO) {
        return PageHelperUtils.selectPage(servePageQueryReqDTO,
                ()->baseMapper.queryPageByRegionId(servePageQueryReqDTO.getRegionId()));
    }

    /**
     * 在某个区域增加服务
     *
     * @param serveUpsertReqDTOS
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addServe(List<ServeUpsertReqDTO> serveUpsertReqDTOS) {
        serveUpsertReqDTOS.forEach(dto -> {
            //检查这项服务是否存在或生效
            ServeItem serveItem = serveItemMapper.selectById(dto.getServeItemId());
            if(ObjectUtil.isEmpty(serveItem) || serveItem.getActiveStatus() != 2) {
                throw new RuntimeException("服务不存在或未生效");
            }
            //检查服务项是否在该区域已经添加
            Integer count = lambdaQuery().eq(Serve::getServeItemId, dto.getServeItemId())
                    .eq(Serve::getRegionId, dto.getRegionId())
                    .count();
            if(count > 0) {
                throw new ForbiddenOperationException("该服务项在该区域已经添加");
            }
            //封装服务项
            Serve serve = BeanUtil.toBean(dto, Serve.class);
            Region region = regionMapper.selectById(dto.getRegionId());
            serve.setCityCode(region.getCityCode());
            save(serve);
        });
    }

    /**
     * 根据id查询服务
     *
     * @param id
     * @return
     */
    @Override
    public void deleteServeById(Long id) {
        //查询服务是否为草稿
        Serve serve = getById(id);
        if(serve.getSaleStatus() != 0) {
            throw new ForbiddenOperationException("该服务已发布，不能删除");
        }
        removeById(id);
    }

    /**
     * 启用服务
     *
     * @param id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void onSale(Long id) {
        //查询服务是否已启用或者服务失效
        Serve serve = getById(id);
        if (ObjectUtil.isEmpty(serve) || serve.getSaleStatus() == 2) {
            throw new ForbiddenOperationException("该服务已启用");
        }
        ServeItem serveItem = serveItemMapper.selectById(serve.getServeItemId());
        if (ObjectUtil.isEmpty(serveItem) || serveItem.getActiveStatus() != 2) {
            throw new ForbiddenOperationException("该服务项未启用");
        }
        serve.setSaleStatus(2);
        updateById(serve);

        //添加同步表数据
        addServeSync(id);
    }


    /**
     * 停用服务
     *
     * @param id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offSale(Long id) {
        //查询服务是否正在上架
        Serve serve = getById(id);
        if (ObjectUtil.isEmpty(serve) || serve.getSaleStatus() == 1 || serve.getSaleStatus() == 0) {
            throw new ForbiddenOperationException("该服务已下架或未启用");
        }
        serve.setSaleStatus(1);
        updateById(serve);
        //添加同步表数据
        serveSyncMapper.deleteById(id);
    }

    /**
     * 查询首页信息
     *
     * @param regionId
     * @return
     */
    @Override
    @Caching(
            cacheable = {
                    @Cacheable(value = RedisConstants.CacheName.SERVE_ICON,
                            key = "#regionId",
                            unless = "#result.size() > 0",
                            cacheManager = RedisConstants.CacheManager.THIRTY_MINUTES),
                    @Cacheable(value = RedisConstants.CacheName.SERVE_ICON,
                            key = "#regionId",
                            unless = "#result.isEmpty()",
                            cacheManager = RedisConstants.CacheManager.FOREVER)
            }
    )
    public List<ServeCategoryResDTO> firstPageServeList(Long regionId) {
        //查询该区域是否启用
        Region region = regionMapper.selectById(regionId);
        if (ObjectUtil.isEmpty(region) || region.getActiveStatus() != 2) {
            return Collections.emptyList();
        }
        //查询该区域启用的服务项目与服务类型
        List<ServeCategoryResDTO> serveList = baseMapper.queryActiveServeItemCategory(regionId);
        //截取前两个种类的服务项目
        List<ServeCategoryResDTO> dtoList = serveList.stream().limit(2).collect(Collectors.toList());
        //截取前四个服务项
        dtoList.forEach(dto -> {
            dto.setServeResDTOList(dto.getServeResDTOList().stream().limit(4).collect(Collectors.toList()));
        });
        return dtoList;
    }

    /**
     * 查询上架且正在热门的服务项目
     *
     * @param regionId
     * @return
     */
    @Override
    @Caching(
            cacheable = {
                    @Cacheable(value = RedisConstants.CacheName.HOT_SERVE,
                            key = "#regionId",
                            unless = "#result.size() > 0",
                            cacheManager = RedisConstants.CacheManager.THIRTY_MINUTES),
                    @Cacheable(value = RedisConstants.CacheName.HOT_SERVE,
                            key = "#regionId",
                            unless = "#result.isEmpty()",
                            cacheManager = RedisConstants.CacheManager.FOREVER
                    )
            }
    )
    public List<ServeAggregationSimpleResDTO> queryHotServeItem(Long regionId) {
        //查询该区域是否启用
        Region region = regionMapper.selectById(regionId);
        if (ObjectUtil.isEmpty(region) || region.getActiveStatus() != 2) {
            return Collections.emptyList();
        }
        return baseMapper.queryHotServeItem(regionId);
    }

    /**
     * 根据id查询服务
     *
     * @param id
     * @return
     */
    @Override
    public ServeAggregationSimpleResDTO findById(Long id) {
        Serve serve = baseMapper.selectById(id);
        if(ObjectUtil.isEmpty(serve) || serve.getSaleStatus() != 2) {
            throw new ForbiddenOperationException("该服务不存在或未上架");
        }
        ServeItem serveItem = serveItemMapper.selectById(serve.getServeItemId());
        if(ObjectUtil.isEmpty(serveItem) || serveItem.getActiveStatus() != 2){
            throw new ForbiddenOperationException("该服务项不存在或未启用");
        }
        //将两部分内容组装成返回结果
        ServeAggregationSimpleResDTO dto = BeanUtil.toBean(serve, ServeAggregationSimpleResDTO.class);
        dto.setServeItemName(serveItem.getName());
        dto.setServeItemImg(serveItem.getImg());
        dto.setDetailImg(serveItem.getDetailImg());
        dto.setUnit(serveItem.getUnit());

        return dto;

    }

    /**
     * 查询当前区域下上架服务对应的分类
     *
     * @param regionId
     * @return
     */
    @Override
    public List<ServeAggregationTypeSimpleResDTO> serveTypeList(Long regionId) {
        //查询该区域是否启用
        Region region = regionMapper.selectById(regionId);
        if (ObjectUtil.isEmpty(region) || region.getActiveStatus() != 2) {
            return Collections.emptyList();
        }
        return baseMapper.serveTypeList(regionId);
    }

    /**
     * 搜索服务
     *
     * @param cityCode
     * @param keyword
     * @param serveTypeId
     * @return
     */
    @Override
    public List<ServeSimpleResDTO> search(String cityCode, String keyword, Long serveTypeId) {
        SearchRequest request = new SearchRequest("serve_aggregation");
        BoolQueryBuilder bool = QueryBuilders.boolQuery();
        bool.must(QueryBuilders.termQuery("city_code", cityCode));
        if (StringUtils.isNotEmpty(keyword)) {
            bool.must(QueryBuilders.multiMatchQuery(keyword, "serve_item_name","serve_type_name"));
        }
        if (serveTypeId != null) {
            bool.must(QueryBuilders.termQuery("serve_type_id", serveTypeId));
        }
        request.source().query(bool);
        request.source().sort("serve_item_sort_num", SortOrder.ASC);//排序
        SearchResponse response = null;
        try {
            response = client.search(request, RequestOptions.DEFAULT);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if (response.getHits().getTotalHits().value == 0) {
            return Collections.emptyList();
        }
        return Arrays.stream(response.getHits().getHits()).map(hit ->
                JSONUtil.toBean(hit.getSourceAsString(), ServeSimpleResDTO.class)
        ).collect(Collectors.toList());
    }

    private void addServeSync(Long serveId) {
        //服务信息
        Serve serve = baseMapper.selectById(serveId);
        //区域信息
        Region region = regionMapper.selectById(serve.getRegionId());
        //服务项信息
        ServeItem serveItem = serveItemMapper.selectById(serve.getServeItemId());
        //服务类型
        ServeType serveType = serveTypeMapper.selectById(serveItem.getServeTypeId());

        ServeSync serveSync = new ServeSync();
        serveSync.setServeTypeId(serveType.getId());
        serveSync.setServeTypeName(serveType.getName());
        serveSync.setServeTypeIcon(serveType.getServeTypeIcon());
        serveSync.setServeTypeImg(serveType.getImg());
        serveSync.setServeTypeSortNum(serveType.getSortNum());

        serveSync.setServeItemId(serveItem.getId());
        serveSync.setServeItemIcon(serveItem.getServeItemIcon());
        serveSync.setServeItemName(serveItem.getName());
        serveSync.setServeItemImg(serveItem.getImg());
        serveSync.setServeItemSortNum(serveItem.getSortNum());
        serveSync.setUnit(serveItem.getUnit());
        serveSync.setDetailImg(serveItem.getDetailImg());
        serveSync.setPrice(serve.getPrice());

        serveSync.setCityCode(region.getCityCode());
        serveSync.setId(serve.getId());
        serveSync.setIsHot(serve.getIsHot());
        serveSyncMapper.insert(serveSync);
    }

    @Override
    public ServeAggregationResDTO findServeDetailById(Long id) {
        return baseMapper.findServeDetailById(id);
    }
}
