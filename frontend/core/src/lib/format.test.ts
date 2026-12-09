import { describe, it, expect } from 'vitest';
import { formatBytes } from './format';

describe('formatBytes', () => {
  it('formats 0 as "0 B"', () => {
    expect(formatBytes(0)).toBe('0 B');
  });

  it('formats 1 byte', () => {
    expect(formatBytes(1)).toBe('1.0 B');
  });

  it('formats 1023 bytes without rolling over to KB', () => {
    expect(formatBytes(1023)).toBe('1023.0 B');
  });

  it('formats 1024 bytes as 1.0 KB', () => {
    expect(formatBytes(1024)).toBe('1.0 KB');
  });

  it('formats 1536 bytes as 1.5 KB', () => {
    expect(formatBytes(1536)).toBe('1.5 KB');
  });

  it('formats exactly 1 MB', () => {
    expect(formatBytes(1024 ** 2)).toBe('1.0 MB');
  });

  it('formats exactly 1 GB', () => {
    expect(formatBytes(1024 ** 3)).toBe('1.0 GB');
  });

  it('formats exactly 1 TB', () => {
    expect(formatBytes(1024 ** 4)).toBe('1.0 TB');
  });

  // Edge cases whose current behavior looks wrong; intentionally not fixed here.
  it.todo('values below 1 (e.g. 0.5) should return a sane "0.5 B" (currently yields "512.0 undefined": negative unit index)');
  it.todo('negative values (e.g. -1) should return a sane string such as "-1.0 B" (currently yields "NaN undefined")');
  it.todo('values >= 1024 TB should still use the largest unit "TB" (currently yields "undefined" unit)');
});
