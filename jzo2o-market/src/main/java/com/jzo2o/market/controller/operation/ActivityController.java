package com.jzo2o.market.controller.operation;

import com.jzo2o.common.model.PageResult;
import com.jzo2o.market.model.dto.request.ActivityQueryForPageReqDTO;
import com.jzo2o.market.model.dto.request.ActivitySaveReqDTO;
import com.jzo2o.market.model.dto.response.ActivityInfoResDTO;
import com.jzo2o.market.service.IActivityService;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController("operationActivityController")
@RequestMapping("/operation/activity")
public class ActivityController {
    @Autowired
    private IActivityService activityService;

    /**
     * 保存或更新活动
     *
     * @param dto
     */
    @PostMapping("/save")
    @ApiOperation("保存或更新活动")
    public void saveOrUpdate(@RequestBody ActivitySaveReqDTO dto) {
        activityService.saveOrUpdateActivity(dto);
    }
    /**
     * 运营端分页查询活动
     *
     * @param dto
     * @return
     */

    @ApiOperation("运营端分页查询活动")
    @GetMapping("/page")
    public PageResult<ActivityInfoResDTO> findByPage(ActivityQueryForPageReqDTO dto) {
        return activityService.findByPage(dto);
    }
    /**
     * 查询活动详情
     *
     * @param id
     */
    @GetMapping("/{id}")
    @ApiOperation("查询活动详情")
    public ActivityInfoResDTO findById(@PathVariable Long id) {
        return activityService.findById(id);
    }

    /**
     * 活动撤销
     *
     * @param id
     */
    @ApiOperation("活动撤销")
    @PostMapping("/revoke/{id}")
    public void revoke(@PathVariable("id") Long id) {
        activityService.revoke(id);
    }
}
