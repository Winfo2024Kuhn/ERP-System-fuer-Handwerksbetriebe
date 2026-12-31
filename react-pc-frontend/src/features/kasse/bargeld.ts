import { formatEur, rundeAufCent } from '../../lib/dezimalZahl';

export interface BargeldLuecke {
    fehlt: number;
    text: string;
}

/** Reicht das Bargeld für diese Buchung? `null`, wenn ja oder wenn Geld dazukommt. */
export function bargeldLuecke({ jetzt, danach, mindestbestand }: { jetzt: number; danach: number; mindestbestand: number }): BargeldLuecke | null {
    const fehlt = rundeAufCent(mindestbestand - danach);
    if (danach >= jetzt || fehlt <= 0) return null;
    const text = danach < 0 && mindestbestand <= 0
        ? `So viel Bargeld ist nicht in der Kasse. Es fehlen ${formatEur(fehlt)}.`
        : `Danach wären nur noch ${formatEur(rundeAufCent(danach))} in der Kasse. Mindestens ${formatEur(mindestbestand)} sollen drin bleiben. Es fehlen ${formatEur(fehlt)}.`;
    return { fehlt, text };
}
