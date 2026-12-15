import './i18n.ts';
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.tsx'
import { registerStreamingServiceWorker } from './lib/streamDownload'
import { AuthProvider, setAuthClient, type AuthClient } from './auth'
import { config, resolveAuthConfig, resolveAuthMode } from './config'
// Static: also used by the login page.
import { SimpleAuthClient } from './auth/SimpleAuthClient'

registerStreamingServiceWorker()

async function createAuthClient(): Promise<AuthClient> {
  if (import.meta.env.VITE_DEMO_MODE === 'true') {
    const { installDemo } = await import('./demo');
    return installDemo();
  }
  if (resolveAuthMode(config) === 'simple') {
    return new SimpleAuthClient();
  }
  const { OidcAuthClient } = await import('./auth/OidcAuthClient');
  return new OidcAuthClient(resolveAuthConfig(config));
}

async function boot() {
  const authClient = await createAuthClient();
  setAuthClient(authClient);

  createRoot(document.getElementById('root')!).render(
    <StrictMode>
      <AuthProvider client={authClient}>
        <App />
      </AuthProvider>
    </StrictMode>,
  )

  await authClient.init();
}

boot().catch((err) => {
  console.error('[boot] Fatal error during initialization:', err);
});
