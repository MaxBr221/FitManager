import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  clearAuthStorage,
  getAccessToken,
  getSelectedAcademyId,
  setAccessToken,
  setSelectedAcademyId,
} from './storage.ts';

describe('auth storage', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    window.sessionStorage.clear();
  });

  it('persists, trims and clears accessToken and selectedAcademyId in sessionStorage', () => {
    expect(getAccessToken()).toBeNull();
    expect(getSelectedAcademyId()).toBeNull();

    setAccessToken('jwt-token-123');
    setSelectedAcademyId('academy-alpha');
    expect(getAccessToken()).toBe('jwt-token-123');
    expect(getSelectedAcademyId()).toBe('academy-alpha');

    setAccessToken('   ');
    expect(getAccessToken()).toBeNull();
    expect(getSelectedAcademyId()).toBe('academy-alpha');

    clearAuthStorage();
    expect(getAccessToken()).toBeNull();
    expect(getSelectedAcademyId()).toBeNull();
  });

  it('fails gracefully when sessionStorage throws SecurityError or QuotaExceededError', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('quota', 'QuotaExceededError');
    });
    vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError');
    });

    expect(getAccessToken()).toBeNull();
    expect(() => setAccessToken('tok')).not.toThrow();
    expect(() => clearAuthStorage()).not.toThrow();
  });
});
