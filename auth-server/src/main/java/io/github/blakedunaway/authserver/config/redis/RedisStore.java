package io.github.blakedunaway.authserver.config.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

@RequiredArgsConstructor
@Service
public class RedisStore {

    private final RedisTemplate<String, Object> redis;

    public boolean removeIfEqual(final String key, final String expected) {
        if (!expected.equals(get(key))) {
            return false;
        }
        return expected.equals(consume(key));
    }

    public boolean putIfAbsent(final String key, final Object value, final Duration ttl) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, value, ttl));
    }

    public void put(String key, Object value, Duration ttl) {
        redis.opsForValue().set(key, value, ttl);
    }

    public void pushToList(String key, Object value, Duration ttl) {
        redis.opsForList().rightPush(key, value);
        redis.expire(key, ttl);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) redis.opsForValue().get(key);
    }

    @SuppressWarnings("unchecked")
    public <T> T consume(String key) {
        return (T) redis.opsForValue().getAndDelete(key);
    }

    @SuppressWarnings("unchecked")
    public <T> List<T> getList(String key) {
        final List<Object> values = redis.opsForList().range(key, 0, -1);
        return values == null ? Collections.emptyList() : values.stream().map(value -> (T) value).toList();
    }

    public boolean exists(String key) {
        return redis.hasKey(key);
    }

}
