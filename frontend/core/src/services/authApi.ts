import api from './http';

/** Access token issued by the backend's built-in login (simple authentication mode). */
export interface AuthTokenResponse {
  token: string;
  /** Lifetime of the token, in seconds. */
  expiresIn: number;
}

export const authApi = {
  login: async (username: string, password: string): Promise<AuthTokenResponse> => {
    const response = await api.post<AuthTokenResponse>('/auth/login', { username, password });
    return response.data;
  },

  /** Exchanges a still valid token for a new one. The token is passed explicitly, not read from the auth client. */
  refresh: async (token: string): Promise<AuthTokenResponse> => {
    const response = await api.post<AuthTokenResponse>('/auth/refresh', null, {
      headers: { Authorization: `Bearer ${token}` },
    });
    return response.data;
  },
};
