package com.jzo2o.foundations.controller.operation;

import com.jzo2o.common.model.PageResult;
import com.jzo2o.foundations.model.domain.Serve;
import com.jzo2o.foundations.model.dto.request.ServePageQueryReqDTO;
import com.jzo2o.foundations.model.dto.request.ServeUpsertReqDTO;
import com.jzo2o.foundations.model.dto.response.ServeResDTO;
import com.jzo2o.foundations.service.IServeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RestController("operationServeController")
@RequestMapping("/operation/serve")
@RequiredArgsConstructor
public class ServeController {
    private final IServeService serveService;
    /* *
     * 分页方法
     */
    @GetMapping("/page")
    public PageResult<ServeResDTO> page(ServePageQueryReqDTO servePageQueryReqDTO) {
        return serveService.pageByRegionId(servePageQueryReqDTO);
    }
    /* *
     * 在某个区域增加服务
     */
    @PostMapping("/batch")
    public void addServe(@RequestBody List<ServeUpsertReqDTO> serveUpsertReqDTOS) {
        serveService.addServe(serveUpsertReqDTOS);
    }
    /* *
     * 修改服务价格
     */
    @PutMapping("/{id}")
    public void update(@PathVariable Long id, BigDecimal price) {
        Serve serve = new Serve();
        serve.setId(id);
        serve.setPrice(price);
        serveService.updateById(serve);
    }
    /* *
     * 删除服务
     */
    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        serveService.deleteServeById(id);
    }
    /* *
     * 上架服务
     */
    @PutMapping("/onSale/{id}")
    public void sale(@PathVariable Long id) {
        serveService.onSale(id);
    }
    /* *
     * 下架服务
     */
    @PutMapping("/offSale/{id}")
    public void offSale(@PathVariable Long id) {
        serveService.offSale(id);
    }
    /* *
     * 设置热门服务
     */
    @PutMapping("/onHot/{id}")
    public void onHot(@PathVariable Long id) {
        Serve serve = new Serve();
        serve.setId(id);
        serve.setIsHot(1);
        serve.setHotTimeStamp(System.currentTimeMillis());
        serveService.updateById(serve);
    }
    /* *
     * 取消热门服务
     */
    @PutMapping("/offHot/{id}")
    public void offHot(@PathVariable Long id) {
        Serve serve = new Serve();
        serve.setId(id);
        serve.setIsHot(0);
        serveService.updateById(serve);
    }
}
