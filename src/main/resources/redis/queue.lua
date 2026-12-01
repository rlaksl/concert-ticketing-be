local waiting, active, schedules, tokenKey = KEYS[1], KEYS[2], KEYS[3], KEYS[4]
local operation, scheduleId, userId = ARGV[1], ARGV[2], ARGV[3]
local capacity, ttl, proposedToken = tonumber(ARGV[4]), tonumber(ARGV[5]), ARGV[6]
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + tonumber(time[2]) / 1000

if operation == 'validate' then
    local expiry = tonumber(redis.call('ZSCORE', active, userId))
    if expiry and expiry > now and redis.call('GET', tokenKey) == proposedToken then
        return {'VALID'}
    end
    return {'INVALID'}
end

local function status()
    local expiry = tonumber(redis.call('ZSCORE', active, userId))
    if expiry and expiry > now then
        local remaining = math.ceil(expiry - now)
        local token = redis.call('GET', tokenKey)
        if not token then
            token = proposedToken
            redis.call('SET', tokenKey, token, 'PX', remaining)
        else
            local lifetime = redis.call('PTTL', tokenKey)
            if lifetime < 0 or lifetime > remaining then
                redis.call('PEXPIRE', tokenKey, remaining)
            end
        end
        return {'READY', token}
    end

    local rank = redis.call('ZRANK', waiting, userId)
    if rank then
        return {'WAITING', tostring(rank + 1), tostring(redis.call('ZCARD', waiting))}
    end
    return {'EXPIRED'}
end

if operation == 'exit' then
    redis.call('ZREM', waiting, userId)
    redis.call('ZREM', active, userId)
    redis.call('DEL', tokenKey)
    return {'EXITED'}
end

if operation == 'status' then
    return status()
end

local expired = redis.call('ZREMRANGEBYSCORE', active, '-inf', now)
local slots = capacity - redis.call('ZCARD', active)

if operation == 'enter' then
    if not redis.call('ZSCORE', active, userId) then
        if slots > 0 and redis.call('ZCARD', waiting) == 0 then
            redis.call('ZADD', active, now + ttl, userId)
        else
            redis.call('ZADD', waiting, 'NX', now, userId)
        end
    end
    redis.call('SADD', schedules, scheduleId)
    return status()
end

if operation == 'promote' then
    local promoted = {}
    if slots > 0 then
        promoted = redis.call('ZRANGE', waiting, 0, slots - 1)
        for _, member in ipairs(promoted) do
            redis.call('ZREM', waiting, member)
            redis.call('ZADD', active, now + ttl, member)
        end
    end
    if redis.call('ZCARD', waiting) == 0 and redis.call('ZCARD', active) == 0 then
        redis.call('SREM', schedules, scheduleId)
    end
    if expired > 0 or #promoted > 0 then
        return {'UPDATE'}
    end
    return {'UNCHANGED'}
end

return redis.error_reply('Unknown reservation queue operation')
