package com.jzo2o.foundations.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.common.expcetions.ForbiddenOperationException;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.foundations.mapper.RegionMapper;
import com.jzo2o.foundations.mapper.ServeItemMapper;
import com.jzo2o.foundations.mapper.ServeMapper;
import com.jzo2o.foundations.model.domain.Region;
import com.jzo2o.foundations.model.domain.Serve;
import com.jzo2o.foundations.model.domain.ServeItem;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.request.ServeUpsertReqDTO;
import com.jzo2o.foundations.model.dto.response.ServeResDTO;
import com.jzo2o.foundations.service.IServeService;
import com.jzo2o.mysql.utils.PageHelperUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ServeServiceImpl extends ServiceImpl<ServeMapper, Serve> implements IServeService {
    private final ServeItemMapper serveItemMapper;
    private final RegionMapper regionMapper;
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
    }

    /**
     * 停用服务
     *
     * @param id
     */
    @Override
    public void offSale(Long id) {
        //查询服务是否正在上架
        Serve serve = getById(id);
        if (ObjectUtil.isEmpty(serve) || serve.getSaleStatus() == 1 || serve.getSaleStatus() == 0) {
            throw new ForbiddenOperationException("该服务已下架或未启用");
        }
        serve.setSaleStatus(1);
        updateById(serve);
    }


}
