// The preference is local to a browser and a signed-in administrator.
// Always resolve it against the current directory before filling a form.
export function preferredDepot(userId: number | undefined, hubs: {code: string}[]): string {
  if (!userId) return '';
  try {
    const saved = localStorage.getItem('smartlogistics.depot.' + userId);
    return hubs.find(h => h.code === saved)?.code ?? '';
  } catch {
    return '';
  }
}

export function saveDepot(userId: number, code: string): void {
  const key = 'smartlogistics.depot.' + userId;
  if (code) localStorage.setItem(key, code);
  else localStorage.removeItem(key);
}
