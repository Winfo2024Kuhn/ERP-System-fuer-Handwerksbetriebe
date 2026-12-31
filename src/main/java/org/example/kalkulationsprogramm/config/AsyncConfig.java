package org.example.kalkulationsprogramm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class AsyncConfig {

    @Bean(name = "emailTaskExecutor")
    public TaskExecutor emailTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("email-sync-");
        executor.initialize();
        return executor;
    }

    /**
     * Default-Executor für alle @Async-Methoden ohne expliziten Namen.
     * Verhindert, dass Spring auf SimpleAsyncTaskExecutor zurückfällt
     * (der pro Aufruf einen neuen Thread spawnt) oder den taskScheduler belastet.
     */
    @Bean(name = "taskExecutor")
    @Primary
    public TaskExecutor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("async-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    /**
     * Eigener kleiner Pool für die KI-Spam-Prüfung unklarer Mails. Getrennt vom Default-Pool, damit
     * langsame KI-Antworten keine anderen @Async-Aufgaben aufhalten. Ist die Warteschlange voll, wird
     * die Prüfung verworfen (die Mail bleibt „Vielleicht Spam“) – der Import wartet nie.
     */
    @Bean(name = "spamKiExecutor")
    public TaskExecutor spamKiExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("spam-ki-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    /**
     * Ein Thread für die Suche nach Belegnummern im PDF-Text ({@code service/textbezug/}), damit das
     * Lesen vieler PDFs keine anderen Aufgaben aufhält. Die Warteschlange ist unbegrenzt: Es warten nur
     * IDs, und keine Zuordnung geht verloren, weil gerade viel ansteht. Beim Herunterfahren verfällt der Rest.
     */
    @Bean(name = "textbezugExecutor")
    public TaskExecutor textbezugExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setThreadNamePrefix("textbezug-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    /**
     * Ein Thread für das Aufteilen von Werkstoffzeugnissen mit der KI ({@code service/zeugnis/ZeugnisLesen}); mehr
     * nützen nichts, weil die KI-Aufrufe ohnehin nacheinander laufen. Die Warteschlange ist unbegrenzt, es warten nur
     * IDs. Was beim Herunterfahren noch wartet, reiht {@code ZeugnisListener.holeNach}
     * nach dem Start wieder ein.
     */
    @Bean(name = "zeugnisExecutor")
    public TaskExecutor zeugnisExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setThreadNamePrefix("zeugnis-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }

    /**
     * TaskScheduler für @Scheduled-Methoden.
     * Default-Pool wäre 1 Thread → ein hängender @Scheduled-Job blockiert
     * alle anderen. Mit 4 Threads bleibt der Email-Import unabhängig von
     * anderen periodischen Jobs (Cleanup, WebPush etc.).
     */
    @Bean(name = "taskScheduler")
    public TaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(4);
        scheduler.setThreadNamePrefix("scheduled-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(30);
        scheduler.initialize();
        return scheduler;
    }
}
