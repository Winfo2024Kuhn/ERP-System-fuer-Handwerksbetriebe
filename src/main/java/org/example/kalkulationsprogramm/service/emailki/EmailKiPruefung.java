package org.example.kalkulationsprogramm.service.emailki;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Pseudonyme;
import org.jsoup.nodes.Document;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Prüft eine Mail der KI gegen das, was der Nutzer geschrieben hat, und macht erst dann das fertige HTML mit den echten
 * Werten daraus. Unbrauchbar ist sie, wenn ein Punkt, ein Link oder eine ausgetauschte Angabe fehlt
 * ({@link Vollstaendigkeit}), ein gesperrter Block fehlt, die KI Zahlen oder Termine erfunden hat oder ein Beispielwert
 * darin steht, zu dem es keinen echten gibt.
 */
public final class EmailKiPruefung {

    /**
     * @param html     fertige Mail mit echten Werten; leer, wenn die KI keinen Text geliefert hat
     * @param fehlende fehlende Punkte, noch mit Beispielwerten
     * @param hinweise sonstige Mängel als Anweisung für die Nachfrage
     */
    public record Ergebnis(String html, List<String> fehlende, List<String> hinweise) {

        public boolean brauchbar() {
            return !html.isEmpty() && fehlende.isEmpty() && hinweise.isEmpty();
        }
    }

    private final VorbereiteterEntwurf entwurf;
    private final List<String> punkte;
    private final Pseudonyme pseudonyme;
    private final HarteAngaben quelle;

    private EmailKiPruefung(VorbereiteterEntwurf entwurf, List<String> punkte, Pseudonyme pseudonyme, String quellen) {
        this.entwurf = entwurf;
        this.punkte = punkte;
        this.pseudonyme = pseudonyme;
        this.quelle = HarteAngaben.aus(klartext(entwurf.htmlFuerKi()) + "\n" + quellen);
    }

    /**
     * @param entwurf Entwurf mit Beispielwerten ({@link VorbereiteterEntwurf#maskiert})
     * @param quellen übriges Material für die KI (Verlauf, Betreff), ebenfalls mit Beispielwerten
     */
    public static EmailKiPruefung fuerEntwurf(VorbereiteterEntwurf entwurf, Pseudonyme pseudonyme, String quellen) {
        List<String> punkte = EmailPunkte.ausHtml(entwurf.htmlFuerKi(), zeile -> entwurf.ohnePlatzhalter(zeile).isBlank());
        return new EmailKiPruefung(entwurf, punkte.stream().map(p -> entwurf.ohnePlatzhalter(p).strip()).toList(), pseudonyme, quellen);
    }

    static EmailKiPruefung fuerStichworte(VorbereiteterEntwurf stichworte, Pseudonyme pseudonyme, String quellen) {
        List<String> punkte = EmailPunkte.ausStichworten(stichworte.ohnePlatzhalter(stichworte.htmlFuerKi()));
        return new EmailKiPruefung(stichworte, punkte, pseudonyme, quellen);
    }

    /** Die Punkte des Nutzers in der Reihenfolge ihrer Nummern (ab 1), mit Beispielwerten. */
    public List<String> punkte() {
        return punkte;
    }

    public Ergebnis pruefe(KiMailAntwort antwort) {
        Optional<Document> bereinigt = EmailKiNachbereitung.bereinige(antwort.email(), entwurf);
        if (bereinigt.isEmpty()) {
            return new Ergebnis("", List.of(), List.of());
        }
        Document doc = bereinigt.get();
        String text = klartext(doc.body().html());
        Set<String> links = Set.copyOf(doc.select("a[href]").eachAttr("href"));
        List<String> fehlende = fehlende(antwort, text, links);
        List<String> hinweise = hinweise(doc, text);
        return new Ergebnis(EmailKiNachbereitung.fertig(doc, entwurf, pseudonyme), fehlende, hinweise);
    }

    private List<String> fehlende(KiMailAntwort antwort, String text, Set<String> links) {
        Set<String> fehlende = new LinkedHashSet<>(Vollstaendigkeit.fehlende(punkte, antwort.zitate(), text));
        punkte.stream().filter(punkt -> pseudonyme.fehlt(punkt, text)).forEach(fehlende::add);
        entwurf.linksImText().stream().filter(link -> !links.contains(link) && !text.contains(link)).forEach(fehlende::add);
        return punkte.isEmpty() ? List.copyOf(fehlende) : inReihenfolge(fehlende);
    }

    private List<String> inReihenfolge(Set<String> fehlende) {
        List<String> sortiert = new ArrayList<>(punkte.stream().filter(fehlende::contains).toList());
        fehlende.stream().filter(f -> !punkte.contains(f)).forEach(sortiert::add);
        return sortiert;
    }

    private List<String> hinweise(Document doc, String text) {
        List<String> hinweise = new ArrayList<>();
        if (pseudonyme.hatFremdeBeispielwerte(text)) {
            hinweise.add("Erfinde keine Namen, Adressen oder Nummern, die nicht im Material stehen, und bilde aus Namen und Orten keine neuen Wörter.");
        }
        List<String> erfunden = quelle.fehlendeVon(HarteAngaben.aus(text));
        if (!erfunden.isEmpty()) {
            hinweise.add("Diese Angaben stehen so nicht im Material: " + String.join(", ", erfunden.stream().limit(5).toList())
                    + ". Schreib Zahlen und Termine genau wie im Material und füge keine neuen hinzu.");
        }
        if (fehltGesperrterBlock(doc.text())) {
            hinweise.add("Es fehlen Platzhalter [[FEST_…]]. Übernimm jeden genau einmal.");
        }
        return hinweise;
    }

    private boolean fehltGesperrterBlock(String text) {
        Set<Integer> da = new HashSet<>();
        entwurf.platzhalterMuster().matcher(text).results().forEach(t -> da.add(Integer.valueOf(t.group(1))));
        for (int nr = 1; nr <= entwurf.festeElemente().size(); nr++) {
            if (entwurf.istGesperrt(nr) && !da.contains(nr)) {
                return true;
            }
        }
        return false;
    }

    private String klartext(String html) {
        return entwurf.ohnePlatzhalter(String.join("\n", EmailPunkte.zeilen(html)));
    }
}
