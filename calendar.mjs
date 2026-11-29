const DAY_MS = 86_400_000;

export function isoLocal(date = new Date()) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

export function shiftedDate(days, date = new Date()) {
  return isoLocal(new Date(date.getFullYear(), date.getMonth(), date.getDate() + days, 12));
}

export function daysUntil(iso, today = isoLocal()) {
  return Math.round((Date.parse(`${iso}T00:00:00Z`) - Date.parse(`${today}T00:00:00Z`)) / DAY_MS);
}
