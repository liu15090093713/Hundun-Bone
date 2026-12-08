package com.createpen.fifteenhundun.module.auth.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.*;
import com.createpen.fifteenhundun.common.util.JwtUtil;
import com.createpen.fifteenhundun.common.util.PasswordUtil;
import com.createpen.fifteenhundun.module.user.cache.UserRedisService;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginPhonePasswordDTO;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginUsernamePasswordRequestDTO;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import com.createpen.fifteenhundun.module.user.pojo.VO.LoginRequestVO;
import com.createpen.fifteenhundun.module.auth.service.LoginService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static com.createpen.fifteenhundun.common.constant.redis.RedisConstant.TOKEN_EXPIRE_TIME;
import static com.createpen.fifteenhundun.common.constant.redis.RedisConstant.TOKEN_PATH;
import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_USER_BAN;

@Slf4j
@Service
public class LoginServiceImpl implements LoginService {

    private final UserRedisService userRedisService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;

    public LoginServiceImpl(UserMapper userMapper, RedisTemplate<String, Object> redisTemplate,
                            UserRedisService userRedisService, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.redisTemplate = redisTemplate;
        this.userRedisService = userRedisService;
        this.jwtUtil = jwtUtil;
    }

    @Override
    public LoginRequestVO loginPhonePassword(LoginPhonePasswordDTO dto) {
        //检验存在性
        User u = userMapper.selectUserByPhone(dto.getPhone());
        if( u == null ){
            throw new UserNotFoundException("貌似没有这个手机号的...");
        }
        banCheck(u);
        //校验密码
        if(!PasswordUtil.check(dto.getPassword(),u.getPasswordHash())){
            throw new PasswordException("密码输错了...");
        }
        //创建token
        String token = jwtUtil.makeToken(Math.toIntExact(u.getId()),u.getUsername());
        saveTokenInRedis(token,u.getId());
        //4 存进缓存
        userRedisService.saveUserInRedis(u);
        //塞进vo
        return new LoginRequestVO(token,u);
    }

    @Override
    public LoginRequestVO loginUsernamePassword(LoginUsernamePasswordRequestDTO l) {

        User u = getValidUserByUserName(l.getUsername());
        banCheck(u);
        //校验密码
        String password = l.getPassword() ;
        if (!PasswordUtil.check(password,u.getPasswordHash())) {
            throw new LoginException("密码错误");
        }
        log.info("已经通过密码校验");
        //设置loginTime
        u.setLastLoginAt(LocalDateTime.now());
        userMapper.updateUserByUserName(u);
        //生成token 并存入redis(方便过期)
        String token = jwtUtil.makeToken(Math.toIntExact(u.getId()), u.getUsername());
        saveTokenInRedis(token,u.getId());
        //处理vo
        LoginRequestVO vo = new LoginRequestVO();
        vo.setToken(token);
        vo.setUser(u);
        //存进缓存
        userRedisService.saveUserInRedis(u);
        return vo;

    }

    @Override
    public void logout() {
        Long currentId = BaseContext.getCurrentId();
        userRedisService.clearUserToken(currentId);
        userRedisService.clearUserdata(currentId);
    }

    //共用方法：在 redis 中存储 token
    public void saveTokenInRedis(String token,Long userId)
    {
        //安全：完整token禁止进日志，防止日志泄露导致会话冒用
        log.info("开始在redis存储token, userId:{}", userId);
        redisTemplate.opsForValue().set(TOKEN_PATH+userId,token,TOKEN_EXPIRE_TIME, TimeUnit.MINUTES);
    }

    //辅助方法 校验用户存在性userService携带过来的...
    public User getValidUserByUserName(String username)
    {
        log.debug("单个用户校验存在性开始");
        User u = userMapper.getUserByUserName(username);
        if(u==null)
        {
            throw new UserNotFoundException("用户不存在");
        }
        log.debug("已经查询到当前存在用户信息:{}",u);
        return u;
    }


    public void banCheck(User user){
        log.info("开始校验用户是否被禁用");
        int status = user.getStatus();
        log.info("用户状态为:{}",status);

        if(status <= STATUS_USER_BAN)
            throw new LoginException("你的账户被禁用了，请联系管理员");

        log.info("校验通过");
    }


}
