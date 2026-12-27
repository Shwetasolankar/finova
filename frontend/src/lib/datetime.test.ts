import { isoToZonedLocal, zonedLocalToIso } from './datetime';

describe('timezone conversion', () => {
  it('turns a time typed in India into the right UTC instant', () => {
    expect(zonedLocalToIso('2026-12-01T00:30', 'Asia/Kolkata')).toBe('2026-11-30T19:00:00.000Z');
  });

  it('turns a UTC instant back into the local time for the input field', () => {
    expect(isoToZonedLocal('2026-11-30T19:00:00Z', 'Asia/Kolkata')).toBe('2026-12-01T00:30');
  });

  it('handles daylight saving time (New York is UTC-4 in July and UTC-5 in December)', () => {
    expect(zonedLocalToIso('2026-07-01T12:00', 'America/New_York')).toBe('2026-07-01T16:00:00.000Z');
    expect(zonedLocalToIso('2026-12-01T12:00', 'America/New_York')).toBe('2026-12-01T17:00:00.000Z');
  });

  it('round-trips without drifting', () => {
    for (const zone of ['Asia/Kolkata', 'America/New_York', 'Europe/London', 'Australia/Sydney', 'UTC']) {
      const local = '2026-03-15T09:45';
      expect(isoToZonedLocal(zonedLocalToIso(local, zone), zone)).toBe(local);
    }
  });
});
