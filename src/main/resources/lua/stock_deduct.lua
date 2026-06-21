-- 库存预扣（全有或全无）
-- KEYS   = [stock:goods:{skuId1}, stock:goods:{skuId2}, ...]
-- ARGV   = [qty1, qty2, ...]
-- 返回值：
--   "OK"               成功
--   "STOCK_SHORT:{i}"  第 i 个 SKU（1-based）库存不足
local n = #KEYS
if n ~= #ARGV then
  return 'ARG_MISMATCH'
end

-- 第一阶段：check
for i = 1, n do
  local stock = tonumber(redis.call('GET', KEYS[i]) or '0')
  local need  = tonumber(ARGV[i])
  if stock < need then
    return 'STOCK_SHORT:' .. i
  end
end

-- 第二阶段：deduct
for i = 1, n do
  redis.call('DECRBY', KEYS[i], tonumber(ARGV[i]))
end

return 'OK'
