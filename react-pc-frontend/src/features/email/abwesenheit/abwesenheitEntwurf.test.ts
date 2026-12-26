import { describe, expect, it } from 'vitest';
import { ausEintrag, betriebAnfrage, entwurfMitText, findeUeberschneidung, liesZeitraum, neuerEntwurf, personAnfrage, pruefeEntwurf } from './abwesenheitEntwurf';
import { abwesenheit, VORSCHLAG } from './abwesenheitTestdaten';

const HEUTE = '2026-12-20';
const entwurf = (teil = {}) => ({ ...neuerEntwurf(VORSCHLAG), von: '2026-12-23', bis: '2027-01-10', ...teil });

describe('Entwurf', () => {
    it('ist bis auf Von und Bis fertig vorbelegt', () => {
        expect(neuerEntwurf(VORSCHLAG)).toMatchObject({ id: null, von: '', bis: '', aktiv: true, signaturAnhaengen: true, nachricht: VORSCHLAG.nachricht });
        expect(pruefeEntwurf(neuerEntwurf(VORSCHLAG), { heute: HEUTE }).offen).toBe('Bitte gib an, von wann bis wann du abwesend bist.');
        expect(pruefeEntwurf(entwurf(), { heute: HEUTE }).offen).toBeNull();
    });

    it('sendet persönlich nur die Felder des Vertrags, leeren Betreff als null', () => {
        expect(personAnfrage(entwurf({ betreff: '  ' }))).toEqual({
            id: null, von: '2026-12-23', bis: '2027-01-10', aktiv: true, betreff: null, nachricht: VORSCHLAG.nachricht, signaturAnhaengen: true,
        });
    });

    it('sendet den Betrieb mit Name und Postfächern, bei „alle“ ohne Auswahl', () => {
        expect(betriebAnfrage(entwurf({ titel: ' ', allePostfaecher: true, postfachIds: [3] }))).toMatchObject({ titel: null, allePostfaecher: true, postfachIds: [] });
        expect(betriebAnfrage(entwurf({ titel: 'Brücke', allePostfaecher: false, postfachIds: [3] }))).toMatchObject({ titel: 'Brücke', allePostfaecher: false, postfachIds: [3] });
    });

    it('übernimmt nur den Text einer früheren Abwesenheit, nicht Id, Daten oder alten Titel', () => {
        const alt = { ...abwesenheit({ id: 4, von: '2025-12-23', bis: '2026-01-06', status: 'ABGELAUFEN' }), betreff: '{{title}} {{subject}}', nachricht: '<p>Alt</p>', signaturAnhaengen: false };
        expect(entwurfMitText(alt)).toMatchObject({ id: null, von: '', bis: '', aktiv: true, betreff: ' {{subject}}', nachricht: '<p>Alt</p>', signaturAnhaengen: false });
    });
});

describe('pruefeEntwurf', () => {
    it('meldet Fehler am passenden Feld', () => {
        expect(pruefeEntwurf(entwurf({ bis: '2026-12-01' }), { heute: HEUTE }).bis).toBe('Das Ende liegt vor dem Beginn. Bitte prüf die Daten.');
        expect(pruefeEntwurf(entwurf({ von: '2026-12-01', bis: '2026-12-19' }), { heute: HEUTE }).bis).toBe('Dieser Zeitraum ist schon vorbei. Bitte wähl ein Ende ab heute.');
        expect(pruefeEntwurf(entwurf({ von: '2026-12-01', bis: '2026-12-19', aktiv: false }), { heute: HEUTE }).offen).toBeNull();
        expect(pruefeEntwurf(entwurf({ bis: HEUTE, von: HEUTE }), { heute: HEUTE }).offen).toBeNull();
        expect(pruefeEntwurf(entwurf({ nachricht: '<p>&nbsp;<br></p>' }), { heute: HEUTE }).nachricht).toBe('Bitte schreib eine Nachricht.');
        expect(pruefeEntwurf(entwurf({ allePostfaecher: false, postfachIds: [] }), { heute: HEUTE, betrieb: true }).postfaecher).toBe('Bitte wähl mindestens ein Postfach aus.');
    });

    it('erkennt eine andere eingeschaltete Abwesenheit im selben Zeitraum, sich selbst und ausgeschaltete nicht', () => {
        const andere = abwesenheit({ id: 9, von: '2027-01-10', bis: '2027-01-20' });
        expect(pruefeEntwurf(entwurf(), { heute: HEUTE, andere: [andere] }).bis)
            .toBe('In diesem Zeitraum gibt es schon eine Abwesenheit (10.01.2027 bis 20.01.2027). Bitte ändere diese oder wähl andere Tage.');
        expect(pruefeEntwurf(entwurf({ id: 9 }), { heute: HEUTE, andere: [andere] }).offen).toBeNull();
        expect(pruefeEntwurf(entwurf(), { heute: HEUTE, andere: [{ ...andere, aktiv: false }] }).offen).toBeNull();
    });
});

describe('Zeitraum aus dem Link der Glocke', () => {
    const lies = (query: string) => liesZeitraum(new URLSearchParams(query), HEUTE);
    it('nimmt nur echte, nicht vergangene Daten in der richtigen Reihenfolge', () => {
        expect(lies('von=2026-12-23&bis=2027-01-10')).toEqual({ von: '2026-12-23', bis: '2027-01-10' });
        for (const falsch of ['', 'von=2026-12-23', 'von=2026-13-40&bis=2027-01-10', 'von=2027-01-10&bis=2026-12-23', 'von=2025-01-01&bis=2025-01-05', 'von=<script>&bis=x']) {
            expect(lies(falsch)).toBeNull();
        }
    });

    it('findet die Abwesenheit, die den Zeitraum schon berührt, auch eine ausgeschaltete', () => {
        const da = abwesenheit({ id: 5, von: '2027-01-10', bis: '2027-01-12', aktiv: false, status: 'AUS' });
        expect(findeUeberschneidung([da], { von: '2026-12-23', bis: '2027-01-10' })).toBe(da);
        expect(findeUeberschneidung([da], { von: '2026-12-23', bis: '2027-01-09' })).toBeUndefined();
        expect(ausEintrag(da)).toMatchObject({ id: 5, aktiv: false, von: '2027-01-10' });
    });
});
