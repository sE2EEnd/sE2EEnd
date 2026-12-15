import { useState, type FormEvent } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { isAxiosError } from 'axios';
import { AlertCircle, Loader2, LogIn, Shield } from 'lucide-react';
import { getAuthClient, useAuth } from '@/auth';
import { SimpleAuthClient } from '@/auth/SimpleAuthClient';
import { sanitizeReturnTo, toRouterPath } from '@/auth/returnTo';
import AppLogo from '@/components/AppLogo';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';

const basePath = import.meta.env.BASE_URL;

/** Translated error message for a failed sign-in. */
function useSignInError() {
  const { t } = useTranslation();
  return (error: unknown): string => {
    const status = isAxiosError(error) ? error.response?.status : undefined;
    if (status === 401) return t('login.invalidCredentials');
    if (status === 429) {
      const retryAfter = Number(isAxiosError(error) ? error.response?.headers['retry-after'] : undefined);
      return Number.isFinite(retryAfter) && retryAfter > 0
        ? t('login.tooManyAttemptsRetry', { minutes: Math.ceil(retryAfter / 60) })
        : t('login.tooManyAttempts');
    }
    return t('login.failed');
  };
}

/** Login form of the simple authentication mode (AUTH_MODE=simple). */
export default function LoginPage() {
  const { t } = useTranslation();
  const { authenticated } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const signInError = useSignInError();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const client = getAuthClient();
  if (!(client instanceof SimpleAuthClient)) {
    return <Navigate to="/" replace />;
  }
  if (authenticated && !submitting) {
    return <Navigate to={toRouterPath(sanitizeReturnTo(searchParams.get('returnTo'), basePath), basePath)} replace />;
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await client.signIn(username.trim(), password);
      const target = client.takeReturnTo(searchParams.get('returnTo'));
      navigate(toRouterPath(target, basePath), { replace: true });
    } catch (err) {
      setError(signInError(err));
      setPassword('');
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-gradient-to-br-primary flex items-center justify-center p-4">
      <div className="w-full max-w-md space-y-6">
        <div className="flex justify-center">
          <AppLogo />
        </div>

        <Card className="shadow-2xl">
          <CardHeader>
            <CardTitle className="text-xl text-gray-900 dark:text-gray-100">{t('login.title')}</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={(event) => { void handleSubmit(event); }} className="space-y-4" noValidate>
              <div>
                <label htmlFor="login-username" className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-2">
                  {t('login.username')}
                </label>
                <Input
                  id="login-username"
                  name="username"
                  autoComplete="username"
                  autoFocus
                  required
                  value={username}
                  onChange={(event) => setUsername(event.target.value)}
                  disabled={submitting}
                />
              </div>

              <div>
                <label htmlFor="login-password" className="block text-sm font-medium text-gray-700 dark:text-gray-300 mb-2">
                  {t('login.password')}
                </label>
                <Input
                  id="login-password"
                  name="password"
                  type="password"
                  autoComplete="current-password"
                  required
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  disabled={submitting}
                />
              </div>

              {error && (
                <Alert variant="error">
                  <AlertCircle className="w-5 h-5" />
                  <span className="text-sm font-medium">{error}</span>
                </Alert>
              )}

              <Button
                type="submit"
                className="w-full text-white font-semibold"
                disabled={submitting || username.trim() === '' || password === ''}
              >
                {submitting ? <Loader2 className="animate-spin" /> : <LogIn />}
                {t('login.submit')}
              </Button>
            </form>
          </CardContent>
        </Card>

        <div className="flex items-center justify-center gap-2 text-sm text-blue-100">
          <Shield className="w-4 h-4" />
          <span>{t('login.e2eeNotice')}</span>
        </div>
      </div>
    </div>
  );
}
