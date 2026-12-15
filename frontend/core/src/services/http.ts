import axios from 'axios';
import { getAccessToken } from '@/auth';

const api = axios.create({
  baseURL: window.__config.apiUrl || '/api/v1',
  headers: {
    'Content-Type': 'application/json',
  },
});

api.interceptors.request.use(
  async (config) => {
    if (config.headers.Authorization) return config;
    const token = await getAccessToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

export default api;
