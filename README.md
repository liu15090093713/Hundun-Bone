# 拾光

一个给小团队用的内部论坛：把自己看到的有意思的项目、文章、网址分享出来，逛逛别人分享了什么。

基于开源项目 [Hundun-Bone（馄饨骨架）](https://github.com/luofengwuqi/Hundun-Bone) 修改，保留了它的登录、后台管理和个人中心，去掉了用不到的外部依赖，并加入了分享功能。

## 功能

**分享**

- 发布链接（自动抓取标题和简介，可以修改）或纯文字
- 时间流：按发布时间倒序，按天分段
- 点赞（公开计数）和收藏（只有自己可见）
- 作者可以修改、删除自己的分享；管理员可以删除任何人的分享，并能在后台恢复
- 新账号注册 10 分钟后才能发布，防止刚注册的机器人账号刷屏
- 评论：每条分享下可以评论和回复（两层），评论人本人和管理员可以删除评论
- 通知：别人赞了你的分享、评论了你的分享或回复了你时，顶栏铃铛显示未读数，点开通知会跳到对应的分享
- 搜索：按关键词找分享（标题、简介、正文、链接），也可以按作者的用户名找出他发的分享
- 头像：在个人信息页点自己的头像就能从电脑或手机相册里选图更换，也可以恢复默认

**账号与管理（来自馄饨骨架）**

- 用户名或手机号加密码登录；注册开放，任何人都可以注册
- 管理员凭邀请码注册，可以在后台管理用户、处理反馈、查看操作日志
- 忘记密码时由管理员在后台重置

**还没有做的**

标签、热门。这些是后续计划，见文末。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3、MyBatis、MySQL 8、Redis |
| 前端 | Vue 3、Element Plus、Vite、pnpm |
| 部署 | 直接在自己的电脑上运行（见 `local/`）；也可以用 Docker Compose 部署到服务器（可选，见 `deploy/`） |

## 和原项目的区别

- 登录只保留用户名和手机号两种方式，去掉了邮箱验证码登录，因此不再需要邮件服务
- 去掉了头像上传和文件上传，不再需要对象存储
- 修改密码改为"原密码 + 新密码"
- 反馈不再发送邮件通知，管理员在后台查看
- 注册增加了 Cloudflare Turnstile 人机验证（需要配置密钥才会开启）
- 增加了分享功能和相应的接口、限流与操作日志

## 在自己的电脑上运行

论坛只在一台电脑上运行：一个后端程序同时提供网页和接口，打开浏览器就能用。

**准备（只做一次）**

1. 安装 JDK 21、Node 20 及以上、pnpm、MySQL 8
2. 按[本地开发](#本地开发)的第 1、2 步建好数据库并写好连接配置
3. 双击 `local/build.bat`，它会构建后端和网页，结果放在 `local/run/`

**日常使用**

1. 双击 `local/start.bat`。它会启动论坛，等程序就绪后自动打开浏览器（地址是 <http://127.0.0.1:5757>）
2. 要让同一局域网或 Tailscale 里的其他人也能打开，需要一条允许连接的防火墙规则。启动脚本每次启动都会检查这条规则，发现它不存在时会询问是否添加（需要通过一次 Windows 的管理员确认）；选 N 则只在本机使用，以后只提示不再询问。之后把启动窗口里显示的本机地址告诉他们（例如 `http://192.168.1.20:5757`）
3. 关闭任务栏上名为 `hundunChat` 的窗口，论坛就停止了

**更新代码后**：再运行一次 `local/build.bat`，然后重新运行 `local/start.bat`。

说明：

- `local/run/` 里是构建出来的程序、网页和登录密钥，不需要备份，删掉后重新构建即可
- 登录密钥在第一次启动时自动生成（`local/run/jwt.secret`），重新运行 `build.bat` 不会让它改变，所以大家不用重新登录
- Redis 不需要另外安装，程序会自己启动一个（占用本机 6379 端口）
- MySQL 需要保持运行状态

## 本地开发

开发时前端用 Vite 开发服务器（带热更新），接口请求会转发到后端。

需要 JDK 17 及以上、Maven、Node 20 及以上、pnpm、MySQL 8。不需要另外安装 Redis，本地开发时后端会自己启动一个。

1. 在 MySQL 里建库 `fifteen_hundun`（utf8mb4），并用 `deploy/schema.sql` 建表
2. 在 `back-end/fifteen-hundun/src/main/resources/` 下新建 `application-secret.yml`（已被 git 忽略），填写数据库连接：

   ```yaml
   fifteen-hundun:
     mysql:
       url: jdbc:mysql://localhost:3306/fifteen_hundun?useUnicode=true&characterEncoding=utf-8&useSSL=false&allowPublicKeyRetrieval=true
       username: 你的数据库账号
       password: 你的数据库密码
   ```

3. 启动后端（首次需要先打包）：

   ```bash
   cd back-end/fifteen-hundun
   mvn -DskipTests package
   REDIS_EMBEDDED=true JWT_SECRET=至少32字节的随机字符串 java -jar target/fifteen-hundun-0.0.1-SNAPSHOT.jar
   ```

   首次启动时，如果设置 `BOOTSTRAP_ADMIN_PASSWORD`，且库里没有任何超级管理员，会自动创建用户名为 `admin` 的超级管理员。

4. 启动前端，打开 <http://localhost:5577>：

   ```bash
   cd front-end/hundun-front
   pnpm install
   pnpm dev
   ```

## 测试

后端测试需要本机 6379 端口上有 Redis（按上面的方式启动过一次本地后端即可）。

```bash
# 后端
cd back-end/fifteen-hundun && mvn test

# 前端
cd front-end/hundun-front && pnpm test
```

接口说明见 [docs/API.md](docs/API.md)。

## 部署到服务器（可选）

日常使用只需要[在自己的电脑上运行](#在自己的电脑上运行)。如果以后想部署到服务器，`deploy/` 目录提供了两种方式，都需要你有一个域名，并通过 Cloudflare Tunnel 或其他反向代理转发到服务器的 `127.0.0.1:8080`。

| 文件 | 用途 |
| --- | --- |
| `deploy/docker-compose.yml` | MySQL、Redis、后端、网页、每日备份五个服务 |
| `deploy/.env.example` | 需要填写的密钥和开关 |
| `deploy/schema.sql` | 只有表结构的初始化脚本 |
| `deploy/smoke-test.sh` | 部署后检查主要接口是否正常 |
| `deploy/native/` | 不用 Docker 时的构建、启停、建表、备份脚本 |

部署步骤：

```bash
cd deploy
cp .env.example .env      # 然后编辑，填上密钥
docker compose up -d --build
./smoke-test.sh           # 可选：检查服务是否正常
```

### 环境变量

| 变量 | 必填 | 说明 |
| --- | --- | --- |
| `MYSQL_ROOT_PASSWORD` | 是 | 数据库密码 |
| `REDIS_PASSWORD` | 是 | Redis 密码 |
| `JWT_SECRET` | 是 | 登录令牌的签名密钥，至少 32 字节 |
| `BOOTSTRAP_ADMIN_PASSWORD` | 否 | 首个管理员的密码，只在库里没有超级管理员时生效；创建后建议删除 |
| `TURNSTILE_ENABLED` | 否 | 是否开启注册人机验证，默认关闭；正式使用前建议开启 |
| `TURNSTILE_SITE_KEY` / `TURNSTILE_SECRET_KEY` | 否 | Turnstile 的站点密钥和密钥 |
| `TRUSTED_PROXIES` | 否 | 可信代理的地址范围，只有来自这些地址的请求才会读取访客的真实 IP |

## 目录结构

```
back-end/fifteen-hundun/     Spring Boot 后端
  module/share/              分享功能：接口、服务、数据访问
  module/auth/               登录与注册
  module/user/               用户与反馈
  module/admin/              后台管理
  common/                    配置、常量、工具类、异常处理
front-end/hundun-front/      Vue 3 前端
  src/views/share/           论坛页面：时间流、我的分享、我的收藏、通知、发布
  src/views/admin/            后台管理
  src/views/login/           登录与注册
local/                        在自己电脑上运行：build.bat（构建）、start.bat（启动）
deploy/                      部署配置与脚本
design/                      页面设计稿
docs/API.md                  接口文档
```

## 后续计划

按优先级排列：标签、热门。评论、通知和搜索已完成。

## 许可证

沿用原项目的 [木兰宽松许可证，第 2 版](LICENSE)。
