if ARGV[1] ~= 'resumeplus:auth:refresh-token:' then return redis.error_reply('invalid key prefix') end
-- 与 create/rotate 原子互斥，删除用户会话集合及当前所有 Refresh Token 记录。
local members = redis.call('SMEMBERS', KEYS[1])
for _, member in ipairs(members) do
    redis.call('DEL', ARGV[1] .. cjson.decode(member))
end
redis.call('DEL', KEYS[1])
return #members
