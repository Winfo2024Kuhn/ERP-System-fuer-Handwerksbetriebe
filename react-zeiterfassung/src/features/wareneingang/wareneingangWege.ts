export const WARENEINGANG_SEITE = '/wareneingang'

/** Kontrolle einer Lieferung, auch aus einem Scan heraus. */
export const kontrollAdresse = (lieferungId: number): string => `${WARENEINGANG_SEITE}/${lieferungId}`
