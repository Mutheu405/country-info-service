package com.loop.assesment.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableCaching   // enables @Cacheable on SOAP calls
@EnableRetry     // enables @Retryable on SOAP calls
public class SoapConfig {

    @Value("${soap.client.connect-timeout:5000}")
    private int connectTimeout;

    @Value("${soap.client.read-timeout:10000}")
    private int readTimeout;

    /**
     * RestTemplate with explicit connect + read timeouts.
     * Prevents the app from hanging forever if the SOAP service is slow.
     */
    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RestTemplate(factory);
    }
}
