import { describe, expect, it } from 'vitest';
import { resolveApiBaseUrl } from './env';

describe('resolveApiBaseUrl', () => {
  it('returns the local backend default when VITE_API_BASE_URL is missing or blank', () => {
    expect(resolveApiBaseUrl(undefined)).toBe('http://localhost:8080');
    expect(resolveApiBaseUrl('')).toBe('http://localhost:8080');
    expect(resolveApiBaseUrl('   ')).toBe('http://localhost:8080');
  });

  it('trims whitespace and trailing slashes from valid HTTP/HTTPS URLs', () => {
    expect(resolveApiBaseUrl(' https://api.fitmanager.app/ ')).toBe(
      'https://api.fitmanager.app',
    );
    expect(resolveApiBaseUrl('http://localhost:8080///')).toBe(
      'http://localhost:8080',
    );
  });

  it('throws an explicit error for malformed URLs or unsupported protocols', () => {
    expect(() => resolveApiBaseUrl('not-a-url')).toThrow(/VITE_API_BASE_URL/i);
    expect(() => resolveApiBaseUrl('ftp://api.fitmanager.app')).toThrow(
      /VITE_API_BASE_URL/i,
    );
  });
});
