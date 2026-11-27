package com.court.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.court.entity.User;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface UserMapper extends BaseMapper<User> {
    @Select("SELECT * FROM sys_user WHERE id = #{id} FOR UPDATE")
    User lockById(@Param("id") Long id);
}
