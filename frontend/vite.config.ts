import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// In development /api is proxied to the gateway, so the browser needs no CORS setup.
// Authentication is done with the JWT that the login page obtains and the app sends as a Bearer token.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080' } },
})