package com.nep.yozora.common.redis.autoconfigure;

import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.common.redis.helper.RedisHelper;

import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(after = { DataRedisAutoConfiguration.class, JacksonAutoConfiguration.class })
@ConditionalOnClass({ StringRedisTemplate.class, JsonMapper.class })
public class CommonRedisAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean({ StringRedisTemplate.class, JsonMapper.class })
    RedisHelper redisHelper(StringRedisTemplate stringRedisTemplate, JsonMapper jsonMapper) {
        return new RedisHelper(stringRedisTemplate, jsonMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(RedissonClient.class)
    DistributedLockHelper distributedLockHelper(RedissonClient redissonClient) {
        return new DistributedLockHelper(redissonClient);
    }
}
