import { parsePostfach, parsePostfaecher, type PostfachDto, type PostfachSichtbarkeitRequest } from '../../../../features/email/postfach';
import { parseErrorMessage } from '../../settingsApi';

export const POSTFACH_LADEFEHLER = 'Postfächer konnten nicht geladen werden.';

export async function ladePostfaecher(signal: AbortSignal): Promise<PostfachDto[]> {
    const res = await fetch('/api/postfaecher', { signal }).catch(() => { throw new Error(POSTFACH_LADEFEHLER); });
    if (!res.ok) throw new Error(await parseErrorMessage(res, POSTFACH_LADEFEHLER));
    return parsePostfaecher(await res.json());
}

/** Liefert den neuen Stand oder `null`, wenn gespeichert ist, die Antwort aber kein Postfach enthält. */
export async function speichereSichtbarkeit(id: number, auswahl: PostfachSichtbarkeitRequest): Promise<PostfachDto | null> {
    const res = await fetch(`/api/postfaecher/${id}/sichtbarkeit`, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(auswahl),
    }).catch(() => { throw new Error('Verbindung zum Server fehlgeschlagen. Sichtbarkeit wurde nicht gespeichert.'); });
    if (!res.ok) throw new Error(await parseErrorMessage(res, 'Sichtbarkeit konnte nicht gespeichert werden.'));
    return parsePostfach(await res.json().catch(() => null));
}
