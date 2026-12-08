# 构建阶段：安装依赖并打包静态文件
FROM node:22-alpine AS build
WORKDIR /app

# 国内访问 npm 官方源较慢
RUN npm config set registry https://registry.npmmirror.com \
    && npm install -g pnpm@10

# 先只拷依赖清单，依赖层可以缓存
COPY package.json pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile

COPY . .
RUN pnpm build

# 运行阶段：Nginx 托管静态文件，并把 /api 转发给后端
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
