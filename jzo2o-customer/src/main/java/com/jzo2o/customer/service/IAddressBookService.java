package com.jzo2o.customer.service;

import com.jzo2o.api.customer.dto.response.AddressBookResDTO;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.customer.model.domain.AddressBook;
import com.jzo2o.customer.model.dto.request.AddressBookPageQueryReqDTO;
import com.jzo2o.customer.model.dto.request.AddressBookUpsertReqDTO;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 地址薄 服务类
 * </p>
 *
 * @author itcast
 * @since 2023-07-06
 */
public interface IAddressBookService extends IService<AddressBook> {

    /**
     * 根据用户id和城市编码获取地址
     *
     * @param userId 用户id
     * @param cityCode 城市编码
     * @return 地址编码
     */
    List<AddressBookResDTO> getByUserIdAndCity(Long userId, String cityCode);

    /**
     * 查询查询用户默认地址值
     *
     * @param
     * @return addressBookPageQueryReqDTO
     */
    AddressBookResDTO findDefaultAddress();

    /**
     * 新增地址
     *
     * @param reqDTO
     */
    void addNewAddress(AddressBookUpsertReqDTO reqDTO);

    /**
     * 分页查询用户全部地址
     *
     * @return
     */
    PageResult<AddressBookResDTO> addressList(AddressBookPageQueryReqDTO reqDTO);


    /**
     * 修改地址
     *
     * @param id
     * @param reqDTO
     */
    void updateAddress(Long id, AddressBookUpsertReqDTO reqDTO);

    /**
     * 修改地址默认地址
     *
     * @param flag
     * @param id
     */
    void updateDefaultAddress(Integer flag, Long id);
}
