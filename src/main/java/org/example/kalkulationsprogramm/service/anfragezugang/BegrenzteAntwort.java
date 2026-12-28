package org.example.kalkulationsprogramm.service.anfragezugang;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Liest eine HTTP-Antwort in den Speicher und bricht ab, sobald sie größer als erlaubt ist. */
class BegrenzteAntwort implements HttpResponse.BodySubscriber<byte[]> {

    private final int maxBytes;
    private final ByteArrayOutputStream puffer = new ByteArrayOutputStream();
    private final CompletableFuture<byte[]> ergebnis = new CompletableFuture<>();
    private Flow.Subscription abo;

    BegrenzteAntwort(int maxBytes) {
        this.maxBytes = maxBytes;
    }

    @Override
    public CompletionStage<byte[]> getBody() {
        return ergebnis;
    }

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        abo = subscription;
        abo.request(Long.MAX_VALUE);
    }

    @Override
    public void onNext(List<ByteBuffer> teile) {
        for (ByteBuffer teil : teile) {
            if (ergebnis.isDone()) {
                return;
            }
            if (puffer.size() + teil.remaining() > maxBytes) {
                abo.cancel();
                ergebnis.completeExceptionally(new IOException("Antwort zu groß"));
                return;
            }
            byte[] daten = new byte[teil.remaining()];
            teil.get(daten);
            puffer.write(daten, 0, daten.length);
        }
    }

    @Override
    public void onError(Throwable fehler) {
        ergebnis.completeExceptionally(fehler);
    }

    @Override
    public void onComplete() {
        ergebnis.complete(puffer.toByteArray());
    }
}
