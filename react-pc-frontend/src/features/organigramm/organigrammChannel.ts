/** Sagt anderen Tabs, dass das Organigramm gespeichert wurde (Vorschau unter Firma lädt dann neu). */
const KANAL = 'organigramm-aenderungen';
const GESPEICHERT = 'organigramm-gespeichert';

let kanal: BroadcastChannel | null = null;

function holeKanal(): BroadcastChannel | null {
  if (!kanal && typeof BroadcastChannel !== 'undefined') kanal = new BroadcastChannel(KANAL);
  return kanal;
}

export function meldeOrganigrammGespeichert(): void {
  holeKanal()?.postMessage(GESPEICHERT);
}

export function beiOrganigrammGespeichert(rueckruf: () => void): () => void {
  const k = holeKanal();
  if (!k) return () => {};
  const hoere = (e: MessageEvent) => { if (e.data === GESPEICHERT) rueckruf(); };
  k.addEventListener('message', hoere);
  return () => k.removeEventListener('message', hoere);
}
