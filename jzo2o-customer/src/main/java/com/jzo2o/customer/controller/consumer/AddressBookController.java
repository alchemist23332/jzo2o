package com.jzo2o.customer.controller.consumer;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.collection.CollectionUtil;
import com.jzo2o.api.customer.dto.response.AddressBookResDTO;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.common.utils.BeanUtils;
import com.jzo2o.common.utils.CollUtils;
import com.jzo2o.customer.model.domain.AddressBook;
import com.jzo2o.customer.model.dto.request.AddressBookPageQueryReqDTO;
import com.jzo2o.customer.model.dto.request.AddressBookUpsertReqDTO;
import com.jzo2o.customer.service.IAddressBookService;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;


@RestController("consumerAddressBookController")
@RequestMapping("/consumer/address-book")
@RequiredArgsConstructor
public class AddressBookController {
    private final IAddressBookService addressBookService;
    /**
     * 查询用户默认地址值
     */
    @GetMapping("/defaultAddress")
    @ApiOperation("查询用户默认地址值")
    public AddressBookResDTO findDefaultAddress(){
        return addressBookService.findDefaultAddress();
    }

    /**
     * 新增地址
     */
    @PostMapping
    @ApiOperation("新增地址")
    public void add(@RequestBody AddressBookUpsertReqDTO reqDTO){
        addressBookService.addNewAddress(reqDTO);
    }
    /**
     * 分页查询用户全部地址
     */
    @GetMapping("/page")
    @ApiOperation("查询用户全部地址")
    public PageResult<AddressBookResDTO> addressList(AddressBookPageQueryReqDTO reqDTO){
        return addressBookService.addressList(reqDTO);
    }
    /**
     * 根据地址id查询详情
     */
    @GetMapping("/{id}")
    @ApiOperation("根据地址id查询详情")
    public AddressBookResDTO getById(@PathVariable Long id){
        AddressBook book = addressBookService.getById(id);
        return BeanUtils.toBean(book, AddressBookResDTO.class);
    }
    /**
     * 根据地址id修改地址
     */
    @PutMapping("/{id}")
    @ApiOperation("根据地址id修改地址")
    public void updateAddress(@PathVariable Long id, @RequestBody AddressBookUpsertReqDTO reqDTO){
        addressBookService.updateAddress(id, reqDTO);
    }
    /**
     * 根据地址id删除地址
     */
    @DeleteMapping("/batch")
    @ApiOperation("根据地址id删除地址")
    public void delete(@RequestBody String[] ids){
        addressBookService.removeByIds(CollectionUtil.toList(ids));
    }
    /**
     * 根据地址id设置默认地址
     */
    @PutMapping("/default")
    @ApiOperation("根据地址id设置默认地址")
    public void setDefault(Integer flag, Long id){
        addressBookService.updateDefaultAddress(flag, id);
    }
}
