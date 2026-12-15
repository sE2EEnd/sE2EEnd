import { createBrowserRouter, RouterProvider, Navigate } from 'react-router-dom';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from './auth';
import Layout from './components/Layout';
import ProtectedAdminRoute from './components/ProtectedAdminRoute';
import DashboardPage from './features/dashboard/DashboardPage';
import UploadPage from './features/upload/UploadPage';
import ProfilePage from './features/profile/ProfilePage';
import DownloadPage from './features/download/DownloadPage';
import AdminPage from './features/admin/AdminPage';
import NotFoundPage from './features/not-found/NotFoundPage';
import LoginPage from './features/auth/LoginPage';
import { isLoginPath } from './auth/returnTo';
import { config, resolveAuthMode } from './config';
import { ThemeProvider } from './contexts/ThemeContext';
import { DarkModeProvider, useDarkMode } from './contexts/DarkModeContext';
import { TooltipProvider } from './components/ui/tooltip';
import { configApi } from './services/api';
import type { ThemeConfig } from './services/api';
import { AlertCircle, Loader2 } from 'lucide-react';
import { Toaster } from 'sonner';

const basename = import.meta.env.BASE_URL.replace(/\/$/, '');
const simpleAuth = resolveAuthMode(config) === 'simple';

// Created on first render, once auth is initialized: the login callback (/auth/callback) has then
// already been replaced by the page the user asked for, which the router reads only at creation.
const createRouter = () => createBrowserRouter(
  [
    {
      path: '/download/:accessId',
      element: <DownloadPage />,
    },
    // Built-in login form, simple authentication mode only.
    ...(simpleAuth ? [{ path: '/login', element: <LoginPage /> }] : []),
    {
      element: <Layout />,
      children: [
        { path: '/', element: <Navigate to="/dashboard" replace /> },
        { path: '/dashboard', element: <DashboardPage /> },
        { path: '/upload', element: <UploadPage /> },
        {
          path: '/admin',
          element: (
            <ProtectedAdminRoute>
              <AdminPage />
            </ProtectedAdminRoute>
          ),
        },
        { path: '/profile', element: <ProfilePage /> },
      ],
    },
    { path: '*', element: <NotFoundPage /> },
  ],
  { basename },
);

function App() {
  const { initialized, authenticated, error, login } = useAuth();
  const { t } = useTranslation();
  const loginStarted = useRef(false);
  const [loginFailed, setLoginFailed] = useState(false);
  const [instanceConfig, setInstanceConfig] = useState<ThemeConfig | null>(null);
  const [configLoading, setConfigLoading] = useState(true);

  useEffect(() => {
    configApi.getThemeConfig()
      .then(setInstanceConfig)
      .finally(() => setConfigLoading(false));
  }, []);

  const isDownloadRoute = window.location.pathname.includes('/download/');
  const isLoginRoute = simpleAuth && isLoginPath(window.location.pathname, import.meta.env.BASE_URL);
  const loginRequired = initialized && !configLoading && !error && !authenticated && !isLoginRoute
    && !(isDownloadRoute && !instanceConfig?.requireAuthForDownload);

  useEffect(() => {
    if (loginRequired && !loginStarted.current) {
      loginStarted.current = true;
      login().catch((err: unknown) => {
        // E.g. identity provider unreachable: show the error screen instead of an endless spinner.
        console.error('[auth] Login redirect failed', err);
        setLoginFailed(true);
      });
    }
  }, [loginRequired, login]);

  const retryLogin = () => {
    if (error) {
      login(import.meta.env.BASE_URL).catch((err: unknown) => {
        console.error('[auth] Login redirect failed', err);
        setLoginFailed(true);
      });
      return;
    }
    // Lets the effect above start the login redirect again.
    loginStarted.current = false;
    setLoginFailed(false);
  };

  if ((error || loginFailed) && !authenticated) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gradient-to-br-primary p-4">
        <div className="max-w-md w-full rounded-2xl bg-white dark:bg-gray-800 p-6 shadow-xl text-center space-y-4">
          <AlertCircle className="w-10 h-10 text-red-600 mx-auto" />
          <p className="text-gray-900 dark:text-gray-100 font-semibold">{t('auth.signInFailed')}</p>
          <button
            type="button"
            onClick={retryLogin}
            className="px-4 py-2.5 text-sm font-bold text-white rounded-xl bg-primary hover:bg-primary-dark"
          >
            {t('auth.retry')}
          </button>
        </div>
      </div>
    );
  }

  if (!initialized || configLoading || loginRequired) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gradient-to-br-primary">
        <Loader2 className="w-12 h-12 text-white animate-spin" />
      </div>
    );
  }

  return (
    <DarkModeProvider>
      <ThemeProvider>
        <TooltipProvider>
          <AppRouter />
          <SonnerToaster />
        </TooltipProvider>
      </ThemeProvider>
    </DarkModeProvider>
  );
}

function AppRouter() {
  const [router] = useState(createRouter);
  return <RouterProvider router={router} />;
}

function SonnerToaster() {
  const { isDark } = useDarkMode();
  return <Toaster richColors position="bottom-right" theme={isDark ? 'dark' : 'light'} />;
}

export default App;
