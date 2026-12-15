-- KEYS[1] = sensor:<id>:latest
-- ARGV    = sequence, timestamp, value, bootCounter, ttlSeconds

local stored = redis.call('HMGET', KEYS[1], 'bootCounter', 'sequence')

if stored[1] and stored[2] then
    local currentBoot = tonumber(stored[1])
    local currentSeq  = tonumber(stored[2])
    local boot        = tonumber(ARGV[4])
    local seq         = tonumber(ARGV[1])

    local isNewer = currentBoot < boot
        or (currentBoot == boot and currentSeq < seq)

    if not isNewer then
        return 0   -- stale or duplicate packet: do not write
    end
end
redis.call('HSET', KEYS[1], 'sequence', ARGV[1], 'timestamp', ARGV[2], 'value', ARGV[3], 'bootCounter', ARGV[4])
redis.call('EXPIRE', KEYS[1], ARGV[5])
return 1       -- accepted