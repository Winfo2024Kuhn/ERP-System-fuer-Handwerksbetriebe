package org.example.kalkulationsprogramm.service.zeugnis;

/**
 * Die KI soll dieses Zeugnis aufteilen.
 *
 * @param version Stand der Aufteilung; hat sie sich bis zum Lauf geändert, ist er überholt
 */
record ZeugnisLaufAngefordert(Long dokumentId, long version) {
}
