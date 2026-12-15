import type { AuthClient } from '@/auth/types';

export const isDemo = import.meta.env.VITE_DEMO_MODE === 'true';

export async function installDemo(): Promise<AuthClient> {
  const { demoAuthClient } = await import('./auth');
  const { installDemoAdapter } = await import('./adapter');
  const { installDemoFetch } = await import('./fetch');
  const { runSeedIfNeeded } = await import('./seed');

  installDemoAdapter();
  installDemoFetch();
  await runSeedIfNeeded();

  return demoAuthClient;
}
