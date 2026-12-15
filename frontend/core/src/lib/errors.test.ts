import { describe, it, expect } from 'vitest';
import { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';
import { getApiErrorMessage } from './errors';

function axiosError(data: unknown): AxiosError {
  const config = { headers: {} } as InternalAxiosRequestConfig;
  const response = { data, status: 400, statusText: 'Bad Request', headers: {}, config } as AxiosResponse;
  return new AxiosError('Request failed', 'ERR_BAD_REQUEST', config, undefined, response);
}

describe('getApiErrorMessage', () => {
  const fallback = 'Something went wrong';

  it('returns response.data.message for an Axios error', () => {
    expect(getApiErrorMessage(axiosError({ message: 'File too large' }), fallback)).toBe('File too large');
  });

  it('returns the fallback for an Axios error without message', () => {
    expect(getApiErrorMessage(axiosError({}), fallback)).toBe(fallback);
  });

  it('returns the fallback for an Axios error without response', () => {
    expect(getApiErrorMessage(new AxiosError('Network Error'), fallback)).toBe(fallback);
  });

  it('returns the fallback for a plain Error', () => {
    expect(getApiErrorMessage(new Error('boom'), fallback)).toBe(fallback);
  });

  it('returns the fallback for a string', () => {
    expect(getApiErrorMessage('boom', fallback)).toBe(fallback);
  });

  it('returns the fallback for undefined', () => {
    expect(getApiErrorMessage(undefined, fallback)).toBe(fallback);
  });

  it('converts a non-string message to a string', () => {
    expect(getApiErrorMessage(axiosError({ message: 42 }), fallback)).toBe('42');
  });
});
