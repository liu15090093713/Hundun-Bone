# 接口文档

hundunChat（基于馄饨骨架 Hundun-Bone）后端共 **42 个接口**。本文按模块组织，列出每个接口的方法、路径、所需身份、限流参数与请求 / 响应示例。

- **Base URL（直连后端）**：`http://localhost:5757`
- **Base URL（经前端开发服务器）**：`http://localhost:5577/api` —— Vite 会把 `/api` 前缀去掉再转发
- **无 context-path**，上表中的路径就是完整路径
- 请求与响应均为 `application/json;charset=UTF-8`

## 通用约定

**地址前缀**：所有接口的实际地址都带 `/api` 前缀，例如时间流是 `GET /api/share/feed`。下文为了简洁省略了前缀。不带 `/api` 的路径都是前端页面，不会到达任何接口。另外有一个不需要登录的探针 `GET /api/ping`，缓存可用时返回 `200`，启动脚本用它判断程序是否就绪。

### 统一响应体

所有接口（含错误）都返回同一结构：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {},
  "timestamp": "2026-10-30T06:36:17"
}
```

| 字段 | 说明 |
| --- | --- |
| `code` | 业务状态码，`200` 表示成功 |
| `message` | 提示文案，可直接用于前端展示 |
| `data` | 业务数据，无返回值时为 `null` |
| `timestamp` | 服务端时间 |

分页接口的 `data` 统一为：

```json
{
  "total": 5,
  "list": []
}
```

### 认证方式

登录成功后拿到 `token`，之后每个请求带在请求头里：

```
Authorization: Bearer <token>
```

也兼容旧式的裸 `token` 请求头。token 同时受两道限制：JWT 自身有效期 24 小时，Redis 中的会话 30 分钟滑动窗口——**只要 30 分钟内没有任何请求，会话就失效**。

> [!IMPORTANT]
> 有两处错误语义并存，客户端需要同时处理：
> 业务异常（如限流）返回 **HTTP 200 + 业务码 429**；
> 鉴权失败（未登录 / token 过期 / 被封禁 / 越权）由过滤器直接返回 **对应的 HTTP 401 / 403**。
> 也就是说，判断「是否成功」不能只看 HTTP 状态码，也不能只看业务码。

### 身份与权限

权限不建表，全部由 `users.status` 表达：

| status | 身份 | 可访问范围 |
| --- | --- | --- |
| `1` | 普通用户 | `/user/**`、`/share/**`、`/feedback`（提交） |
| `-1` | 普通用户（封禁） | 无，登录即被拒 |
| `2` | 管理员 | 追加 `/admin/**`、反馈查询与处理 |
| `-2` | 管理员（封禁） | 无 |
| `3` | 超级管理员 | 追加签发邀请码、直接创建管理员 |

下文表格中的「身份」列含义：

- **公开** —— 无需 token（`/user/login/**` 与 `POST /user/register`）
- **登录** —— 任意有效 token
- **管理员** —— `status` 为 `2` 或 `3`
- **超管** —— `status` 为 `3`

### 错误码

| code | HTTP | 触发场景 |
| --- | --- | --- |
| `200` | 200 | 成功 |
| `400` | 200 | 参数校验失败、密码错误、验证码错误、文件类型不合法 |
| `401` | 200 / 401 | 未登录、token 过期或无效、登录失败 |
| `403` | 200 / 403 | 账号被封禁、访问 `/admin` 但身份不足、`@RequireRole` 不匹配 |
| `404` | 200 | 用户不存在 |
| `409` | 200 | 用户名 / 邮箱 / 手机号已存在 |
| `429` | 200 | 触发限流 |
| `500` | 200 | SQL 异常、其他未捕获异常 |

---

## 认证（3）

### `POST /user/login/username-password`

用户名 + 密码登录。

| 项 | 值 |
| --- | --- |
| 身份 | 公开 |
| 限流 | 10 次 / 60 秒（IP 与用户名双维度，登录成功后重置用户名维度） |

```json
{
  "username": "demo",
  "password": "123456"
}
```

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 63,
      "username": "demo",
      "nickname": "演示账号",
      "email": "demo@example.com",
      "phone": "13800000001",
      "avatarUrl": null,
      "status": 3,
      "createdAt": "2026-10-30 06:36:12",
      "updatedAt": "2026-10-30 06:36:12",
      "lastLoginAt": "2026-10-30T06:37:15"
    }
  },
  "timestamp": "2026-10-30T06:37:15"
}
```

用户名长度 1–10，密码长度 6–20。`passwordHash` 与 `inviteCode` 被 `@JsonIgnore` 排除，永远不会出现在响应里。

### `POST /user/login/phone-password`

手机号 + 密码登录。

| 项 | 值 |
| --- | --- |
| 身份 | 公开 |
| 限流 | 10 次 / 60 秒（IP 与手机号双维度） |

```json
{ "phone": "13800000001", "password": "123456" }
```

手机号需匹配 `^1[3-9]\d{9}$`。响应结构同上。

### `POST /user/login/logout`

登出，删除 Redis 中的 `token:{id}` 与 `user:data:{id}`，token 立即失效。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

无请求体，返回 `data: null`。

---

## 用户（10）

### `POST /user/register`

普通用户注册。

| 项 | 值 |
| --- | --- |
| 身份 | 公开（其父路径 `/user/register` 在过滤器白名单内） |
| 限流 | 5 次 / 60 秒（IP 维度） |

```json
{
  "username": "alice",
  "password": "123456",
  "email": "alice@example.com",
  "phone": "13800000002",
  "avatarUrl": null
}
```

```json
{ "code": 200, "message": "操作成功", "data": { "username": "alice" }, "timestamp": "2026-10-30T06:36:15" }
```

| 字段 | 校验 |
| --- | --- |
| `username` | 1–10 位，仅中英文、数字、下划线、连字符 |
| `password` | 6–20 位，BCrypt(12) 存储 |
| `email` | 格式校验 |
| `phone` | `^1[3-9]\d{9}$` |
| `avatarUrl` | 可选 |

用户名 / 邮箱 / 手机号任一重复都返回 `409`，且三者共用同一句提示文案（防止账号枚举）。注册后 `status = 1`。

### `GET /user/info`

获取当前登录用户信息。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "id": 63,
    "username": "demo",
    "nickname": "演示账号",
    "email": "demo@example.com",
    "phone": "13800000001",
    "avatarUrl": null,
    "status": 3,
    "createdAt": "2026-10-30 06:36:12",
    "updatedAt": "2026-10-30 06:36:12",
    "lastLoginAt": "2026-10-30 06:37:15"
  },
  "timestamp": "2026-10-30T06:41:02"
}
```

先读 `user:data:{id}` 缓存，未命中查库并回填。

### `PUT /user/nickname`

修改昵称，**需要当前密码**。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
{ "value": "新昵称", "password": "123456" }
```

`value` 为新昵称，`password` 为当前登录密码（不是新密码）。密码错误返回 `400`。

### `PUT /user/email`

修改邮箱，需要当前密码。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
{ "value": "new@example.com", "password": "123456" }
```

`value` 需符合邮箱格式；与已有账号重复时返回 `409`。

### `PUT /user/phone`

修改手机号，需要当前密码。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
{ "value": "13800000009", "password": "123456" }
```

`value` 需匹配 `^1[3-9]\d{9}$`。

> [!NOTE]
> 这个接口只接收 `value` 与 `password` 两个字段，没有验证码字段。

### `PUT /user/password`

修改密码，需要提供原密码。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 5 次 / 60 秒 |

```json
{ "oldPassword": "123456", "password": "newpass123" }
```

`oldPassword` 必须与当前密码一致，`password` 为新密码（6–20 位），且不能与原密码相同。原密码错误返回 `401`。忘记密码时由管理员在后台重置。

### `DELETE /user`

删除账号（自身注销 / 管理员批量删除共用）。

| 项 | 值 |
| --- | --- |
| 身份 | 登录（普通用户只能删自己；管理员可批量） |

```json
{ "usernames": ["alice"], "password": "123456" }
```

- **普通用户**：`usernames` 只能包含自己，且必须提供正确 `password`。
- **管理员**：可一次删除最多 100 个用户，逐个做层级校验（不能删同级或超管），不需要密码。
- 超级管理员账号不可被任何人删除。

删除成功后同时吊销被删用户的 token 并清理缓存。

### 头像

头像保存在数据库里（`user_avatar` 表）。上传时服务器会取图片正中间的正方形，缩小成 256×256 的 JPEG。

#### `POST /user/avatar`

上传或替换自己的头像，表单字段名为 `file`。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 20 次 / 3600 秒 |
| 格式 | JPG、PNG、GIF、BMP、WebP（按文件内容判断，不看后缀名） |
| 大小 | 不超过 5MB；像素不超过 2500 万 |

```json
{ "avatarUrl": "/api/avatar/0123456789abcdef0123456789abcdef" }
```

返回的地址可以直接放进 `img`。每次上传都会生成新地址，旧地址立即失效，所以浏览器不会显示旧图。

#### `DELETE /user/avatar`

恢复默认头像：删除已保存的图片，并把用户资料里的 `avatarUrl` 清空。

#### `GET /avatar/{token}`

取头像图片。**不需要登录**：网页显示图片时带不上登录凭证，所以靠地址里的随机片段保护；片段猜不到，只在换头像时才变。响应带长期缓存头。

片段长度不是 32 位、或找不到对应图片时返回 `404`。

---

## 分享（22）

一条分享有两种类型：`type = 1` 是链接（`url` 必填，`title` / `summary` 可编辑，`content` 是推荐语），`type = 2` 是纯文字（只有 `content`）。分享采用软删除，删除后管理员可恢复。

### `GET /share/feed`

时间流：全部未删除的分享，按发布时间倒序。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 参数 | `page`（默认 1，最小 1）、`size`（默认 20，1–50） |

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "page": 1, "size": 20, "total": 12, "hasMore": false,
    "list": [
      {
        "id": 1, "userId": 7, "type": 1,
        "url": "https://example.com", "title": "标题", "summary": "简介", "content": "推荐语",
        "likeCount": 3, "liked": false, "favorited": false,
        "createdAt": "2026-12-08T21:00:00", "edited": false,
        "author": { "id": 7, "username": "alice", "nickname": "Alice", "avatarUrl": null }
      }
    ]
  },
  "timestamp": "2026-12-08T21:05:00"
}
```

`liked` / `favorited` 表示**当前登录用户**是否已赞、已收藏。`GET /share/favorites`（我的收藏）与 `GET /share/user/{userId}`（某个用户的分享）参数和返回结构与此相同。

### `GET /share/search`

搜索分享。关键词出现在分享的标题、简介、正文、链接里，或者作者的昵称、用户名里，这条分享就会被找到。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 60 次 / 60 秒 |
| 参数 | `q`（关键词）、`page`（默认 1）、`size`（默认 20，1–50） |

```json
{ "q": "白板 工具" }
```

- 多个关键词用空格分隔，结果需要**同时包含**它们，最多 5 个
- 不区分英文大小写；中文按字面匹配，不做分词
- 只返回未删除的分享，按发布时间倒序，结构与时间流相同
- `q` 为空或只有空格时返回 `400`

### `GET /share/preview`

链接预览：抓取网页的标题和简介，并提示是否已有人分享过这个网址。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 30 次 / 60 秒 |
| 参数 | `url`（必填） |

```json
{ "title": "网页标题", "summary": "网页简介", "existingUsername": "alice" }
```

只接受 `http` / `https` 开头、且指向公网地址的网址，内网地址会被拒绝（返回 `400`）。抓取总时长不超过 3 秒，超时或对方拒绝访问时 `title` 为 `null`，由用户手动填写。`existingUsername` 为 `null` 表示还没有人分享过。

### `POST /share`

发布分享。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 100 次 / 3600 秒（按 IP） |

```json
{ "type": 1, "url": "https://example.com", "title": "标题", "summary": "简介", "content": "推荐语" }
```

| 字段 | 限制 |
| --- | --- |
| `type` | 必填，`1`（链接）或 `2`（纯文字） |
| `url` | `type = 1` 时必填，最多 2048 字，仅 `http` / `https` 的公网地址 |
| `title` | 可选，最多 300 字 |
| `summary` | 可选，最多 500 字 |
| `content` | 必填。`type = 1` 时最多 500 字；`type = 2` 时最多 2000 字 |

注册不满 10 分钟的账号不能发布（返回 `400`）。成功返回新建的分享，结构同时间流中的条目。

### `PUT /share/{id}`

修改自己的分享，请求体与发布相同，`type` 不能更改。不是作者返回 `403`。

### `DELETE /share/{id}`

删除分享（软删除）。作者本人或管理员可删，删除后不再出现在时间流里，管理员可在后台恢复。

### `POST /share/{id}/like`、`DELETE /share/{id}/like`

点赞 / 取消点赞。别人点赞时分享作者会收到一条站内通知，取消点赞后通知撤回（见下面的"站内通知"）。

### `POST /share/{id}/favorite`、`DELETE /share/{id}/favorite`

收藏 / 取消收藏。收藏是私人的，其他人看不到。

以上四个接口都返回当前状态：

```json
{ "liked": true, "favorited": false, "likeCount": 4 }
```

### `GET /share/{id}/comments`

某条分享下的全部评论。一级评论在前，回复放在它所回复的一级评论的 `replies` 里（只有两层）。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
[
  {
    "id": 1, "shareId": 10, "userId": 7, "parentId": null,
    "content": "说得不错", "createdAt": "2026-12-09T10:00:00", "edited": false, "deleted": false,
    "author": { "id": 7, "username": "alice", "nickname": "Alice" },
    "replies": [
      { "id": 2, "parentId": 1, "content": "谢谢", "replyToName": "Alice", "author": { "id": 8, "username": "bob", "nickname": "Bob" }, "replies": [] }
    ]
  }
]
```

`deleted` 为 `true` 的一级评论表示已被删除、但下面还有回复，前端显示"评论已删除"占位；已删除的回复不会返回。每个对象的 `total` 是这条分享下未删除的评论总数（含回复）。

### `POST /share/{id}/comments`

发表评论。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 限流 | 60 次 / 3600 秒（按 IP） |

```json
{ "content": "说得不错" }
```

`parentId` 不传表示评论分享本身；传某条一级评论的 `id` 表示回复它（不能回复回复，否则返回 `400`）。`content` 必填，最多 500 字。注册不满 10 分钟的账号不能评论。成功返回这条评论，结构同上；回复带有 `replyToName`（被回复人的名字，回复自己时不返回）。

### `PUT /share/{id}/comments/{commentId}`

修改自己的评论，请求体为 `{ "content": "新的内容" }`。不是评论作者返回 `400`。

### `DELETE /share/{id}/comments/{commentId}`

删除评论（软删除）。评论作者本人或管理员可删；分享的作者不能删除别人的评论。一级评论下面还有回复时会保留为占位。

### 站内通知

别人赞了你的分享、评论了你的分享、回复了你的评论时，会产生一条通知。规则：

- 不通知自己的操作；回复只通知被回复的人。
- 同一个人对同一条分享反复点赞不会重复产生通知；取消点赞后，对应的通知一并撤回。
- 评论或分享被删除后，与它相关的通知一并撤回。
- 通知点开才算已读（也可以一次性全部标为已读）。只有站内通知，不发邮件。

#### `GET /share/notifications`

当前用户的通知，新的在前。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |
| 参数 | `page`（默认 1，最小 1）、`size`（默认 20，1–50） |

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "page": 1, "size": 20, "total": 2, "hasMore": false,
    "list": [
      {
        "id": 1, "type": 2, "isRead": false, "createdAt": "2026-12-10T09:30:00",
        "actor": { "id": 7, "username": "alice", "nickname": "Alice" },
        "shareId": 10, "shareTitle": "一个好项目", "commentId": 3, "excerpt": "写得不错"
      }
    ]
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `type` | `1` 点赞、`2` 评论了你的分享、`3` 回复了你的评论 |
| `actor` | 触发人 |
| `shareTitle` | 分享的标题：链接分享取标题（没有标题时取网址），纯文字分享取正文开头，最多 40 字 |
| `commentId` / `excerpt` | 相关评论的 ID 和内容摘要（最多 80 字）；点赞通知没有这两项（为 `null`） |

#### `GET /share/notifications/unread-count`

当前用户的未读数，`data` 是一个数字，例如 `2`。

#### `PUT /share/notifications/{id}/read`

把一条通知标为已读。只能标记自己的通知；`id` 不是自己的时不报错，也没有效果。

#### `PUT /share/notifications/read-all`

把当前用户的通知全部标为已读。

### `GET /admin/share/deleted`

已删除的分享列表（管理员），参数 `page`、`size`，返回结构同时间流，条目额外包含 `deletedAt`。

### `PUT /admin/share/{id}/restore`

恢复一条已删除的分享（管理员）。

---

## 管理（9）

以下接口除特别说明外都要求 **管理员（status 2 或 3）**，且路径以 `/admin` 开头，过滤器会先做一次前缀拦截。

### `POST /admin`

直接创建管理员账号（需要邀请码）。

| 项 | 值 |
| --- | --- |
| 身份 | **超级管理员** |

```json
{
  "username": "newadmin",
  "password": "123456",
  "importantPassword": "A1b2C3d4E5",
  "email": "newadmin@example.com",
  "phone": "13800000010"
}
```

`importantPassword` 就是邀请码。逻辑与 `POST /user/register/admin` 等价：校验邀请码存在 → 创建 `status = 2` 的账号 → 删除占位账号。

### `GET /admin/users/count`

统计用户总数。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |

```json
{ "code": 200, "message": "操作成功", "data": 5, "timestamp": "2026-10-30T06:42:00" }
```

### `GET /admin/invite-code`

生成一个新的管理员邀请码。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员（后端未做超管限制，但前端侧边栏只对 status 3 展示该入口） |

```json
{ "code": 200, "message": "操作成功", "data": "A1b2C3d4E5", "timestamp": "2026-10-30T06:42:30" }
```

返回 10 位随机码（数字 + 大小写字母）。同时插入一条占位账号：用户名 `管理员待注册{code}`、状态 `-2`、密码为随机 UUID 的哈希。占位账号占用 `username` 唯一索引，从而保证一个邀请码只能用一次。

### `PUT /admin/user`

管理端修改用户信息（逐字段编辑）。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员（受层级约束） |

```json
{
  "oldId": 64,
  "id": 64,
  "username": "alice",
  "nickname": "林晚",
  "email": "alice@example.com",
  "phone": "13800000002",
  "password": null
}
```

`oldId` 为定位用的原 id，`id` 为可修改的新 id。`password` 为空表示不改密码，非空则重新 BCrypt 加密。目标用户层级必须低于操作者。

### `PUT /admin/user/status?username=alice`

切换用户启用 / 禁用状态。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员（受层级约束） |
| 参数 | **query**：`username` |

```bash
curl -X PUT "http://localhost:5757/admin/user/status?username=alice" \
  -H "Authorization: Bearer <token>"
```

```json
{ "code": 200, "message": "操作成功", "data": -1, "timestamp": "2026-10-30T06:43:00" }
```

`data` 为变更后的状态值。状态翻转规则：`1 ↔ -1`、`-2 ↔ 2`；`3`（超管）禁止操作；未知状态一律置 `-1`。变更后立即吊销该用户 token 并清理缓存。

> [!WARNING]
> 这个接口用 **query 参数**，没有请求体。写成 `PUT /admin/user/status` 加 JSON body 是拿不到 `username` 的。

### `DELETE /admin/user/{id}`

按 id 删除单个用户。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员（受层级约束） |
| 参数 | **path**：`id` |

```bash
curl -X DELETE http://localhost:5757/admin/user/64 -H "Authorization: Bearer <token>"
```

成功返回 `data: null`；目标不存在返回 `404`；越级操作返回 `403`。

### `GET /admin/logs`

分页查询操作审计日志。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |
| 参数 | **请求体**（见下方警告） |

```json
{
  "page": 1,
  "size": 10,
  "operateUserName": "demo",
  "operateType": "SELECT",
  "moduleName": "用户模块",
  "operateStatus": "1"
}
```

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "total": 128,
    "list": [
      {
        "id": 128,
        "operateUserId": 63,
        "operateUserName": "demo",
        "operateType": "SELECT",
        "moduleName": "用户模块",
        "ipAddress": "127.0.0.1",
        "operateFunctionName": "getUsers",
        "operateAt": "2026-10-30T06:37:20",
        "operateTime": "12ms",
        "operateStatus": 1,
        "executedSql": "SELECT * FROM users WHERE status = ? LIMIT ?,?"
      }
    ]
  },
  "timestamp": "2026-10-30T06:44:00"
}
```

所有字段除 `page` / `size` 外均可选。`operateStatus` 传字符串 `"1"`（成功）或 `"0"`（失败）。

> [!WARNING]
> 这是 GET 请求却用 `@RequestBody` 接收参数，浏览器地址栏直接访问或普通 `GET` 请求都拿不到过滤条件。必须用 HTTP 客户端（curl / Postman / axios）发带 body 的 GET。这是已知的设计问题，已在 README 的「已知问题」中记录。

### `POST /admin/user/page`

用户分页检索。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |

```json
{
  "page": 1,
  "size": 20,
  "name": "ali",
  "status": 1,
  "beginTime": "2026-10-01T00:00:00",
  "endTime": "2026-10-31T23:59:59",
  "loginDays": 7
}
```

```json
{
  "code": 200,
  "message": "操作成功",
  "data": { "total": 5, "list": [ { "id": 63, "username": "demo", "status": 3 } ] },
  "timestamp": "2026-10-30T06:37:20"
}
```

| 字段 | 说明 |
| --- | --- |
| `page` / `size` | 必填，`page ≥ 1`，`1 ≤ size ≤ 1000`（默认 20） |
| `name` | 用户名模糊匹配 |
| `status` | 精确匹配状态值 |
| `beginTime` / `endTime` | 创建时间区间 |
| `loginDays` | 最近 N 天登录过 |

结果按「全部条件」组合成 Redis key 缓存 5 分钟；查不到结果时写一个空标记（同样 5 分钟）防止缓存穿透，同时返回 `404`。

### `GET /admin/user/info?id=64`

按 id 查询指定用户信息。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |
| 参数 | **query**：`id` |

```json
{
  "code": 200,
  "message": "操作成功",
  "data": { "id": 64, "username": "alice", "nickname": "林晚", "status": 2 },
  "timestamp": "2026-10-30T06:45:00"
}
```

`id` 虽在代码里声明为 `required = false`，但实际必须传：不传或传不存在的 id 都会返回 `404 用户不存在`。

### `POST /user/register/admin`

凭邀请码自助注册管理员。

| 项 | 值 |
| --- | --- |
| 身份 | 公开（`/user/register` 的 POST 在过滤器白名单内） |
| 限流 | 5 次 / 60 秒（IP 维度） |

```json
{
  "username": "newadmin",
  "password": "123456",
  "importantPassword": "A1b2C3d4E5",
  "email": "newadmin@example.com",
  "phone": "13800000010"
}
```

请求体与 `POST /admin` 完全一致（同一个 `AddAdminDTO`）。区别只是这里不需要先登录。邀请码无效返回 `400`，用户名冲突返回 `409`。

---

## 反馈（4）

### `POST /feedback`

提交反馈。

| 项 | 值 |
| --- | --- |
| 身份 | 登录 |

```json
{ "type": "Bug反馈", "text": "在 Safari 里点头像下拉，菜单会闪一下就消失。" }
```

```json
{ "code": 200, "message": "操作成功", "data": null, "timestamp": "2026-10-30T06:36:17" }
```

`type` 与 `text` 均不可为空，`text` 前端限制 2000 字。提交人信息取自登录态（不接受客户端传入）。

### `GET /feedback?page=1&size=50`

分页查询全部反馈。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |
| 参数 | **query**：`page`（默认 1，最小 1）、`size`（默认 50，1–200） |

```json
{
  "code": 200,
  "message": "操作成功",
  "data": [
    {
      "id": 1,
      "type": "Bug反馈",
      "text": "在 Safari 里点头像下拉，菜单会闪一下就消失，Chrome 正常。",
      "userId": 63,
      "username": "demo",
      "userEmail": "demo@example.com",
      "status": 1,
      "createdAt": "2026-10-30T06:36:17",
      "finishedAt": "2026-10-30T06:36:20",
      "handleUserId": 63
    }
  ],
  "timestamp": "2026-10-30T06:46:00"
}
```

注意这个接口返回的是**数组**，不是 `{ total, list }`。`status` 取值：`0` 未处理、`1` 已处理、`-1` 已驳回。

### `PUT /feedback/status`

处理反馈。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |

```json
{ "id": 1, "status": 1, "handleUserId": 63 }
```

`status` 只接受 `1`（完成）或 `-1`（驳回），其他值返回 `400`。`handleUserId` 虽在 DTO 中必填，但服务端实际以登录态为准，不接受客户端指定处理人——传当前登录用户 id 即可。

### `DELETE /feedback/handled`

批量删除所有已处理 / 已驳回的反馈。

| 项 | 值 |
| --- | --- |
| 身份 | 管理员 |

无请求体，返回 `data: null`。只删除 `status` 为 `1` 或 `-1` 的记录，未处理的反馈不受影响。

---

## 附：接口速查表

| # | 方法 | 路径 | 身份 |
| --- | --- | --- | --- |
| 1 | POST | `/user/login/username-password` | 公开 |
| 2 | POST | `/user/login/phone-password` | 公开 |
| 3 | POST | `/user/login/logout` | 登录 |
| 4 | POST | `/user/register` | 公开 |
| 5 | GET | `/user/register/captcha-config` | 公开 |
| 6 | GET | `/user/info` | 登录 |
| 7 | PUT | `/user/nickname` | 登录 |
| 8 | PUT | `/user/email` | 登录 |
| 9 | PUT | `/user/phone` | 登录 |
| 10 | PUT | `/user/password` | 登录 |
| 11 | DELETE | `/user` | 登录 |
| 12 | GET | `/share/feed` | 登录 |
| 13 | GET | `/share/favorites` | 登录 |
| 14 | GET | `/share/user/{userId}` | 登录 |
| 15 | GET | `/share/preview` | 登录 |
| 16 | POST | `/share` | 登录 |
| 17 | PUT | `/share/{id}` | 登录 |
| 18 | DELETE | `/share/{id}` | 登录 |
| 19 | POST | `/share/{id}/like` | 登录 |
| 20 | DELETE | `/share/{id}/like` | 登录 |
| 21 | POST | `/share/{id}/favorite` | 登录 |
| 22 | DELETE | `/share/{id}/favorite` | 登录 |
| 23 | POST | `/admin` | 超管 |
| 24 | GET | `/admin/users/count` | 管理员 |
| 25 | GET | `/admin/invite-code` | 管理员 |
| 26 | PUT | `/admin/user` | 管理员 |
| 27 | PUT | `/admin/user/status?username=` | 管理员 |
| 28 | DELETE | `/admin/user/{id}` | 管理员 |
| 29 | GET | `/admin/logs` | 管理员 |
| 30 | POST | `/admin/user/page` | 管理员 |
| 31 | GET | `/admin/user/info?id=` | 管理员 |
| 32 | POST | `/user/register/admin` | 公开 |
| 33 | POST | `/feedback` | 登录 |
| 34 | GET | `/feedback` | 管理员 |
| 35 | PUT | `/feedback/status` | 管理员 |
| 36 | DELETE | `/feedback/handled` | 管理员 |
| 37 | GET | `/share/{id}/comments` | 登录 |
| 38 | POST | `/share/{id}/comments` | 登录 |
| 39 | PUT | `/share/{id}/comments/{commentId}` | 登录 |
| 40 | DELETE | `/share/{id}/comments/{commentId}` | 登录 |
| 41 | GET | `/admin/share/deleted` | 管理员 |
| 42 | PUT | `/admin/share/{id}/restore` | 管理员 |
| 43 | GET | `/share/notifications` | 登录 |
| 44 | GET | `/share/notifications/unread-count` | 登录 |
| 45 | PUT | `/share/notifications/{id}/read` | 登录 |
| 46 | PUT | `/share/notifications/read-all` | 登录 |
| 47 | GET | `/ping` | 公开 |
| 48 | GET | `/share/search` | 登录 |
| 49 | POST | `/user/avatar` | 登录 |
| 50 | DELETE | `/user/avatar` | 登录 |
| 51 | GET | `/avatar/{token}` | 公开 |
