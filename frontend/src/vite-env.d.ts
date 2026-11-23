/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Base URL of the backend API. Set in frontend/.env (see .env.example). */
  readonly VITE_API_BASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
