/**
 * Liest den Anmelde-Code aus einem QR-Code-Link. Neue QR-Codes tragen ihn im Fragment
 * (`…/zeiterfassung/#token=…`, das schickt der Browser nie an den Server), alte
 * ausgedruckte noch als `?token=…`. Beides wird gelesen (Fragment zuerst).
 *
 * `bereinigt` ist Pfad + Abfrage + Fragment ohne den Code, für `history.replaceState`;
 * `null`, wenn in der Adresse kein Code stand.
 */
export function codeAusAdresse(href: string): { code: string | null; bereinigt: string | null } {
  let url: URL
  try {
    url = new URL(href)
  } catch {
    return { code: null, bereinigt: null }
  }

  const fragment = new URLSearchParams(url.hash.replace(/^#/, ''))
  const imFragment = fragment.has('token')
  const inAbfrage = url.searchParams.has('token')
  if (!imFragment && !inAbfrage) return { code: null, bereinigt: null }

  const roh = (imFragment ? fragment.get('token') : url.searchParams.get('token')) ?? ''
  fragment.delete('token')
  url.searchParams.delete('token')
  const restFragment = fragment.toString()
  const bereinigt = url.pathname + url.search + (restFragment ? `#${restFragment}` : '')
  const code = roh.trim()
  return { code: code || null, bereinigt }
}

/** Gescannter QR-Inhalt: Code aus dem Link, sonst der Text selbst (Code ohne Link). */
export function codeAusScan(text: string): string {
  return codeAusAdresse(text.trim()).code ?? text.trim()
}
