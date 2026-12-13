package org.example.kalkulationsprogramm.controller;

import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.dto.ApiError;
import org.example.kalkulationsprogramm.dto.Email.UnifiedEmailDto;
import org.example.kalkulationsprogramm.service.mail.liste.FristOrdner;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import lombok.RequiredArgsConstructor;

/**
 * Die Ordner Spam, Newsletter und Papierkorb im E-Mail-Center. Sie zeigen nur Mails der letzten
 * {@value FristOrdner#SICHTBAR_TAGE} Tage (Spam/Newsletter ab der Einordnung, Papierkorb ab dem
 * Löschen); ältere bleiben gespeichert und die Suche findet sie. Pfade, Parameter und Antwort wie
 * die übrigen Ordnerlisten in {@link UnifiedEmailController}: {@code offset}, {@code limit}
 * (Standard 100, höchstens {@value FristOrdner#MAX_LIMIT}), {@code nurUngelesen}.
 */
@RestController
@RequestMapping("/api/emails")
@RequiredArgsConstructor
public class EmailFristOrdnerController {

    /** Meldung, wenn ein Parameter keine Zahl bzw. kein Wahrheitswert ist. */
    static final String UNGUELTIGE_ANGABE = "Die Angaben für die Liste sind ungültig.";

    private final FristOrdner fristOrdner;

    @GetMapping("/spam")
    public List<UnifiedEmailDto> spam(
            @RequestParam(value = "offset", defaultValue = "0") int offset,
            @RequestParam(value = "limit", defaultValue = "100") int limit,
            @RequestParam(value = "nurUngelesen", defaultValue = "false") boolean nurUngelesen,
            Authentication authentication) {
        return fristOrdner.seite(EmailOrdner.SPAM, offset, limit, nurUngelesen, authentication);
    }

    @GetMapping("/newsletter")
    public List<UnifiedEmailDto> newsletter(
            @RequestParam(value = "offset", defaultValue = "0") int offset,
            @RequestParam(value = "limit", defaultValue = "100") int limit,
            @RequestParam(value = "nurUngelesen", defaultValue = "false") boolean nurUngelesen,
            Authentication authentication) {
        return fristOrdner.seite(EmailOrdner.NEWSLETTER, offset, limit, nurUngelesen, authentication);
    }

    @GetMapping("/trash")
    public List<UnifiedEmailDto> papierkorb(
            @RequestParam(value = "offset", defaultValue = "0") int offset,
            @RequestParam(value = "limit", defaultValue = "100") int limit,
            @RequestParam(value = "nurUngelesen", defaultValue = "false") boolean nurUngelesen,
            Authentication authentication) {
        return fristOrdner.seite(EmailOrdner.TRASH, offset, limit, nurUngelesen, authentication);
    }

    /** „abc“ als Zahl o. Ä.: 400 mit verständlicher Meldung, ohne die Eingabe zu wiederholen. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> ungueltigeAngabe() {
        return ResponseEntity.badRequest().body(new ApiError(HttpStatus.BAD_REQUEST.value(), UNGUELTIGE_ANGABE,
                null, List.of(), null));
    }
}
