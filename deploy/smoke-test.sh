#!/usr/bin/env bash
# 部署后的冒烟测试：在服务器上执行，检查网页与主要接口是否正常。
# 不会在输出里打印密码或令牌。用法：./smoke-test.sh [管理员密码文件] [网页地址]
#   管理员密码文件默认 ~/work/hundunChat-admin-password.txt（每行一个密码）
#   网页地址默认 http://127.0.0.1:8080
set -uo pipefail

PASSWORD_FILE="${1:-$HOME/work/hundunChat-admin-password.txt}"
BASE="${2:-http://127.0.0.1:8080}"
PASS=0
FAIL=0

check() {
  # check <名称> <期望> <实际>
  if [[ "$2" == "$3" ]]; then
    echo "  ok    $1"
    PASS=$((PASS + 1))
  else
    echo "  FAIL  $1（期望 $2，实际 $3）"
    FAIL=$((FAIL + 1))
  fi
}

json() { python3 -c "import json,sys; d=json.load(sys.stdin); print(eval(sys.argv[1]))" "$1" 2>/dev/null; }

echo "== 网页 =="
check "首页可访问" 200 "$(curl -s -o /dev/null -m 8 -w '%{http_code}' "$BASE/")"
check "前端路由回退" 200 "$(curl -s -o /dev/null -m 8 -w '%{http_code}' "$BASE/user/feed")"
check "首页是 HTML" "<html" "$(curl -s -m 8 "$BASE/" | grep -o -i -m1 "<html" | tr "A-Z" "a-z")"

echo "== 未登录访问 =="
check "时间流需要登录" 401 "$(curl -s -m 8 "$BASE/api/share/feed" | json 'd.get("code")')"
check "验证码配置可匿名读取" 200 "$(curl -s -m 8 "$BASE/api/user/register/captcha-config" | json 'd.get("code")')"
check "密码错误被拒绝" 401 "$(curl -s -m 8 -X POST -H 'Content-Type: application/json' -d '{"username":"admin","password":"definitely-wrong"}' "$BASE/api/user/login/username-password" | json 'd.get("code")')"

if [[ ! -s "$PASSWORD_FILE" ]]; then
  echo "未找到管理员密码文件 $PASSWORD_FILE，跳过登录后的检查"
else
  echo "== 管理员登录 =="
  LOGIN="$(python3 - "$PASSWORD_FILE" <<'PY'
import json, sys
print(json.dumps({"username": "admin", "password": open(sys.argv[1]).read().strip().splitlines()[0]}))
PY
)"
  RESP="$(curl -s -m 8 -X POST -H 'Content-Type: application/json' -d "$LOGIN" "$BASE/api/user/login/username-password")"
  check "登录成功" 200 "$(echo "$RESP" | json 'd.get("code")')"
  check "响应不含密码哈希" False "$(echo "$RESP" | json '"passwordHash" in ((d.get("data") or {}).get("user") or {})')"
  TOKEN="$(echo "$RESP" | json '(d.get("data") or {}).get("token") or ""')"
  if [[ -z "$TOKEN" ]]; then
    echo "  没拿到令牌，跳过后续检查"
  else
    auth=(-H "Authorization: Bearer $TOKEN")
    echo "== 分享功能 =="
    check "时间流可读" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/feed" | json 'd.get("code")')"
    check "收藏列表可读" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/favorites" | json 'd.get("code")')"
    check "个人分享页可读" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/user/1" | json 'd.get("code")')"
    check "非法链接被拒绝" 400 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/preview?url=javascript%3Aalert(1)" | json 'd.get("code")')"
    check "内网地址被拒绝" 400 "$(curl -s -m 10 "${auth[@]}" "$BASE/api/share/preview?url=http%3A%2F%2F127.0.0.1%3A3306%2F" | json 'd.get("code")')"
    echo "  公网链接预览：$(curl -s -m 10 "${auth[@]}" "$BASE/api/share/preview?url=https%3A%2F%2Fgithub.com%2F" | cut -c1-160)"
    PUB="$(curl -s -m 8 "${auth[@]}" -X POST -H 'Content-Type: application/json' -d '{"type":2,"content":"冒烟测试：这是一条纯文字分享。"}' "$BASE/api/share")"
    CODE="$(echo "$PUB" | json 'd.get("code")')"
    if [[ "$CODE" == "200" ]]; then
      echo "  ok    发布成功（账号已过冷静期）"
      SHARE_ID="$(echo "$PUB" | json 'd["data"]["id"]')"
      check "点赞" 200 "$(curl -s -m 8 "${auth[@]}" -X POST "$BASE/api/share/$SHARE_ID/like" | json 'd.get("code")')"
      check "收藏" 200 "$(curl -s -m 8 "${auth[@]}" -X POST "$BASE/api/share/$SHARE_ID/favorite" | json 'd.get("code")')"
      check "删除自己的分享" 200 "$(curl -s -m 8 "${auth[@]}" -X DELETE "$BASE/api/share/$SHARE_ID" | json 'd.get("code")')"
      check "已删除列表可读" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/admin/share/deleted" | json 'd.get("code")')"
      check "恢复分享" 200 "$(curl -s -m 8 "${auth[@]}" -X PUT "$BASE/api/admin/share/$SHARE_ID/restore" | json 'd.get("code")')"
      check "恢复后出现在时间流" 1 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/feed" | json 'd["data"]["total"]')"
      check "清理测试数据" 200 "$(curl -s -m 8 "${auth[@]}" -X DELETE "$BASE/api/share/$SHARE_ID" | json 'd.get("code")')"
    else
      echo "  info  发布被拒绝（code=$CODE）。新账号 10 分钟内属正常：$(echo "$PUB" | json 'd.get("message")')"
    fi
    echo "== 管理后台 =="
    check "用户数统计" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/admin/users/count" | json 'd.get("code")')"
    check "用户信息" 200 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/user/info" | json 'd.get("code")')"
    echo "== 退出登录 =="
    curl -s -m 8 -o /dev/null "${auth[@]}" -X POST "$BASE/api/user/login/logout"
    check "退出后令牌失效" 401 "$(curl -s -m 8 "${auth[@]}" "$BASE/api/share/feed" | json 'd.get("code")')"
  fi
fi

echo "结果：通过 $PASS 项，失败 $FAIL 项"
[[ "$FAIL" -eq 0 ]]
