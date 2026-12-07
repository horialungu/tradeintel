import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

// In development /api is proxied to the gateway. The proxy adds the X-API-Key header itself, reading
// GATEWAY_API_KEY from the project's .env, so the key never reaches the browser or the JS bundle.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', '') // parent folder: tradeintel/.env
  const key = env.GATEWAY_API_KEY
  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target: 'http://localhost:8080',
          headers: key ? { 'X-API-Key': key } : {},
        },
      },
    },
  }
})