import { describe, expect, it } from 'vitest'
import { EINTRAG_ARTEN, EINTRAG_ART_REIHENFOLGE, type Geburtstag, type KalenderEintrag } from './typen'
import { ART_ICONS } from './icons'
import { punktFarben, sortiereTermine, terminAusEintrag, terminAusGeburtstag } from './kalenderDaten'

// Dummy-Daten (DSGVO): ausschließlich Max Mustermann & Co.
const eintrag = (teil: Partial<KalenderEintrag> = {}): KalenderEintrag => ({
    id: 1,
    titel: 'Antwort an Max Mustermann',
    beschreibung: null,
    datum: '2026-12-17',
    startZeit: null,
    endeZeit: null,
    ganztaegig: true,
    farbe: '#7c3aed',
    projektId: null,
    projektName: null,
    kundeId: null,
    kundeName: null,
    lieferantId: null,
    lieferantName: null,
    anfrageId: null,
    anfrageBetreff: null,
    erstellerId: null,
    erstellerName: null,
    teilnehmer: [],
    ...teil,
})

const geburtstag = (teil: Partial<Geburtstag> = {}): Geburtstag => ({
    datum: '2026-12-17',
    art: 'KUNDE',
    name: 'Max Mustermann',
    firma: 'Muster GmbH',
    mitarbeiterId: null,
    kundeId: 7,
    lieferantId: null,
    ...teil,
})

