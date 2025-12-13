package com.jzo2o.customer.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.jzo2o.api.customer.dto.response.AddressBookResDTO;
import com.jzo2o.api.publics.MapApi;
import com.jzo2o.api.publics.dto.response.LocationResDTO;
import com.jzo2o.common.model.PageResult;
import com.jzo2o.common.utils.BeanUtils;
import com.jzo2o.common.utils.CollUtils;
import com.jzo2o.common.utils.NumberUtils;
import com.jzo2o.common.utils.StringUtils;
import com.jzo2o.customer.mapper.AddressBookMapper;
import com.jzo2o.customer.model.domain.AddressBook;
import com.jzo2o.customer.model.dto.request.AddressBookPageQueryReqDTO;
import com.jzo2o.customer.model.dto.request.AddressBookUpsertReqDTO;
import com.jzo2o.customer.service.IAddressBookService;
import com.jzo2o.mvc.utils.UserContext;
import com.jzo2o.mysql.utils.PageUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 地址薄 服务实现类
 * </p>
 *
 * @author itcast
 * @since 2023-07-06
 */
@Service
@RequiredArgsConstructor
public class AddressBookServiceImpl extends ServiceImpl<AddressBookMapper, AddressBook> implements IAddressBookService {
    private final MapApi mapApi;
    @Override
    public List<AddressBookResDTO> getByUserIdAndCity(Long userId, String city) {

        List<AddressBook> addressBooks = lambdaQuery()
                .eq(AddressBook::getUserId, userId)
                .eq(AddressBook::getCity, city)
                .list();
        if(CollUtils.isEmpty(addressBooks)) {
            return new ArrayList<>();
        }
        return BeanUtils.copyToList(addressBooks, AddressBookResDTO.class);
    }

    /**
     * 查询查询用户默认地址值
     *
     * @return addressBookPageQueryReqDTO
     */
    @Override
    public AddressBookResDTO findDefaultAddress() {
        AddressBook book = lambdaQuery()
                .eq(AddressBook::getIsDefault, 1)
                .eq(AddressBook::getUserId, UserContext.currentUserId())
                .one();
        return BeanUtils.toBean(book, AddressBookResDTO.class);
    }

    /**
     * 新增地址
     *
     * @param reqDTO
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addNewAddress(AddressBookUpsertReqDTO reqDTO) {
        // 判断是否为默认地址
        if (reqDTO.getIsDefault().equals(1)){
            AddressBook book = lambdaQuery()
                    .eq(AddressBook::getUserId, UserContext.currentUserId())
                    .eq(AddressBook::getIsDefault, 1).one();
            if (ObjectUtil.isNotNull(book)){
                book.setIsDefault(0);
                updateById(book);
            }
        }
        // 判断是否含有经纬度字段
        if (StringUtils.isEmpty(reqDTO.getLocation())){
            String location = reqDTO.getProvince() + reqDTO.getCity() + reqDTO.getCounty() + reqDTO.getAddress();
            LocationResDTO locationByAddress = mapApi.getLocationByAddress(location);
            reqDTO.setLocation(locationByAddress.getLocation());
        }
        AddressBook book = BeanUtil.toBean(reqDTO, AddressBook.class);
        String[] strings = reqDTO.getLocation().split(",");
        book.setLon(NumberUtils.parseDouble(strings[0]));
        book.setLat(NumberUtils.parseDouble(strings[1]));
        book.setUserId(UserContext.currentUserId());
        save(book);
    }

    /**
     * 分页查询用户全部地址
     *
     * @return
     */
    @Override
    public PageResult<AddressBookResDTO> addressList(AddressBookPageQueryReqDTO reqDTO) {
        Page<AddressBook> page = PageUtils.parsePageQuery(reqDTO, AddressBook.class);
        LambdaQueryWrapper<AddressBook> queryWrapper = Wrappers.lambdaQuery(AddressBook.class)
                .eq(AddressBook::getUserId, UserContext.currentUserId());
        Page<AddressBook> serveTypePage = baseMapper.selectPage(page, queryWrapper);
        return PageUtils.toPage(serveTypePage, AddressBookResDTO.class);
    }

    /**
     * 修改地址
     *
     * @param id
     * @param reqDTO
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAddress(Long id, AddressBookUpsertReqDTO reqDTO) {
        // 判断是否为默认地址
        if (reqDTO.getIsDefault().equals(1)){
            AddressBook book = lambdaQuery()
                    .eq(AddressBook::getUserId, UserContext.currentUserId())
                    .eq(AddressBook::getIsDefault, 1).one();
                    if (ObjectUtil.isNotNull(book)){
                        book.setIsDefault(0);
                        updateById(book);
                    }
        }
        // 判断是否含有经纬度字段
        if (StringUtils.isEmpty(reqDTO.getLocation())){
            String location = reqDTO.getProvince() + reqDTO.getCity() + reqDTO.getCounty() + reqDTO.getAddress();
            LocationResDTO locationByAddress = mapApi.getLocationByAddress(location);
            reqDTO.setLocation(locationByAddress.getLocation());
        }
        // 更新地址
        AddressBook book = BeanUtil.toBean(reqDTO, AddressBook.class);
        book.setId(id);
        String[] strings = reqDTO.getLocation().split(",");
        book.setLon(NumberUtils.parseDouble(strings[0]));
        book.setLat(NumberUtils.parseDouble(strings[1]));
        updateById(book);
    }

    /**
     * 修改地址默认地址
     *
     * @param flag
     * @param id
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDefaultAddress(Integer flag, Long id) {
        // 判断是否为默认地址
        if (flag.equals(1)){
            AddressBook book = lambdaQuery()
                    .eq(AddressBook::getUserId, UserContext.currentUserId())
                    .eq(AddressBook::getIsDefault, 1).one();
            if (ObjectUtil.isNotNull(book)){
                book.setIsDefault(0);
                updateById(book);
            }
        }
        AddressBook book = lambdaQuery()
                .eq(AddressBook::getId, id)
                .eq(AddressBook::getUserId, UserContext.currentUserId())
                .one();
        book.setIsDefault(flag);
        updateById(book);
    }
}
