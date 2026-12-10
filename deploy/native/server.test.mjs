// 网页服务的单元测试。运行：node --test deploy/native/server.test.mjs
import { test, before, after } from 'node:test'
import assert from 'node:assert/strict'
import http from 'node:http'
import { mkdtempSync, mkdirSync, writeFileSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { createServer } from './server.mjs'

let web
let upstream
let root
const base = {}

before(async () => {
  // 假的后端：把收到的路径、方法和请求头原样返回，用来验证转发是否正确
  upstream = http.createServer((req, res) => {
    let body = ''
    req.on('data', (c) => (body += c))
    req.on('end', () => {
      res.writeHead(200, { 'Content-Type': 'application/json' })
      res.end(JSON.stringify({ method: req.method, url: req.url, cf: req.headers['cf-connecting-ip'] || null, body }))
    })
  })
  await new Promise((r) => upstream.listen(0, '127.0.0.1', r))

  root = mkdtempSync(join(tmpdir(), 'hundun-web-'))
  writeFileSync(join(root, 'index.html'), '<html>spa</html>')
  mkdirSync(join(root, 'assets'))
  writeFileSync(join(root, 'assets', 'app.js'), 'console.log(1)')

  process.env.STATIC_ROOT = root
  process.env.API_UPSTREAM = `http://127.0.0.1:${upstream.address().port}`
  web = createServer()
  await new Promise((r) => web.listen(0, '127.0.0.1', r))
  base.url = `http://127.0.0.1:${web.address().port}`
})

after(async () => {
  await new Promise((r) => web.close(r))
  await new Promise((r) => upstream.close(r))
  rmSync(root, { recursive: true, force: true })
})

test('静态文件按类型返回并可长期缓存', async () => {
  const res = await fetch(`${base.url}/assets/app.js`)
  assert.equal(res.status, 200)
  assert.match(res.headers.get('content-type'), /javascript/)
  assert.match(res.headers.get('cache-control'), /immutable/)
  assert.equal(await res.text(), 'console.log(1)')
})

test('前端路由回退到 index.html', async () => {
  for (const path of ['/', '/login', '/user/feed', '/user/shares/12']) {
    const res = await fetch(`${base.url}${path}`)
    assert.equal(res.status, 200, path)
    assert.equal(await res.text(), '<html>spa</html>')
  }
})

test('目录穿越被拒绝', async () => {
  const res = await fetch(`${base.url}/..%2F..%2Fetc%2Fpasswd`)
  assert.equal(res.status, 403)
})

test('/api 请求保留前缀转发，请求头与请求体保留', async () => {
  const res = await fetch(`${base.url}/api/share?page=2`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'CF-Connecting-IP': '203.0.113.9' },
    body: '{"a":1}'
  })
  assert.equal(res.status, 200)
  assert.deepEqual(await res.json(), {
    method: 'POST',
    url: '/api/share?page=2',
    cf: '203.0.113.9',
    body: '{"a":1}'
  })
})

test('后端不可用时返回 502 而不是挂起', async () => {
  await new Promise((r) => upstream.close(r))
  const res = await fetch(`${base.url}/api/share/feed`)
  assert.equal(res.status, 502)
  const json = await res.json()
  assert.equal(json.code, 502)
})
