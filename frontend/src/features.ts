/**
 * Features that belong to a later part of the project (the AI assistant with MCP tools) are hidden by default.
 * To show them, start the dev server with:   $env:VITE_SHOW_EXTRAS='true'; npm run dev
 * (or put VITE_SHOW_EXTRAS=true in frontend/.env.local). The backend is not affected by this switch.
 */
export const SHOW_EXTRAS = import.meta.env.VITE_SHOW_EXTRAS === 'true'