// 通过正在运行的 Vite 开发服务器编译单文件组件，检查模板、脚本、样式和导入路径是否有错。
// 用法：node scripts/check-sfc.mjs src/views/user/Courts.vue [更多文件...]
// 环境变量 DEV_URL 可改服务器地址，默认 http://localhost:5199
const BASE = process.env.DEV_URL || 'http://localhost:5199'

async function get(url) {
  for (let i = 0; i < 5; i++) {
    let r
    try {
      r = await fetch(BASE + url, { headers: { accept: '*/*' } })
    } catch (e) {
      return { status: 0, text: `无法连接开发服务器 ${BASE}：${e.message}` }
    }
    // 504：依赖正在重新预构建，稍后重试
    if (r.status === 504) {
      await new Promise((s) => setTimeout(s, 2000))
      continue
    }
    return { status: r.status, text: await r.text() }
  }
  return { status: 504, text: '依赖预构建一直未完成，请稍后重试' }
}

function errorOf(text) {
  const m = text.match(/"message":"((?:[^"\\]|\\.)*)"/)
  if (m) {
    try {
      return JSON.parse(`"${m[1]}"`)
    } catch {
      return m[1]
    }
  }
  return text.slice(0, 2000)
}

function toUrl(arg) {
  const norm = arg.replace(/\\/g, '/')
  const m = norm.match(/(?:^|\/)(src\/.*)$/)
  return '/' + (m ? m[1] : norm.replace(/^\.?\//, ''))
}

let failed = 0
for (const arg of process.argv.slice(2)) {
  const url = toUrl(arg)
  const main = await get(url)
  if (main.status !== 200) {
    failed++
    console.log(`FAIL ${url} (HTTP ${main.status})\n${errorOf(main.text)}\n`)
    continue
  }
  const subs = [...main.text.matchAll(/import\s+"(\/[^"]+?\?vue&type=style[^"]*)"/g)].map((m) => m[1])
  let ok = true
  for (const s of subs) {
    const r = await get(s)
    if (r.status !== 200) {
      ok = false
      failed++
      console.log(`FAIL ${s} (HTTP ${r.status})\n${errorOf(r.text)}\n`)
    }
  }
  if (ok) console.log(`OK   ${url}  (样式块 ${subs.length} 个)`)
}
if (!process.argv[2]) console.log('用法：node scripts/check-sfc.mjs src/views/user/Courts.vue')
process.exit(failed ? 1 : 0)
