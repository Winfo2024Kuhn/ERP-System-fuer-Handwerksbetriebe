/** Adresse, die den Reiter „Wareneingang“ mit dieser Lieferung öffnet. Dasselbe Ziel wie in der Glocke. */
export const lieferungPfad = (id: number) => `/bestellungen?tab=wareneingang&lieferung=${encodeURIComponent(id)}`;
