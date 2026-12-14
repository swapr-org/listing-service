package app.swapr.listing.config;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class ListingClientConfig {

  private static final int CONNECT_TIMEOUT_MILLIS = 5_000;
  private static final int READ_TIMEOUT_MILLIS = 10_000;

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  RestClient userServiceClient(@Value("${swapr.user-service-url:}") String baseUrl) {
    SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
    requests.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
    requests.setReadTimeout(READ_TIMEOUT_MILLIS);
    return RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
  }
}
