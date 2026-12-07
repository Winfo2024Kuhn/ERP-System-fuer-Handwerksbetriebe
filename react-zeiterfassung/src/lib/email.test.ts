import { describe, expect, it } from 'vitest'
import { emailUmbruchTeile, mailtoAdresse } from './email'

describe('mailtoAdresse', () => {
    it('baut aus einer einfachen Adresse den mailto-Link', () => {
        expect(mailtoAdresse('max@mustermann.example')).toBe('mailto:max@mustermann.example')
        expect(mailtoAdresse('  max@muster.de ')).toBe('mailto:max@muster.de')
    })

    it('kodiert Umlaute, ohne zu werfen', () => {
        expect(mailtoAdresse('müller@muster.de')).toBe('mailto:m%C3%BCller@muster.de')
    })

    it('lehnt Adressen mit Kopfzeilen-Anhängseln oder ohne passende Form ab', () => {
        expect(mailtoAdresse('x@y.de?bcc=fremd@z.de')).toBeNull()
        expect(mailtoAdresse('x@y.de&cc=a@b.de')).toBeNull()
        expect(mailtoAdresse('x@y.de#anker')).toBeNull()
        expect(mailtoAdresse('max mustermann@y.de')).toBeNull()
        expect(mailtoAdresse('kein-at.de')).toBeNull()
        expect(mailtoAdresse('a@b@c.de')).toBeNull()
        expect(mailtoAdresse('')).toBeNull()
        expect(mailtoAdresse(null)).toBeNull()
        expect(mailtoAdresse(undefined)).toBeNull()
    })

    it('wirft auch bei kaputten Zeichen keinen Fehler', () => {
        expect(() => mailtoAdresse('a\uD800@b.de')).not.toThrow()
        expect(mailtoAdresse('a\uD800@b.de')).toBeNull()
    })
})

describe('emailUmbruchTeile', () => {
    it('teilt nach dem @ und vor jedem Punkt', () => {
        expect(emailUmbruchTeile('buchhaltung.nord@mustermann.example'))
            .toEqual(['buchhaltung', '.nord@', 'mustermann', '.example'])
    })

    it('lässt eine Adresse ohne Trennstellen ganz', () => {
        expect(emailUmbruchTeile('max')).toEqual(['max'])
    })
})
