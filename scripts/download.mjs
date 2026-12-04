// 轻量下载器：PowerShell 的 Invoke-WebRequest 在部分受限环境下 TLS 初始化失败，
// 而 Node 的 fetch 可用。用法：node scripts/download.mjs <url> <目标文件> [--force]
import { createWriteStream } from 'node:fs'
import { mkdir, stat, rm } from 'node:fs/promises'
import { dirname } from 'node:path'
import { Readable } from 'node:stream'
import { pipeline } from 'node:stream/promises'

const args = process.argv.slice(2)
const force = args.includes('--force')
const [url, dest] = args.filter((arg) => arg !== '--force')

if (!url || !dest) {
  console.error('用法: node scripts/download.mjs <url> <目标文件> [--force]')
  process.exit(2)
}

if (!force) {
  try {
    const info = await stat(dest)
    if (info.size > 1024 * 1024) {
      console.log(`[download] 已存在，跳过: ${dest} (${(info.size / 1024 / 1024).toFixed(1)} MB)`)
      process.exit(0)
    }
  } catch {
    // 文件不存在，继续下载
  }
}

console.log(`[download] ${url}`)
const response = await fetch(url, { redirect: 'follow' })
if (!response.ok || !response.body) {
  throw new Error(`下载失败: HTTP ${response.status} ${response.statusText}`)
}

await mkdir(dirname(dest), { recursive: true })
await rm(dest, { force: true })
await pipeline(Readable.fromWeb(response.body), createWriteStream(dest))
const info = await stat(dest)
console.log(`[download] 完成: ${dest} (${(info.size / 1024 / 1024).toFixed(1)} MB)`)