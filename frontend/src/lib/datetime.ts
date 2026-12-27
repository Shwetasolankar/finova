/**
 * The user picks a date and time in THEIR timezone (e.g. Asia/Kolkata); the server stores exact UTC instants.
 * These helpers convert between the two without relying on the browser's own timezone.
 */
function parts(date: Date, timeZone: string): Record<string, number> {
  const f = new Intl.DateTimeFormat('en-CA', {
    timeZone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', second: '2-digit',
  });
  const out: Record<string, number> = {};
  for (const p of f.formatToParts(date)) if (p.type !== 'literal') out[p.type] = Number(p.value);
  return out;
}

/** How far the timezone is ahead of UTC at this moment, in milliseconds. */
function offsetMs(date: Date, timeZone: string): number {
  const p = parts(date, timeZone);
  const asUtc = Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second);
  return asUtc - Math.floor(date.getTime() / 1000) * 1000;
}

/** "2026-12-01T00:30" typed in Asia/Kolkata -> "2026-11-30T19:00:00.000Z" */
export function zonedLocalToIso(local: string, timeZone: string): string {
  const [d, t] = local.split('T');
  const [y, m, day] = d.split('-').map(Number);
  const [h, min] = t.split(':').map(Number);
  const guess = Date.UTC(y, m - 1, day, h, min);
  let ts = guess - offsetMs(new Date(guess), timeZone);
  ts = guess - offsetMs(new Date(ts), timeZone); // second pass handles daylight-saving changes
  return new Date(ts).toISOString();
}

/** "2026-11-30T19:00:00Z" -> "2026-12-01T00:30" in Asia/Kolkata (the format of <input type="datetime-local">). */
export function isoToZonedLocal(iso: string, timeZone: string): string {
  const p = parts(new Date(iso), timeZone);
  const pad = (n: number, l = 2) => String(n).padStart(l, '0');
  return `${p.year}-${pad(p.month)}-${pad(p.day)}T${pad(p.hour)}:${pad(p.minute)}`;
}

export function nowLocal(timeZone: string): string {
  return isoToZonedLocal(new Date().toISOString(), timeZone);
}
