package ec.edu.bellini.sagab.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Executor pequeño y acotado: un abuso de recuperación no puede crear hilos ilimitados. */
@Configuration
public class CredentialDeliveryConfig {

    @Bean(name = "credentialDeliveryExecutor", destroyMethod = "shutdown")
    public ExecutorService credentialDeliveryExecutor() {
        return new ThreadPoolExecutor(
                1, 2, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(100),
                runnable -> {
                    Thread thread = new Thread(runnable, "sagab-credential-mail");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.AbortPolicy());
    }
}
