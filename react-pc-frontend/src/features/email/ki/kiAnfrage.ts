/** Der Server hat begründet abgelehnt (HTTP 400) oder die Funktion ist aus (HTTP 503); `meldung` ist für den Nutzer gedacht. */
export interface KiAblehnung { status: 'abgelehnt'; meldung: string }

/**
 * Schickt eine Anfrage an die E-Mail-KI. Liefert die Antwort oder eine begründete Ablehnung;
 * wirft bei allen anderen Fehlern, die Meldung zeigt dann der Aufrufer.
 */
export async function frageMailKi(url: string, body: unknown, signal?: AbortSignal): Promise<{ status: 'ok'; daten: Record<string, unknown> } | KiAblehnung> {
    const res = await fetch(url, {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body), ...(signal ? { signal } : {}),
    });
    if (res.status === 400 || res.status === 503) {
        const daten = await res.json().catch(() => null) as { message?: unknown } | null;
        const meldung = typeof daten?.message === 'string' ? daten.message.trim() : '';
        if (meldung) return { status: 'abgelehnt', meldung };
    }
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return { status: 'ok', daten: (await res.json() as Record<string, unknown> | null) ?? {} };
}
