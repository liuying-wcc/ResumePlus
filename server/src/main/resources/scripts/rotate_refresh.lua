-- KEYS: 旧会话、旧 Token 的轮换结果、新会话、用户会话集合。
-- ARGV: userId、新 Refresh Token ID、access、refresh、剩余毫秒、宽限毫秒、旧 Refresh Token ID、当前毫秒。
local cached = redis.call('GET', KEYS[2])
if cached then
    local ok, pair = pcall(cjson.decode, cached)
    if ok and type(pair) == 'table' and pair.userId == ARGV[1]
        and tonumber(pair.expiresAt) > tonumber(ARGV[8])
        and redis.call('SISMEMBER', KEYS[4], cjson.encode(pair.refreshTokenId)) == 1 then
        return {pair.accessToken, pair.refreshToken}
    end
    return nil
end

if redis.call('GET', KEYS[1]) ~= cjson.encode(ARGV[1])
    or redis.call('SISMEMBER', KEYS[4], cjson.encode(ARGV[7])) ~= 1 then
    return nil
end

local ttl = tonumber(ARGV[5])
redis.call('SET', KEYS[3], cjson.encode(ARGV[1]), 'PX', ttl)
redis.call('SADD', KEYS[4], cjson.encode(ARGV[2]))
if redis.call('PTTL', KEYS[4]) < ttl then
    redis.call('PEXPIRE', KEYS[4], ttl)
end
local pair = cjson.encode({userId = ARGV[1], refreshTokenId = ARGV[2],
    accessToken = ARGV[3], refreshToken = ARGV[4], expiresAt = tonumber(ARGV[8]) + ttl})
redis.call('SET', KEYS[2], pair, 'PX', math.min(ttl, tonumber(ARGV[6])))
redis.call('DEL', KEYS[1])
redis.call('SREM', KEYS[4], cjson.encode(ARGV[7]))
return {ARGV[3], ARGV[4]}
