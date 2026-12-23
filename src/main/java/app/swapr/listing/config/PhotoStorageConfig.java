package app.swapr.listing.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
class PhotoStorageConfig {

  @Bean
  S3Client s3Client(PhotoProperties properties) {
    return S3Client.builder()
        .region(Region.of(properties.region()))
        .credentialsProvider(credentials(properties))
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .build();
  }

  @Bean
  S3Presigner s3Presigner(PhotoProperties properties) {
    return S3Presigner.builder()
        .region(Region.of(properties.region()))
        .credentialsProvider(credentials(properties))
        .build();
  }

  @Bean
  PhotoBucketHealthIndicator photoBucketHealthIndicator(S3Client s3, PhotoProperties properties) {
    return new PhotoBucketHealthIndicator(s3, properties.bucket());
  }

  private static AwsCredentialsProvider credentials(PhotoProperties properties) {
    return () -> AwsBasicCredentials.create(properties.accessKeyId(), properties.secretAccessKey());
  }
}
