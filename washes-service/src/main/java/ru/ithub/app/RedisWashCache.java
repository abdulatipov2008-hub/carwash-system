package ru.ithub.app;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisWashCache implements WashCache {
    private final StringRedisTemplate redis;
    public RedisWashCache(StringRedisTemplate redis) { this.redis = redis; }
    public String get() { return redis.opsForValue().get(KEY); }
    public void put(String json) { redis.opsForValue().set(KEY, json, Duration.ofSeconds(30)); }
    public void clear() { redis.delete(KEY); }
}
