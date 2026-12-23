package app.swapr.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.PhotoListRequest;
import app.swapr.listing.dto.PhotoResponse;
import app.swapr.listing.dto.PhotoUploadRequest;
import app.swapr.listing.dto.PhotoUploadResponse;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.FieldError;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import app.swapr.listing.model.ValueBand;
import app.swapr.listing.repository.ListingRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@ExtendWith(MockitoExtension.class)
class PhotoServiceImplTest {

  private static final UUID OWNER = UUID.randomUUID();
  private static final UUID OTHER = UUID.randomUUID();
  private static final UUID LISTING_ID = UUID.randomUUID();
  private static final String BUCKET = "swapr-test-photos";
  private static final int MAX_BYTES = 5 * 1024 * 1024;
  private static final Instant CREATED = Instant.parse("2026-01-01T10:00:00Z");
  private static final Instant NOW = Instant.parse("2026-02-02T12:30:00Z");

  private static final byte[] JPEG = {
      (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13};
  private static final byte[] WEBP = "RIFF0000WEBP".getBytes(StandardCharsets.UTF_8);

  @Mock
  private ListingRepository listingRepository;

  @Mock
  private S3Client s3;

  private S3Presigner presigner;
  private PhotoService photoService;

  @BeforeEach
  void setUp() {
    presigner = S3Presigner.builder()
        .region(Region.EU_WEST_2)
        .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("key", "secret")))
        .build();
    photoService = new PhotoServiceImpl(listingRepository, new S3PhotoStorage(s3, presigner, BUCKET),
        Clock.fixed(NOW, ZoneOffset.UTC));
    TransactionSynchronizationManager.initSynchronization();
  }

  @AfterEach
  void tearDown() {
    TransactionSynchronizationManager.clearSynchronization();
    presigner.close();
  }

  @ParameterizedTest
  @CsvSource({"image/jpeg, 1", "image/png, 5242880", "image/webp, 1000"})
  void uploadUrlSignsTheDeclaredTypeSizeAndNoOverwriteForTenMinutes(String contentType, long sizeBytes) {
    stored(listing(OWNER));
    Instant before = Instant.now();

    PhotoUploadResponse upload = photoService.requestUpload(OWNER, LISTING_ID,
        new PhotoUploadRequest(contentType, sizeBytes));

    URI url = URI.create(upload.uploadUrl());
    assertThat(url.getHost()).startsWith(BUCKET + ".");
    assertThat(url.getPath()).isEqualTo("/listings/" + LISTING_ID + "/" + upload.photoId());
    assertThat(url.getQuery()).contains("X-Amz-Expires=600")
        .contains("X-Amz-SignedHeaders=content-length;content-type;host;if-none-match")
        .doesNotContainIgnoringCase("checksum");
    assertThat(upload.headers()).isEqualTo(Map.of("Content-Type", contentType, "If-None-Match", "*"));
    assertThat(upload.expiresAt()).isBetween(before.plus(Duration.ofSeconds(598)),
        Instant.now().plus(Duration.ofSeconds(601)));
  }

  @ParameterizedTest
  @CsvSource(nullValues = "null", value = {"null, null", "image/gif, 0", "IMAGE/PNG, " + (MAX_BYTES + 1)})
  void uploadUrlFlagsBadTypeAndSize(String contentType, Long sizeBytes) {
    stored(listing(OWNER));

    assertThatThrownBy(() -> photoService.requestUpload(OWNER, LISTING_ID,
        new PhotoUploadRequest(contentType, sizeBytes)))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(
            new FieldError("contentType", "must be one of image/jpeg, image/png, image/webp"),
            new FieldError("sizeBytes", "must be from 1 to " + MAX_BYTES)));
  }

  @Test
  void uploadUrlFollowsTheEditAccessRulesBeforeReadingTheBody() {
    PhotoUploadRequest bad = new PhotoUploadRequest(null, null);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> photoService.requestUpload(OWNER, LISTING_ID, bad))
        .isInstanceOf(NotFoundException.class);

    stored(listing(OWNER));
    assertThatThrownBy(() -> photoService.requestUpload(OTHER, LISTING_ID, bad))
        .isInstanceOf(ForbiddenException.class);

    stored(withdrawn(listing(OWNER)));
    assertThatThrownBy(() -> photoService.requestUpload(OTHER, LISTING_ID, bad))
        .isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> photoService.requestUpload(OWNER, LISTING_ID, bad))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void attachingSavesTheOrderedListAndReturnsSignedUrlsValidForOneHour() {
    Listing listing = listing(OWNER);
    stored(listing);
    UUID first = uploaded(JPEG, "image/jpeg", 100);
    UUID second = uploaded(PNG, "image/png", MAX_BYTES);
    UUID third = uploaded(WEBP, "image/webp", 12);

    ListingResponse response = replace(first, second, third);

    verify(listingRepository).save(listing);
    assertThat(listing.photoIds()).containsExactly(first, second, third);
    assertThat(listing.updatedAt()).isEqualTo(NOW);
    assertThat(response.updatedAt()).isEqualTo(NOW);
    assertThat(response.photos()).extracting(PhotoResponse::id).containsExactly(first, second, third);
    URI url = URI.create(response.photos().get(0).url());
    assertThat(url.getHost()).startsWith(BUCKET + ".");
    assertThat(url.getPath()).isEqualTo("/listings/" + LISTING_ID + "/" + first);
    assertThat(url.getQuery()).contains("X-Amz-Expires=3600").contains("X-Amz-Signature=");
  }

  @Test
  void onlyPhotosNotYetAttachedAreReadAndOnlyTheirFirstTwelveBytes() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    Listing listing = withPhotos(a, b);
    stored(listing);
    UUID added = uploaded(PNG, "image/png", 100);

    replace(b, added, a);

    ArgumentCaptor<GetObjectRequest> read = ArgumentCaptor.forClass(GetObjectRequest.class);
    verify(s3).getObjectAsBytes(read.capture());
    assertThat(read.getValue().bucket()).isEqualTo(BUCKET);
    assertThat(read.getValue().key()).isEqualTo(key(added));
    assertThat(read.getValue().range()).isEqualTo("bytes=0-11");
    assertThat(listing.photoIds()).containsExactly(b, added, a);
  }

  @Test
  void sendingTheCurrentListChangesNothing() {
    UUID a = UUID.randomUUID();
    Listing listing = withPhotos(a);
    stored(listing);

    ListingResponse response = replace(a);

    assertThat(response.photos()).extracting(PhotoResponse::id).containsExactly(a);
    assertThat(listing.updatedAt()).isEqualTo(CREATED);
    verify(listingRepository, never()).save(any());
    verifyNoInteractions(s3);
  }

  @Test
  void removedPhotosAreDeletedOnlyAfterTheCommit() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    Listing listing = withPhotos(a, b);
    stored(listing);

    replace(b);

    assertThat(listing.photoIds()).containsExactly(b);
    verifyNoInteractions(s3);

    commit();

    ArgumentCaptor<DeleteObjectRequest> deleted = ArgumentCaptor.forClass(DeleteObjectRequest.class);
    verify(s3).deleteObject(deleted.capture());
    assertThat(deleted.getValue().bucket()).isEqualTo(BUCKET);
    assertThat(deleted.getValue().key()).isEqualTo(key(a));
  }

  @Test
  void anEmptyListRemovesEveryPhotoEvenWhenAnDeleteFails() {
    Listing listing = withPhotos(UUID.randomUUID(), UUID.randomUUID());
    stored(listing);
    when(s3.deleteObject(any(DeleteObjectRequest.class))).thenThrow(s3Failure(403, "AccessDenied"));

    ListingResponse response = replace();

    assertThatCode(this::commit).doesNotThrowAnyException();
    assertThat(response.photos()).isEmpty();
    assertThat(listing.photoIds()).isEmpty();
    verify(s3, times(2)).deleteObject(any(DeleteObjectRequest.class));
  }

  @Test
  void rejectsMissingList() {
    stored(listing(OWNER));

    assertPhotoIdsError(null, "is required");
  }

  @Test
  void rejectsMoreThanEightPhotos() {
    stored(listing(OWNER));

    assertPhotoIdsError(Stream.generate(() -> UUID.randomUUID().toString()).limit(9).toList(),
        "must hold at most 8 photos");
  }

  @Test
  void rejectsNullAndNonUuidEntries() {
    stored(listing(OWNER));

    assertPhotoIdsError(Collections.singletonList(null), "must hold only photo IDs");
    assertPhotoIdsError(List.of("nope"), "must hold only photo IDs");
  }

  @Test
  void rejectsDuplicates() {
    stored(listing(OWNER));
    String id = UUID.randomUUID().toString();

    assertPhotoIdsError(List.of(id, id.toUpperCase(Locale.ROOT)), "must not hold the same photo twice");
  }

  @Test
  void rejectsPhotosWithNoFileUploadedForThisListing() {
    Listing listing = listing(OWNER);
    stored(listing);
    when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(NoSuchKeyException.builder().build());

    assertPhotoIdsError(List.of(UUID.randomUUID().toString()),
        "holds a photo with no uploaded file for this listing");
    assertThat(listing.photoIds()).isEmpty();
  }

  @Test
  void rejectsRemovedPhotoWhoseFileIsNotDeletedYet() {
    Listing listing = listing(OWNER);
    stored(listing);
    UUID photo = uploaded(PNG, "image/png", 100);
    replace(photo);
    replace();

    assertPhotoIdsError(List.of(photo.toString()), "holds a photo with no uploaded file for this listing");
    assertThat(listing.photoIds()).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("badFiles")
  void rejectsFileThatFailsTheContentCheck(byte[] start, String contentType, long sizeBytes) {
    Listing listing = listing(OWNER);
    stored(listing);
    UUID photo = uploaded(start, contentType, sizeBytes);

    assertPhotoIdsError(List.of(photo.toString()),
        "holds a file that is not a JPEG, PNG or WebP image of at most 5242880 bytes matching its content type");
    assertThat(listing.photoIds()).isEmpty();
    verify(listingRepository, never()).save(any());
  }

  static Stream<Arguments> badFiles() {
    return Stream.of(
        Arguments.of("hello world!".getBytes(StandardCharsets.UTF_8), "image/png", 12),
        Arguments.of(JPEG, "image/png", 100),
        Arguments.of(PNG, "image/png", MAX_BYTES + 1),
        Arguments.of("RIFF0000WAVE".getBytes(StandardCharsets.UTF_8), "image/webp", 100),
        Arguments.of(new byte[] {(byte) 0xFF, (byte) 0xD8}, "image/jpeg", 2),
        Arguments.of(PNG, "text/plain", 100));
  }

  @ParameterizedTest
  @MethodSource("storageFailures")
  void otherStorageFailuresAreUnavailableAndChangeNothing(RuntimeException failure) {
    UUID kept = UUID.randomUUID();
    Listing listing = withPhotos(kept);
    stored(listing);
    when(s3.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(failure);

    assertThatThrownBy(() -> replace(UUID.randomUUID())).isInstanceOf(PhotoStorageUnavailableException.class);
    assertThat(listing.photoIds()).containsExactly(kept);
    verify(listingRepository, never()).save(any());
  }

  static Stream<RuntimeException> storageFailures() {
    return Stream.of(s3Failure(403, "AccessDenied"), s3Failure(500, "InternalError"),
        SdkClientException.create("timed out"));
  }

  @Test
  void settingPhotosFollowsTheEditAccessRulesBeforeReadingTheBody() {
    PhotoListRequest bad = new PhotoListRequest(null);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> photoService.replace(OWNER, LISTING_ID, bad)).isInstanceOf(NotFoundException.class);

    stored(listing(OWNER));
    assertThatThrownBy(() -> photoService.replace(OTHER, LISTING_ID, bad)).isInstanceOf(ForbiddenException.class);

    stored(withdrawn(listing(OWNER)));
    assertThatThrownBy(() -> photoService.replace(OTHER, LISTING_ID, bad)).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> photoService.replace(OWNER, LISTING_ID, bad)).isInstanceOf(ConflictException.class);
  }

  private ListingResponse replace(UUID... photoIds) {
    return photoService.replace(OWNER, LISTING_ID,
        new PhotoListRequest(Arrays.stream(photoIds).map(UUID::toString).toList()));
  }

  private void assertPhotoIdsError(List<String> photoIds, String message) {
    assertThatThrownBy(() -> photoService.replace(OWNER, LISTING_ID, new PhotoListRequest(photoIds)))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("photoIds", message)));
  }

  private UUID uploaded(byte[] start, String contentType, long sizeBytes) {
    UUID photoId = UUID.randomUUID();
    GetObjectResponse response = GetObjectResponse.builder()
        .contentType(contentType)
        .contentRange("bytes 0-" + (start.length - 1) + "/" + sizeBytes)
        .build();
    when(s3.getObjectAsBytes(argThat((GetObjectRequest get) -> get != null && get.key().equals(key(photoId)))))
        .thenReturn(ResponseBytes.fromByteArray(response, start));
    return photoId;
  }

  private void commit() {
    TransactionSynchronizationUtils.triggerAfterCommit();
  }

  private static String key(UUID photoId) {
    return "listings/" + LISTING_ID + "/" + photoId;
  }

  private static S3Exception s3Failure(int status, String code) {
    return (S3Exception) S3Exception.builder()
        .statusCode(status)
        .awsErrorDetails(AwsErrorDetails.builder().errorCode(code).build())
        .build();
  }

  private static Listing withPhotos(UUID... photoIds) {
    Listing listing = listing(OWNER);
    listing.replacePhotos(List.of(photoIds), CREATED);
    return listing;
  }

  private void stored(Listing listing) {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));
  }

  private static Listing listing(UUID owner) {
    return new Listing(LISTING_ID, owner, new Listing.Details("Bike", "Red", UUID.randomUUID(), Condition.GOOD,
        ValueBand.OVER_500, 47.37, 8.54, "Zurich", null, "CH"), CREATED);
  }

  private static Listing withdrawn(Listing listing) {
    listing.withdraw(CREATED);
    return listing;
  }
}
