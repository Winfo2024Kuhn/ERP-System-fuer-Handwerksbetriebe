import type { Umsatzsteuer } from '../../../lib/umsatzsteuer';

/** Die Steuerarten, wie der Server sie meldet. Nur für Tests. */
export const REGEL: Umsatzsteuer = { steuerart: 'REGEL', satz: 0.19, hinweis: null };
export const KLEINUNTERNEHMER: Umsatzsteuer = {
    steuerart: 'KLEINUNTERNEHMER', satz: 0, hinweis: 'Steuerfrei als Kleinunternehmer nach § 19 UStG.',
};
export const BAULEISTUNG: Umsatzsteuer = {
    steuerart: 'BAULEISTUNG_13B', satz: 0, hinweis: 'Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).',
};
/** Steuerfelder eines Dokuments mit 19 %, wie sie der Server immer mitliefert. */
export const DOKUMENT_MIT_STEUER = { steuerart: 'REGEL', mwstSatz: 0.19, steuerHinweis: null } as const;
