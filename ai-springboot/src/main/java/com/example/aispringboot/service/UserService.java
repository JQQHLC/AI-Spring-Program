package com.example.aispringboot.service;


import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.command.UserLoginCommandDto;
import com.example.aispringboot.dto.command.UserRegisterCommandDTO;
import com.example.aispringboot.dto.response.UserLoginResponseDTO;
import com.example.aispringboot.entity.User;
import com.example.aispringboot.enumClass.UserType;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.UserMapper;
import com.example.aispringboot.service.convert.UserConvert;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    @Resource
    UserMapper userMapper;
    private static final BCryptPasswordEncoder bCryptPasswordEncoder = new BCryptPasswordEncoder();
    public UserLoginResponseDTO login(UserLoginCommandDto userLoginCommandDto) {
        // 登录账号支持：用户名 / 邮箱 / 手机号
        String account = userLoginCommandDto.getUsername() == null
                ? ""
                : userLoginCommandDto.getUsername().trim();
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(User::getUsername, account)
                .or()
                .eq(User::getEmail, account)
                .or()
                .eq(User::getPhone, account);
        //调用mp的查询方法
        User user = userMapper.selectOne(queryWrapper);

        //判断用户是否存在
        if(user == null){
            throw new BusinessException("用户不存在");

        }
        //验证密码
        //获取用户输入的密码
        String password = userLoginCommandDto.getPassword();
        if(!bCryptPasswordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("密码错误");
        }
        //检查用户状态：status 为 0（禁用）时才拒绝登录
        if(!user.isActive()) {
            throw new BusinessException("用户已禁用,请联系管理员");
        }
        //生成token
        String token = JwtTokenUtil.generateToken(user.getId(), user.getUsername(), user.getUserType());
        UserLoginResponseDTO.UserDetailResponseDTO userInfo = UserConvert.entityToDetailResponse(user);
        return UserConvert.entityToDetailResponse(token, userInfo);

    }

    //用户注册逻辑
    public UserLoginResponseDTO.UserDetailResponseDTO register(UserRegisterCommandDTO userRegisterCommandDTO) {
        //验证密码
        if (!userRegisterCommandDTO.getPassword().equals(userRegisterCommandDTO.getConfirmPassword())) {
            throw new BusinessException("两次输入的密码不一致");
        }

        userRegisterCommandDTO.setUsername(userRegisterCommandDTO.getUsername().trim());
        userRegisterCommandDTO.setEmail(userRegisterCommandDTO.getEmail().trim());

        // 用户名、邮箱分别判重：之前用 AND 一起查，用户名重复时会落到数据库唯一键异常
        Long usernameCount = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, userRegisterCommandDTO.getUsername()));
        if (usernameCount != null && usernameCount > 0) {
            throw new BusinessException("用户名已存在");
        }

        Long emailCount = userMapper.selectCount(new LambdaQueryWrapper<User>()
                .eq(User::getEmail, userRegisterCommandDTO.getEmail()));
        if (emailCount != null && emailCount > 0) {
            throw new BusinessException("邮箱已存在");
        }

        // 手机号可选，但表上有唯一索引：非空要判重，空串必须转成 null，
        // 否则第二个不填手机号的用户会撞 phone='' 的唯一键。
        String phone = userRegisterCommandDTO.getPhone();
        if (phone != null && !phone.isBlank()) {
            Long phoneCount = userMapper.selectCount(new LambdaQueryWrapper<User>()
                    .eq(User::getPhone, phone.trim()));
            if (phoneCount != null && phoneCount > 0) {
                throw new BusinessException("手机号已存在");
            }
            userRegisterCommandDTO.setPhone(phone.trim());
        } else {
            userRegisterCommandDTO.setPhone(null);
        }

        //用户类型：注册接口只允许创建普通用户，忽略前端传的 userType，
        //否则任何人都能构造一个 userType=2 的请求把自己注册成管理员
        userRegisterCommandDTO.setUserType(UserType.USER.getCode());

        //创建用户
        String password = userRegisterCommandDTO.getPassword().trim();
        String encodedPassword = bCryptPasswordEncoder.encode(password);
        User user =UserConvert.registerCommandToEntity(userRegisterCommandDTO, encodedPassword);

        //插入数据库
        userMapper.insert(user);


        return UserConvert.entityToDetailResponse(user);

    }


    public UserLoginResponseDTO.UserDetailResponseDTO getUserById(Long userId) {
        User user = userMapper.selectById(userId);
        if(user == null){
            throw new BusinessException("用户不存在");

        }
        return UserConvert.entityToDetailResponse(user);
    }
}
