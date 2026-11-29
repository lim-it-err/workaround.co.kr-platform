import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// TKT-221·TKT-224: 환승 홀 부팅 로그의 버전 문자열.
// 1) 환경값 RELEASE_VERSION 이 비어 있지 않으면 그 값(덮어쓰기용).
// 2) 아니면 저장소 루트 VERSION 파일(첫 줄 trim) — 릴리스 버전의 단일 출처. 릴리스 PR 에서 PM 이 올린다.
// 3) 파일이 없으면 빈 값 → 버전 없이 「기동」.
const VERSION_FILE = fileURLToPath(new URL('../VERSION', import.meta.url))

function readVersion() {
  const override = (process.env.RELEASE_VERSION || '').trim()
  if (override) return override
  try {
    return readFileSync(VERSION_FILE, 'utf8').split('\n')[0].trim()
  } catch {
    return ''
  }
}

// TKT-248: 로컬 7000 에서도 Pages 와 같은 주소(/advisor/)로 Advisor 를 연다.
// Advisor vite(5173, --base /advisor/)로 넘기고, 꺼져 있으면 메인으로 튕기는 대신 한국어 안내 한 장(503)을 보인다.
const ADVISOR_OFF_HTML = `<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>어드바이저가 꺼져 있습니다</title><style>body{font-family:system-ui,sans-serif;margin:0;min-height:100vh;display:grid;place-items:center;background:#f6f5f2;color:#1f2328}main{padding:24px;max-width:480px}code{background:#e9e7e1;padding:2px 6px;border-radius:4px}@media(prefers-color-scheme:dark){body{background:#16181b;color:#e6e6e6}code{background:#2a2d31}}</style></head><body><main><h1>어드바이저가 꺼져 있습니다</h1><p>터미널에서 <code>tools/local-start.sh advisor</code> 를 실행한 뒤 새로고침하세요.</p><p><a href="/">환승 홀로 돌아가기</a></p></main></body></html>`

export default defineConfig({
  plugins: [vue()],
  define: {
    __APP_VERSION__: JSON.stringify(readVersion())
  },
  server: {
    port: 7000,
    host: '0.0.0.0',
    allowedHosts: ['.trycloudflare.com'],
    proxy: {
      '/api': 'http://localhost:8080',
      '/advisor': {
        target: 'http://127.0.0.1:5173',
        ws: true,
        configure(proxy) {
          proxy.on('error', (_err, _req, res) => {
            if (!res || typeof res.writeHead !== 'function' || res.headersSent) return
            res.writeHead(503, { 'Content-Type': 'text/html; charset=utf-8' })
            res.end(ADVISOR_OFF_HTML)
          })
        }
      }
    }
  }
})
