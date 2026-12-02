package org.example.kalkulationsprogramm.service;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.dto.MonatsabschlussUebersichtDto.*;
import org.example.kalkulationsprogramm.repository.MonatsabschlussUebersichtRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.*;
@Service
@RequiredArgsConstructor
public class MonatsabschlussUebersichtService {
    private final MonatsabschlussUebersichtRepository repository;
    private final MonatsSaldoService salden;
    private final MonatsabschlussBerechtigungService berechtigung;
    private final org.example.kalkulationsprogramm.repository.AbwesenheitRepository abwesenheitRepository;
    public Uebersicht lade(Filter f, Authentication auth) {
        berechtigung.verlangeAkteur(auth);
        if (f == null) throw ungueltig();
        validiere(f.jahr(), f.monat(), f.mitarbeiterId(), f.abteilungId());
        if (f.page()<0 || f.size()<1 || f.size()>100 || !Set.of("ALLE","OFFEN","ABGESCHLOSSEN").contains(f.status()==null?"":f.status())) throw ungueltig();
        var monate = zeilen(f.jahr(), f.monat(), f.mitarbeiterId(), f.abteilungId(), 1);
        var alle = monate.getFirst().stream().filter(z -> f.status().equals("ALLE") || z.festgeschrieben()==f.status().equals("ABGESCHLOSSEN")).toList();
        int start=(int)Math.min((long)f.page()*f.size(), alle.size());
        return new Uebersicht(alle.subList(start, Math.min(start+f.size(),alle.size())), alle.size(),f.page(),f.size(),summe(alle),alle.stream().map(z -> new Stand(z.referenz().mitarbeiterId(),f.jahr(),f.monat(),z.version(),z.festgeschrieben())).toList());
    }
    public List<Vergleichsmonat> vergleich(int jahr,int monat,Long mitarbeiterId,Long abteilungId,Authentication auth) {
        berechtigung.verlangeAkteur(auth); validiere(jahr,monat,mitarbeiterId,abteilungId);
        var rows=zeilen(jahr,monat,mitarbeiterId,abteilungId,6);
        var start=YearMonth.of(jahr,monat).minusMonths(5);
        var result=new ArrayList<Vergleichsmonat>();
        for(int i=0;i<6;i++) { var ym=start.plusMonths(i); var list=rows.get(i); int closed=(int)list.stream().filter(Zeile::festgeschrieben).count(); result.add(new Vergleichsmonat(ym.getYear(),ym.getMonthValue(),summe(list),list.size()-closed,closed)); }
        return List.copyOf(result);
    }
    public Jahresvergleich jahresvergleich(int jahr, Long mitarbeiterId, Long abteilungId, Authentication auth) {
        berechtigung.verlangeAkteur(auth); validiere(jahr, 1, mitarbeiterId, abteilungId);
        var rowsAktuell = zeilen(jahr, 12, mitarbeiterId, abteilungId, 12);
        var rowsVorjahr = zeilen(jahr - 1, 12, mitarbeiterId, abteilungId, 12);
        var startDatum = java.time.LocalDate.of(jahr - 1, 1, 1);
        var endeDatum = java.time.LocalDate.of(jahr, 12, 31);
        var startDT = startDatum.atStartOfDay();
        var endeDT = endeDatum.atTime(23, 59, 59);
        int vonYM = (jahr - 1) * 12 + 1;
        int bisYM = jahr * 12 + 12;
        var personen = repository.personen(mitarbeiterId, abteilungId, startDatum, endeDatum, startDT, endeDT, vonYM, bisYM, PageRequest.of(0, 501));
        if (personen.size() > 500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mehr als 500 Mitarbeiter. Bitte den Filter eingrenzen.");
        var ids = personen.stream().map(MonatsabschlussUebersichtRepository.Person::getId).toList();
        var urlaubMap = new HashMap<String, BigDecimal>();
        var krankheitMap = new HashMap<String, BigDecimal>();
        if (!ids.isEmpty()) {
            var abwesenheiten = abwesenheitRepository.findByMitarbeiterIdInAndDatumBetween(ids, startDatum, endeDatum);
            for (var a : abwesenheiten) {
                if (a.getDatum() == null || a.getTyp() == null) continue;
                String key = a.getDatum().getYear() + "-" + a.getDatum().getMonthValue();
                BigDecimal tage = (a.getNotiz() != null && a.getNotiz().toLowerCase().contains("halb")) ? new BigDecimal("0.5") : BigDecimal.ONE;
                if (a.getTyp() == org.example.kalkulationsprogramm.domain.AbwesenheitsTyp.URLAUB) {
                    urlaubMap.merge(key, tage, BigDecimal::add);
                } else if (a.getTyp() == org.example.kalkulationsprogramm.domain.AbwesenheitsTyp.KRANKHEIT) {
                    krankheitMap.merge(key, tage, BigDecimal::add);
                }
            }
        }
        var aktuellList = new ArrayList<JahresvergleichMonat>();
        for (int m = 1; m <= 12; m++) {
            var sum = summe(rowsAktuell.get(m - 1));
            String key = jahr + "-" + m;
            aktuellList.add(new JahresvergleichMonat(m, sum.istStunden(), krankheitMap.getOrDefault(key, BigDecimal.ZERO), urlaubMap.getOrDefault(key, BigDecimal.ZERO)));
        }
        var vorjahrList = new ArrayList<JahresvergleichMonat>();
        for (int m = 1; m <= 12; m++) {
            var sum = summe(rowsVorjahr.get(m - 1));
            String key = (jahr - 1) + "-" + m;
            vorjahrList.add(new JahresvergleichMonat(m, sum.istStunden(), krankheitMap.getOrDefault(key, BigDecimal.ZERO), urlaubMap.getOrDefault(key, BigDecimal.ZERO)));
        }
        return new Jahresvergleich(jahr, List.copyOf(aktuellList), List.copyOf(vorjahrList));
    }
    private List<List<Zeile>> zeilen(int jahr,int monat,Long id,Long abteilung,int anzahl) {
        var ende=YearMonth.of(jahr,monat); var start=ende.minusMonths(anzahl-1);
        var vonDatum=start.atDay(1); var bisDatum=ende.atEndOfMonth();
        var vonDT=vonDatum.atStartOfDay(); var bisDT=bisDatum.atTime(23,59,59);
        int vonYM=start.getYear()*12+start.getMonthValue(); int bisYM=jahr*12+monat;
        var personen=repository.personen(id,abteilung,vonDatum,bisDatum,vonDT,bisDT,vonYM,bisYM,PageRequest.of(0,501));
        if(personen.size()>500) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Mehr als 500 Mitarbeiter. Bitte den Filter eingrenzen.");
        var ids=personen.stream().map(MonatsabschlussUebersichtRepository.Person::getId).toList();
        var abteilungen=new HashMap<Long,List<Long>>(); var snapshots=new HashMap<Referenz,MonatsSaldo>(); var liveAbwesenheit=new HashMap<Referenz,Map<AbwesenheitsTyp,BigDecimal>>();
        if(!ids.isEmpty()) {
            for(var a:repository.abteilungen(ids)) abteilungen.computeIfAbsent(a.getMitarbeiterId(),k->new ArrayList<>()).add(a.getAbteilungId());
            for(var a:abwesenheitRepository.sumStundenNachMonatUndTyp(ids,vonDatum,bisDatum)) if(a.getTyp()!=null && a.getStunden()!=null) liveAbwesenheit.computeIfAbsent(new Referenz(a.getMitarbeiterId(),a.getJahr(),a.getMonat()),k->new EnumMap<>(AbwesenheitsTyp.class)).merge(a.getTyp(),a.getStunden(),BigDecimal::add);
            for(var s:repository.salden(ids,start.getYear()*12+start.getMonthValue(),jahr*12+monat)) snapshots.put(new Referenz(s.getMitarbeiter().getId(),s.getJahr(),s.getMonat()),s);
        }
        var result=new ArrayList<List<Zeile>>();
        for(int i=0;i<anzahl;i++) {
            var ym=start.plusMonths(i); var rows=new ArrayList<Zeile>();
            for(var p:personen) {
                var ref=new Referenz(p.getId(),ym.getYear(),ym.getMonthValue()); var s=snapshots.get(ref);
                // Begrenzte Bestandsberechnung nur bei kaltem/ungültigem Cache oder laufenden Monaten.
                if(s==null || (!Boolean.TRUE.equals(s.getFestgeschrieben()) && (!Boolean.TRUE.equals(s.getGueltig()) || !ym.isBefore(YearMonth.now())))) s=salden.getOrBerechne(p.getId(),ym.getYear(),ym.getMonthValue());
                rows.add(new Zeile(ref,((p.getVorname()==null?"":p.getVorname())+" "+(p.getNachname()==null?"":p.getNachname())).trim(),List.copyOf(abteilungen.getOrDefault(p.getId(),List.of())),Boolean.TRUE.equals(s.getFestgeschrieben()),s.getVersion(),s.getFestgeschriebenAm(),kennzahlen(s,liveAbwesenheit.getOrDefault(ref,Map.of()))));
            }
            rows.sort(Comparator.comparing(Zeile::mitarbeiterName,String.CASE_INSENSITIVE_ORDER).thenComparing(z->z.referenz().mitarbeiterId()));
            result.add(List.copyOf(rows));
        }
        return result;
    }
    /**
     * Abgeschlossene Monate zeigen die beim Abschluss eingefrorene Aufteilung, offene Monate die aktuellen Abwesenheiten.
     * Der Rest bis zur Abwesenheitssumme landet unter Sonstige, damit Gesamt immer aufgeht.
     */
    private Kennzahlen kennzahlen(MonatsSaldo s, Map<AbwesenheitsTyp,BigDecimal> live) {
        BigDecimal urlaub, krankheit, zeitausgleich;
        if(Boolean.TRUE.equals(s.getFestgeschrieben())) {
            urlaub=wert(s.getUrlaubStunden()); krankheit=wert(s.getKrankheitStunden()).add(wert(s.getKrankengeldStunden())).add(wert(s.getWiedereingliederungStunden())); zeitausgleich=wert(s.getZeitausgleichStunden());
        } else {
            urlaub=live.getOrDefault(AbwesenheitsTyp.URLAUB,BigDecimal.ZERO); krankheit=live.getOrDefault(AbwesenheitsTyp.KRANKHEIT,BigDecimal.ZERO); zeitausgleich=live.getOrDefault(AbwesenheitsTyp.ZEITAUSGLEICH,BigDecimal.ZERO);
        }
        // Zeitausgleich gehört nicht zur Abwesenheitssumme (Ist-Gutschrift) und wird nur eigens ausgewiesen.
        // Steckt er in alten Abschlüssen noch in der Summe, landet er unter Sonstige: Urlaub + Krankheit + Sonstige
        // ergibt immer die Abwesenheitssumme.
        BigDecimal sonstige=wert(s.getAbwesenheitsStunden()).subtract(urlaub).subtract(krankheit);
        return new Kennzahlen(s.getIstStunden(),s.getSollStunden(),s.getAbwesenheitsStunden(),s.getFeiertagsStunden(),s.getKorrekturStunden(),s.getGesamtIst(),s.getDifferenz(),urlaub,krankheit,zeitausgleich,sonstige);
    }
    private static BigDecimal wert(BigDecimal b) { return b==null?BigDecimal.ZERO:b; }
    private Kennzahlen summe(List<Zeile> rows) {
        BigDecimal[] v=new BigDecimal[11]; Arrays.fill(v,BigDecimal.ZERO);
        for(var z:rows) { var k=z.kennzahlen(); var a=List.of(k.istStunden(),k.sollStunden(),k.abwesenheitsStunden(),k.feiertagsStunden(),k.korrekturStunden(),k.gesamtIst(),k.differenz(),k.urlaubStunden(),k.krankheitStunden(),k.zeitausgleichStunden(),k.sonstigeAbwesenheitStunden()); for(int i=0;i<11;i++)v[i]=v[i].add(a.get(i)); }
        return new Kennzahlen(v[0],v[1],v[2],v[3],v[4],v[5],v[6],v[7],v[8],v[9],v[10]);
    }
    static void validiere(int jahr,int monat,Long id,Long abteilung) { if(jahr<1000||jahr>9999||monat<1||monat>12||(id!=null&&id<=0)||(abteilung!=null&&abteilung<=0)) throw ungueltig(); }
    static ResponseStatusException ungueltig() { return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bitte gültige Mitarbeiter, Monate und Filter wählen."); }
}
