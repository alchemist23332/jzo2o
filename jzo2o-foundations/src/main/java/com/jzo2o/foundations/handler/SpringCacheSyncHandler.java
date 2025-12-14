package com.jzo2o.foundations.handler;

import com.jzo2o.api.foundations.dto.response.RegionSimpleResDTO;
import com.jzo2o.foundations.constants.RedisConstants;
import com.jzo2o.foundations.service.IRegionService;
import com.jzo2o.foundations.service.IServeService;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class SpringCacheSyncHandler {
    private final RedisTemplate redisTemplate;
    private final IRegionService regionService;
    private final IServeService serveService;

    @XxlJob("activeRegionCacheSync")
    public void activeRegionCacheSync(){
        log.info("开始同步已启用的区域缓存");
        //先删除后添加
        redisTemplate.delete("JZ_CACHE::ACTIVE_REGIONS");
        List<RegionSimpleResDTO> dtoList = regionService.queryActiveRegionListCache();
        log.info("开始同步区域下的服务列表缓存 和 同步热门服务列表");
        //先删除后添加
        dtoList.forEach(dto -> {
            Long id = dto.getId();
            redisTemplate.delete(RedisConstants.CacheName.SERVE_ICON + "::" + id);
            redisTemplate.delete(RedisConstants.CacheName.HOT_SERVE + "::" + id);
            serveService.firstPageServeList(id);
            serveService.queryHotServeItem(id);
        });

        log.info("同步完成");
    }
}