describe('kalenderDaten – neue Arten Website-Anfrage und Geburtstag', () => {
    it('kennt Farben, Namen und Icons der neuen Arten und zeigt sie in der Legende', () => {
        expect(EINTRAG_ARTEN.ANFRAGE_FRIST).toEqual({ farbe: '#d946ef', label: 'Website-Anfrage' })
        expect(EINTRAG_ARTEN.GEBURTSTAG).toEqual({ farbe: '#6366f1', label: 'Geburtstag' })
        expect(EINTRAG_ART_REIHENFOLGE).toContain('ANFRAGE_FRIST')
        expect(EINTRAG_ART_REIHENFOLGE).toContain('GEBURTSTAG')
        expect(ART_ICONS.ANFRAGE_FRIST.displayName ?? ART_ICONS.ANFRAGE_FRIST.name).toMatch(/Inbox/)
        expect(ART_ICONS.GEBURTSTAG.displayName ?? ART_ICONS.GEBURTSTAG.name).toMatch(/Cake/)
    })

    it('ein Eintrag ohne Art bleibt ein normaler Termin in seiner Farbe', () => {
        const termin = terminAusEintrag(eintrag({ farbe: '#0ea5e9' }))
        expect(termin.art).toBe('TERMIN')
        expect(termin.farbe).toBe('#0ea5e9')
        expect(termin.erledigt).toBe(false)
    })

    it('eine Antwortfrist bekommt die pinke Art statt der Terminfarbe, mit Anfrage für den Link', () => {
        const termin = terminAusEintrag(eintrag({ art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 42, anfrageBetreff: 'Geländer Mustermann' }))
        expect(termin.art).toBe('ANFRAGE_FRIST')
        expect(termin.farbe).toBe('#d946ef')
        expect(termin.anfrageId).toBe(42)
        expect(termin.erledigt).toBe(false)
    })

    it('eine erledigte Antwortfrist ist als erledigt markiert', () => {
        const termin = terminAusEintrag(eintrag({ art: 'ANFRAGE_FRIST', erledigtAm: '2026-12-15T10:12:00', anfrageId: 42 }))
        expect(termin.erledigt).toBe(true)
    })

    it('ein Geburtstag wird ein ganztägiger Eintrag mit Name und Firma, ohne Alter', () => {
        const termin = terminAusGeburtstag(geburtstag())
        expect(termin).toMatchObject({
            art: 'GEBURTSTAG',
            titel: 'Geburtstag Max Mustermann',
            untertitel: 'Muster GmbH',
            datum: '2026-12-17',
            ganztaegig: true,
            startZeit: null,
            farbe: '#6366f1',
            terminId: null,
            person: { name: 'Max Mustermann', firma: 'Muster GmbH' },
        })
        expect(termin.key).toBe('g-2026-12-17-KUNDE-7')
    })

    it('ein Geburtstag ohne Firma nennt die Art als Einordnung, Schlüssel bleiben je Person eindeutig', () => {
        const mitarbeiter = terminAusGeburtstag(geburtstag({ art: 'MITARBEITER', firma: null, kundeId: null, mitarbeiterId: 3, name: 'Erika Musterfrau' }))
        const lieferant = terminAusGeburtstag(geburtstag({ art: 'LIEFERANT_ANSPRECHPARTNER', kundeId: null, lieferantId: 3, name: 'Erika Musterfrau' }))
        expect(mitarbeiter.untertitel).toBe('Geburtstag')
        expect(mitarbeiter.key).not.toBe(lieferant.key)
    })

    it('ein Kunden-Ansprechpartner steht mit seinem Namen und der Firma des Kunden da, getrennt vom Kunden selbst', () => {
        const person = terminAusGeburtstag(geburtstag({ art: 'KUNDE_ANSPRECHPARTNER', name: 'Erika Musterfrau' }))
        expect(person).toMatchObject({ titel: 'Geburtstag Erika Musterfrau', untertitel: 'Muster GmbH' })
        expect(person.key).not.toBe(terminAusGeburtstag(geburtstag()).key)
    })

    it('zwei Ansprechpartner desselben Kunden am selben Tag bekommen verschiedene Schlüssel', () => {
        const erika = terminAusGeburtstag(geburtstag({ art: 'KUNDE_ANSPRECHPARTNER', name: 'Erika Musterfrau' }))
        const max = terminAusGeburtstag(geburtstag({ art: 'KUNDE_ANSPRECHPARTNER', name: 'Max Mustermann' }))
        expect(erika.key).not.toBe(max.key)
    })

    it('Geburtstage und Antwortfristen färben die Punkte im Raster und sortieren sich ein', () => {
        const termine = sortiereTermine([
            terminAusEintrag(eintrag({ id: 2, titel: 'Aufmaß', ganztaegig: false, startZeit: '08:00:00' })),
            terminAusEintrag(eintrag({ art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 42 })),
            terminAusGeburtstag(geburtstag()),
        ])
        expect(termine.map(t => t.art)).toEqual(['GEBURTSTAG', 'ANFRAGE_FRIST', 'TERMIN'])
        expect(punktFarben(termine)).toEqual(['#6366f1', '#d946ef', '#7c3aed'])
    })

    it('eine Antwortfrist bringt Kunde, Bauvorhaben und Eingang der Anfrage mit', () => {
        const termin = terminAusEintrag(eintrag({
            art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 42, kundeName: 'Max Mustermann', anfrageBetreff: 'Geländer', anfrageEingangAm: '2026-12-14',
        }))
        expect(termin.frist).toEqual({ kunde: 'Max Mustermann', bauvorhaben: 'Geländer', eingangAm: '2026-12-14' })
    })

    it('nach der Übernahme ins Projekt fehlt die Anfrage: kein Link', () => {
        const termin = terminAusEintrag(eintrag({ art: 'ANFRAGE_FRIST', erledigtAm: '2026-12-15T10:00:00', anfrageId: null, anfrageBetreff: 'Geländer' }))
        expect(termin.anfrageId).toBeNull()
        expect(termin.frist?.bauvorhaben).toBe('Geländer')
    })

    it('erledigte Antwortfristen rutschen im Tag nach unten', () => {
        const termine = sortiereTermine([
            terminAusEintrag(eintrag({ id: 1, titel: 'A erledigt', art: 'ANFRAGE_FRIST', erledigtAm: '2026-12-15T10:00:00', anfrageId: 1 })),
            terminAusEintrag(eintrag({ id: 2, titel: 'B offen', art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 2 })),
        ])
        expect(termine.map(t => t.titel)).toEqual(['B offen', 'A erledigt'])
    })
})
