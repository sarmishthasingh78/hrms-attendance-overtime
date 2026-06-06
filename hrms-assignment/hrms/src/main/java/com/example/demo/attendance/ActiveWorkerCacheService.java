package com.example.demo.attendance;

import com.example.demo.site.Site;
import com.example.demo.worker.Worker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Manages the "active workers" Redis hash.
 * Key schema: "active_workers" -> Hash<workerId(String), ActiveWorkerCacheEntry(JSON)>
 * Per-entry TTL safety net: worker_ttl:{workerId} -> expiring key (16h)
 *
 * When Redis is down, all methods fail silently (logged) and return safe defaults.
 * The service layer falls back to the database for clock-in state checking.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ActiveWorkerCacheService {

    private static final String ACTIVE_WORKERS_KEY = "active_workers";
    private static final String TTL_PREFIX = "worker_ttl:";
    private static final long TTL_HOURS = 16;

    private final RedisTemplate<String, Object> redisTemplate;

    public void add(Worker worker, Site site, LocalDateTime clockIn) {
        try {
            ActiveWorkerCacheEntry entry = new ActiveWorkerCacheEntry(
                worker.getId(), worker.getName(), site.getId(), site.getName(), clockIn
            );
            redisTemplate.opsForHash().put(ACTIVE_WORKERS_KEY, worker.getId().toString(), entry);
            // TTL safety net - separate expiring key
            String ttlKey = TTL_PREFIX + worker.getId();
            redisTemplate.opsForValue().set(ttlKey, "1", TTL_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("Failed to add worker {} to active cache: {}", worker.getId(), e.getMessage());
        }
    }

    public void remove(Long workerId) {
        try {
            redisTemplate.opsForHash().delete(ACTIVE_WORKERS_KEY, workerId.toString());
            redisTemplate.delete(TTL_PREFIX + workerId);
        } catch (Exception e) {
            log.warn("Failed to remove worker {} from active cache: {}", workerId, e.getMessage());
        }
    }

    public boolean isActive(Long workerId) {
        try {
            return redisTemplate.opsForHash().hasKey(ACTIVE_WORKERS_KEY, workerId.toString());
        } catch (Exception e) {
            log.warn("Failed to check active status for worker {}: {}", workerId, e.getMessage());
            return false; // safe default: let DB be the source of truth
        }
    }

    public List<ActiveWorkerCacheEntry> getAllActive() {
        try {
            Map<Object, Object> entries = redisTemplate.opsForHash().entries(ACTIVE_WORKERS_KEY);
            return entries.values().stream()
                .filter(v -> v instanceof ActiveWorkerCacheEntry)
                .map(v -> (ActiveWorkerCacheEntry) v)
                .toList();
        } catch (Exception e) {
            log.warn("Failed to get all active workers from cache: {}", e.getMessage());
            return new ArrayList<>();
        }
    }
}
