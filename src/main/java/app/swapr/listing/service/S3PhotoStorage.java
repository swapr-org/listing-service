package app.swapr.listing.service;

import app.swapr.listing.exception.PhotoStorageUnavailableException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.awscore.AwsRequestOverrideConfiguration;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

@Component
class S3PhotoStorage implements PhotoStorage {

  private static final Duration UPLOAD_LIFETIME = Duration.ofMinutes(10);
  private static final Duration DOWNLOAD_LIFETIME = Duration.ofHours(1);
  private static final Duration TIMEOUT = Duration.ofSeconds(5);
  private static final String ANY_OBJECT = "*";
  private static final Logger LOG = LoggerFactory.getLogger(S3PhotoStorage.class);

  private final S3Client s3;
  private final S3Presigner presigner;
  private final String bucket;

  S3PhotoStorage(S3Client s3, S3Presigner presigner, @Value("${swapr.photos.bucket}") String bucket) {
    this.s3 = s3;
    this.presigner = presigner;
    this.bucket = bucket;
  }

  @Override
  public Upload presignUpload(UUID listingId, UUID photoId, String contentType, long sizeBytes) {
    PresignedPutObjectRequest presigned = presigner.presignPutObject(presign -> presign
        .signatureDuration(UPLOAD_LIFETIME)
        .putObjectRequest(put -> put
            .bucket(bucket)
            .key(key(listingId, photoId))
            .contentType(contentType)
            .contentLength(sizeBytes)
            .ifNoneMatch(ANY_OBJECT)));
    return new Upload(presigned.url().toString(),
        Map.of("Content-Type", contentType, "If-None-Match", ANY_OBJECT), presigned.expiration());
  }

  @Override
  public String presignDownload(UUID listingId, UUID photoId) {
    return presigner.presignGetObject(presign -> presign
        .signatureDuration(DOWNLOAD_LIFETIME)
        .getObjectRequest(get -> get.bucket(bucket).key(key(listingId, photoId))))
        .url()
        .toString();
  }

  @Override
  public Optional<StoredFile> read(UUID listingId, UUID photoId, int length)
      throws PhotoStorageUnavailableException {
    String key = key(listingId, photoId);
    try {
      ResponseBytes<GetObjectResponse> bytes = s3.getObjectAsBytes(GetObjectRequest.builder()
          .bucket(bucket)
          .key(key)
          .range("bytes=0-" + (length - 1))
          .overrideConfiguration(S3PhotoStorage::timeouts)
          .build());
      String range = bytes.response().contentRange();
      long size = Long.parseLong(range.substring(range.lastIndexOf('/') + 1));
      return Optional.of(new StoredFile(bytes.response().contentType(), size, bytes.asByteArray()));
    } catch (NoSuchKeyException e) {
      return Optional.empty();
    } catch (SdkException e) {
      LOG.error("Could not read {}: S3 error code {}", key, errorCode(e), e);
      throw new PhotoStorageUnavailableException("Photo storage is unavailable.");
    }
  }

  @Override
  public void delete(UUID listingId, UUID photoId) {
    String key = key(listingId, photoId);
    try {
      deleteKey(key);
    } catch (SdkException e) {
      LOG.warn("Could not delete {}: S3 error code {}", key, errorCode(e), e);
    }
  }

  @Override
  public void deleteAll(UUID listingId) throws PhotoStorageUnavailableException {
    ListObjectsV2Request request = ListObjectsV2Request.builder()
        .bucket(bucket)
        .prefix(prefix(listingId))
        .overrideConfiguration(S3PhotoStorage::timeouts)
        .build();
    try {
      ListObjectsV2Response page;
      do {
        page = s3.listObjectsV2(request);
        page.contents().forEach(object -> deleteKey(object.key()));
        request = request.toBuilder().continuationToken(page.nextContinuationToken()).build();
      } while (page.isTruncated());
    } catch (SdkException e) {
      LOG.error("Could not delete the files under {}: S3 error code {}", prefix(listingId), errorCode(e), e);
      throw new PhotoStorageUnavailableException("Photo storage is unavailable.");
    }
  }

  private void deleteKey(String key) throws SdkException {
    s3.deleteObject(DeleteObjectRequest.builder()
        .bucket(bucket)
        .key(key)
        .overrideConfiguration(S3PhotoStorage::timeouts)
        .build());
  }

  private static void timeouts(AwsRequestOverrideConfiguration.Builder override) {
    override.apiCallAttemptTimeout(TIMEOUT).apiCallTimeout(TIMEOUT);
  }

  private static String errorCode(SdkException e) {
    return e instanceof AwsServiceException service && service.awsErrorDetails() != null
        ? service.awsErrorDetails().errorCode() : "none";
  }

  private static String prefix(UUID listingId) {
    return "listings/" + listingId + "/";
  }

  private static String key(UUID listingId, UUID photoId) {
    return prefix(listingId) + photoId;
  }
}
