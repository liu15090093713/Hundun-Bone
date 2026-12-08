// 轻量网页服务：托管前端静态文件（单页应用回退），并把 /api 转发给后端。
// 代替 Nginx，只依赖 Node 内置模块。需要 Node 20.11 及以上。
//
// 环境变量：
//   WEB_PORT      监听端口，默认 8080
//   WEB_HOST      监听地址，默认 127.0.0.1（只允许本机访问，对外由 Cloudflare Tunnel 转发）
//   API_UPSTREAM  后端地址，默认 http://127.0.0.1:5758
//   STATIC_ROOT   前端构建产物目录，默认 ./run/web
import http from 'node:http'
import { createReadStream, existsSync, statSync } from 'node:fs'
import { extname, join, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = fileURLToPath(new URL('.', import.meta.url))

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.gif': 'image/gif',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.txt': 'text/plain; charset=utf-8',
  '.map': 'application/json; charset=utf-8'
}

function sendFile(res, root, filePath, headOnly) {
  const ext = extname(filePath).toLowerCase()
  const cacheable = filePath.includes(`${sep}assets${sep}`)
  res.writeHead(200, {
    'Content-Type': MIME[ext] || 'application/octet-stream',
    'Content-Length': statSync(filePath).size,
    'Cache-Control': cacheable ? 'public, max-age=2592000, immutable' : 'no-cache',
    'X-Content-Type-Options': 'nosniff'
  })
  if (headOnly) return res.end()
  createReadStream(filePath).on('error', () => res.destroy()).pipe(res)
}

function serveStatic(req, res, url, root) {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405, { 'Content-Type': 'text/plain; charset=utf-8' })
    return res.end('Method Not Allowed')
  }
  let decoded
  try {
    decoded = decodeURIComponent(url.pathname)
  } catch (e) {
    res.writeHead(400)
    return res.end('Bad Request')
  }
  const target = resolve(join(root, decoded))
  // 目录穿越防护：解析后的路径必须仍在静态目录内
  if (target !== root && !target.startsWith(root + sep)) {
    res.writeHead(403)
    return res.end('Forbidden')
  }
  let file = target
  if (!existsSync(file) || !statSync(file).isFile()) {
    // 单页应用：前端路由（/login、/user/feed 等）统一回退到 index.html
    file = join(root, 'index.html')
  }
  if (!existsSync(file)) {
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' })
    return res.end('前端尚未构建：请先运行 setup.sh')
  }
  sendFile(res, root, file, req.method === 'HEAD')
}

function proxy(req, res, url, upstreamBase) {
  // /api/xxx -> http://upstream/xxx（去掉 /api 前缀）
  const target = new URL(upstreamBase)
  target.pathname = url.pathname === '/api' ? '/' : url.pathname.slice(4)
  target.search = url.search
  const headers = { ...req.headers, host: target.host }
  const upstream = http.request(target, { method: req.method, headers, timeout: 30000 }, (up) => {
    res.writeHead(up.statusCode, up.statusMessage, up.headers)
    up.pipe(res)
  })
  upstream.on('timeout', () => upstream.destroy(new Error('upstream timeout')))
  upstream.on('error', (err) => {
    if (!res.headersSent) {
      res.writeHead(502, { 'Content-Type': 'application/json; charset=utf-8' })
      res.end(JSON.stringify({ code: 502, message: '后端暂时不可用，请稍后重试', data: null }))
    } else {
      res.destroy()
    }
    console.error(`[proxy] ${req.method} ${url.pathname} 失败: ${err.message}`)
  })
  req.pipe(upstream)
}

export function createServer(options = {}) {
  // 配置在创建服务时读取（而不是模块加载时），便于测试与多次实例化
  const root = resolve(options.staticRoot || process.env.STATIC_ROOT || join(HERE, 'run', 'web'))
  const upstreamBase = options.apiUpstream || process.env.API_UPSTREAM || 'http://127.0.0.1:5758'
  return http.createServer((req, res) => {
    const url = new URL(req.url, 'http://localhost')
    if (url.pathname === '/api' || url.pathname.startsWith('/api/')) return proxy(req, res, url, upstreamBase)
    return serveStatic(req, res, url, root)
  })
}

// 直接运行本文件时启动服务；被测试引用时不自动启动
if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.env.WEB_PORT || 8080)
  const host = process.env.WEB_HOST || '127.0.0.1'
  const server = createServer()
  server.listen(port, host, () => {
    console.log(`网页服务已启动 http://${host}:${port}  静态目录 ${resolve(process.env.STATIC_ROOT || join(HERE, 'run', 'web'))}  后端 ${process.env.API_UPSTREAM || 'http://127.0.0.1:5758'}`)
  })
  for (const sig of ['SIGTERM', 'SIGINT']) {
    process.on(sig, () => server.close(() => process.exit(0)))
  }
}
