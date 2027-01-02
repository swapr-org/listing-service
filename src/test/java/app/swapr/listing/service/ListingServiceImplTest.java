package app.swapr.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.swapr.listing.dto.CandidateListing;
import app.swapr.listing.dto.ListingPage;
import app.swapr.listing.dto.ListingRequest;
import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.ListingView;
import app.swapr.listing.dto.LocationRequest;
import app.swapr.listing.dto.NearbyListingPage;
import app.swapr.listing.dto.NearbyListingResponse;
import app.swapr.listing.dto.OwnedListing;
import app.swapr.listing.dto.PhotoResponse;
import app.swapr.listing.dto.PublicListingPage;
import app.swapr.listing.dto.PublicListingResponse;
import app.swapr.listing.dto.TradeRequest;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.FieldError;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.TaxonomyUnavailableException;
import app.swapr.listing.exception.TradeServiceUnavailableException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import app.swapr.listing.model.ListingStatus;
import app.swapr.listing.model.ValueBand;
import app.swapr.listing.repository.CandidateHit;
import app.swapr.listing.repository.ListingRepository;
import app.swapr.listing.repository.NearbyHit;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@ExtendWith(MockitoExtension.class)
class ListingServiceImplTest {

  private static final UUID OWNER = UUID.randomUUID();
  private static final UUID OTHER = UUID.randomUUID();
  private static final UUID CATEGORY = UUID.randomUUID();
  private static final UUID LISTING_ID = UUID.randomUUID();
  private static final UUID TRADE_ID = UUID.randomUUID();
  private static final String TOKEN = "caller-token";
  private static final Instant CREATED = Instant.parse("2026-01-01T10:00:00Z");
  private static final Instant NOW = Instant.parse("2026-02-02T12:30:00Z");

  @Mock
  private ListingRepository listingRepository;

  @Mock
  private TaxonomyClient taxonomyClient;

  @Mock
  private S3Client s3;

  @Mock
  private TradeClient tradeClient;

  private final MockEnvironment environment = new MockEnvironment();

  private S3Presigner presigner;

  private ListingService listingService;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    presigner = S3Presigner.builder()
        .region(Region.EU_WEST_2)
        .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("key", "secret")))
        .build();
    listingService = new ListingServiceImpl(listingRepository, taxonomyClient,
        new S3PhotoStorage(s3, presigner, "swapr-test-photos"), tradeClient, clock, environment);
    TransactionSynchronizationManager.initSynchronization();
  }

  @AfterEach
  void tearDown() {
    TransactionSynchronizationManager.clearSynchronization();
    presigner.close();
  }

  @Test
  void createSavesAnAvailableListingWithCleanedFields() {
    when(taxonomyClient.isLeaf(TOKEN, CATEGORY)).thenReturn(true);
    ListingRequest request = request("  Bike  ", " Red ", CATEGORY.toString(), "GOOD", "FROM_25_TO_75",
        new LocationRequest(47.37, 8.54, " Zurich ", "   ", "ch"));

    ListingResponse response = listingService.create(OWNER, TOKEN, request);

    ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
    verify(listingRepository).save(saved.capture());
    Listing listing = saved.getValue();
    assertThat(listing.id()).isNotNull();
    assertThat(listing.ownerId()).isEqualTo(OWNER);
    assertThat(listing.title()).isEqualTo("Bike");
    assertThat(listing.description()).isEqualTo("Red");
    assertThat(listing.categoryId()).isEqualTo(CATEGORY);
    assertThat(listing.condition()).isEqualTo(Condition.GOOD);
    assertThat(listing.valueBand()).isEqualTo(ValueBand.FROM_25_TO_75);
    assertThat(listing.status()).isEqualTo(ListingStatus.AVAILABLE);
    assertThat(listing.location().getX()).isEqualTo(8.54);
    assertThat(listing.location().getY()).isEqualTo(47.37);
    assertThat(listing.location().getSRID()).isEqualTo(4326);
    assertThat(listing.cityName()).isEqualTo("Zurich");
    assertThat(listing.region()).isNull();
    assertThat(listing.countryCode()).isEqualTo("CH");
    assertThat(listing.createdAt()).isEqualTo(NOW);
    assertThat(listing.updatedAt()).isEqualTo(NOW);
    assertThat(response.id()).isEqualTo(listing.id());
    assertThat(response.status()).isEqualTo(ListingStatus.AVAILABLE);
    assertThat(response.valueBand()).isEqualTo(ValueBand.FROM_25_TO_75);
    assertThat(response.city().name()).isEqualTo("Zurich");
    assertThat(response.city().region()).isNull();
  }

  @Test
  void createReportsEveryInvalidFieldWithoutCallingTheTaxonomy() {
    ListingRequest request = request("   ", "d".repeat(2001), CATEGORY.toString(), "BROKEN", null,
        new LocationRequest(91.0, null, "", "r".repeat(101), "CHE"));

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(
            new FieldError("title", "must be 1 to 80 characters after trimming spaces"),
            new FieldError("description", "must be 1 to 2000 characters after trimming spaces"),
            new FieldError("condition", "must be one of NEW, LIKE_NEW, GOOD, FAIR, POOR"),
            new FieldError("valueBand", "is required"),
            new FieldError("location.latitude", "must be a number from -90 to 90"),
            new FieldError("location.longitude", "is required"),
            new FieldError("location.city", "must be 1 to 100 characters after trimming spaces"),
            new FieldError("location.region", "must be at most 100 characters after trimming spaces"),
            new FieldError("location.countryCode", "must be exactly 2 letters")));
    verifyNoInteractions(taxonomyClient, listingRepository);
  }

  @Test
  void createRequiresEveryFieldAndTheLocation() {
    ListingRequest request = request(null, null, null, null, null, null);

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors().stream().map(FieldError::field).toList())
        .isEqualTo(List.of("title", "description", "categoryId", "condition", "valueBand", "location"));
  }

  @Test
  void createRejectsLongitudeOutOfRange() {
    ListingRequest request = request("Bike", "Red", CATEGORY.toString(), "GOOD", "UNDER_25",
        new LocationRequest(10.0, -180.5, "Zurich", null, "CH"));

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("location.longitude", "must be a number from -180 to 180")));
  }

  @Test
  void createFlagsMalformedCategoryIdWithoutCallingTheTaxonomy() {
    ListingRequest request = request("Bike", "Red", "not-a-uuid", "GOOD", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("categoryId", "must be the ID of a leaf category")));
    verifyNoInteractions(taxonomyClient);
  }

  @Test
  void createFlagsUnknownOrNonLeafCategory() {
    when(taxonomyClient.isLeaf(TOKEN, CATEGORY)).thenReturn(false);
    ListingRequest request = request("Bike", "Red", CATEGORY.toString(), "GOOD", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("categoryId", "must be the ID of a leaf category")));
    verify(listingRepository, never()).save(any());
  }

  @Test
  void createFailsWhenTheCategoryCheckIsUnavailable() {
    when(taxonomyClient.isLeaf(TOKEN, CATEGORY)).thenThrow(new TaxonomyUnavailableException("down"));
    ListingRequest request = request("Bike", "Red", CATEGORY.toString(), "GOOD", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.create(OWNER, TOKEN, request))
        .isInstanceOf(TaxonomyUnavailableException.class);
    verify(listingRepository, never()).save(any());
  }

  @Test
  void getGivesTheOwnerTheOwnerViewInAnyStatus() {
    Listing listing = withdrawn(listing(OWNER));
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));

    ListingView view = listingService.get(OWNER, LISTING_ID, "47.37", "8.54");

    assertThat(view).isInstanceOfSatisfying(ListingResponse.class, owner -> {
      assertThat(owner.status()).isEqualTo(ListingStatus.WITHDRAWN);
      assertThat(owner.valueBand()).isEqualTo(ValueBand.OVER_500);
    });
    verify(listingRepository, never()).distanceMetres(any(), anyDouble(), anyDouble());
  }

  @Test
  void getGivesOthersThePublicViewOfAnAvailableListing() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));

    ListingView view = listingService.get(OTHER, LISTING_ID, null, null);

    assertThat(view).isInstanceOfSatisfying(PublicListingResponse.class, publicView -> {
      assertThat(publicView.id()).isEqualTo(LISTING_ID);
      assertThat(publicView.title()).isEqualTo("Bike");
      assertThat(publicView.city().countryCode()).isEqualTo("CH");
      assertThat(publicView.distanceKm()).isNull();
    });
    verify(listingRepository, never()).distanceMetres(any(), anyDouble(), anyDouble());
  }

  @Test
  void getHidesNonAvailableAndUnknownListingsFromOthers() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(withdrawn(listing(OWNER))));
    UUID unknown = UUID.randomUUID();
    when(listingRepository.findById(unknown)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> listingService.get(OTHER, LISTING_ID, "1", "2")).isInstanceOf(NotFoundException.class);
    assertThatThrownBy(() -> listingService.get(OTHER, unknown, "1", "2")).isInstanceOf(NotFoundException.class);
    verify(listingRepository, never()).distanceMetres(any(), anyDouble(), anyDouble());
  }

  @Test
  void getGivesOthersTheDistanceFromThePointInWholeKilometres() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));
    when(listingRepository.distanceMetres(LISTING_ID, 47.37, 8.54)).thenReturn(12_500.0);

    ListingView view = listingService.get(OTHER, LISTING_ID, "47.37", "8.54");

    assertThat(((PublicListingResponse) view).distanceKm()).isEqualTo(13);
  }

  @Test
  void getNeverShowsLessThanOneKilometre() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));
    when(listingRepository.distanceMetres(LISTING_ID, 1, 2)).thenReturn(20.0);

    ListingView view = listingService.get(OTHER, LISTING_ID, "1", "2");

    assertThat(((PublicListingResponse) view).distanceKm()).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource(nullValues = "none", value = {
      "47, none, longitude, is required",
      "none, 8, latitude, is required",
      "91, 8, latitude, must be a number from -90 to 90",
      "47, east, longitude, must be a number from -180 to 180"
  })
  void getRejectsBadPointBeforeLookingTheListingUp(String latitude, String longitude, String field,
      String message) {
    assertThat(errorsOf(() -> listingService.get(OTHER, LISTING_ID, latitude, longitude)))
        .containsExactly(new FieldError(field, message));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void updateReplacesTheFieldsAndKeepsCreationTime() {
    Listing listing = listing(OWNER);
    UUID photo = UUID.randomUUID();
    listing.replacePhotos(List.of(photo), CREATED);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));
    when(taxonomyClient.isLeaf(TOKEN, CATEGORY)).thenReturn(true);
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25",
        new LocationRequest(10.0, 20.0, "Bern", "BE", "CH"));

    ListingResponse response = listingService.update(OWNER, TOKEN, LISTING_ID, request);

    ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
    verify(listingRepository).save(saved.capture());
    assertThat(saved.getValue().title()).isEqualTo("Car");
    assertThat(saved.getValue().valueBand()).isEqualTo(ValueBand.UNDER_25);
    assertThat(saved.getValue().location().getX()).isEqualTo(20.0);
    assertThat(saved.getValue().createdAt()).isEqualTo(CREATED);
    assertThat(saved.getValue().updatedAt()).isEqualTo(NOW);
    assertThat(response.title()).isEqualTo("Car");
    assertThat(response.city().region()).isEqualTo("BE");
    assertThat(response.photos()).extracting(PhotoResponse::id).containsExactly(photo);
  }

  @Test
  void updateWithoutLocationKeepsTheStoredPointAndCity() {
    Listing listing = new Listing(LISTING_ID, OWNER, new Listing.Details("Bike", "Red", CATEGORY, Condition.GOOD,
        ValueBand.OVER_500, 47.37, 8.54, "Zurich", "ZH", "CH"), CREATED);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));
    when(taxonomyClient.isLeaf(TOKEN, CATEGORY)).thenReturn(true);
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25", null);

    ListingResponse response = listingService.update(OWNER, TOKEN, LISTING_ID, request);

    ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
    verify(listingRepository).save(saved.capture());
    assertThat(saved.getValue().title()).isEqualTo("Car");
    assertThat(saved.getValue().location().getX()).isEqualTo(8.54);
    assertThat(saved.getValue().location().getY()).isEqualTo(47.37);
    assertThat(saved.getValue().cityName()).isEqualTo("Zurich");
    assertThat(saved.getValue().region()).isEqualTo("ZH");
    assertThat(saved.getValue().countryCode()).isEqualTo("CH");
    assertThat(response.city().name()).isEqualTo("Zurich");
  }

  @Test
  void updateRejectsInvalidFieldsOfAnEditableListing() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));
    ListingRequest request = request("", "Red", CATEGORY.toString(), "GOOD", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.update(OWNER, TOKEN, LISTING_ID, request))
        .isInstanceOf(ValidationException.class);
    verify(listingRepository, never()).save(any());
  }

  @Test
  void updateRejectsAnIncompleteLocation() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25",
        new LocationRequest(10.0, 20.0, null, null, "CH"));

    assertThat(errorsOf(() -> listingService.update(OWNER, TOKEN, LISTING_ID, request)))
        .isEqualTo(List.of(new FieldError("location.city", "is required")));
    verify(listingRepository, never()).save(any());
  }

  @Test
  void updateRequiresEveryFieldExceptTheLocation() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));
    ListingRequest request = request(null, null, null, null, null, null);

    assertThat(errorsOf(() -> listingService.update(OWNER, TOKEN, LISTING_ID, request)))
        .extracting(FieldError::field)
        .containsExactly("title", "description", "categoryId", "condition", "valueBand");
  }

  @Test
  void updateOnAnotherUsersListingIsForbiddenOnlyWhileAvailable() {
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25", validLocation());
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));

    assertThatThrownBy(() -> listingService.update(OTHER, TOKEN, LISTING_ID, request))
        .isInstanceOf(ForbiddenException.class);

    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(withdrawn(listing(OWNER))));

    assertThatThrownBy(() -> listingService.update(OTHER, TOKEN, LISTING_ID, request))
        .isInstanceOf(NotFoundException.class);
    verify(listingRepository, never()).save(any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"WITHDRAWN", "TRADED"})
  void updateOnYourOwnClosedListingConflicts(ListingStatus status) {
    Listing listing = listing(OWNER);
    ReflectionTestUtils.setField(listing, "status", status);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.update(OWNER, TOKEN, LISTING_ID, request))
        .isInstanceOf(ConflictException.class);
    verify(listingRepository, never()).save(any());
  }

  @Test
  void updateOnAnUnknownListingIsNotFound() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.empty());
    ListingRequest request = request("Car", "Blue", CATEGORY.toString(), "POOR", "UNDER_25", validLocation());

    assertThatThrownBy(() -> listingService.update(OWNER, TOKEN, LISTING_ID, request))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void withdrawMarksTheListingWithdrawn() {
    Listing listing = listing(OWNER);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));

    listingService.withdraw(OWNER, LISTING_ID);

    ArgumentCaptor<Listing> saved = ArgumentCaptor.forClass(Listing.class);
    verify(listingRepository).save(saved.capture());
    assertThat(saved.getValue().status()).isEqualTo(ListingStatus.WITHDRAWN);
    assertThat(saved.getValue().updatedAt()).isEqualTo(NOW);
    verify(listingRepository, never()).delete(any());
    verify(tradeClient).cancelOffers(LISTING_ID);
  }

  @Test
  void withdrawingWithdrawnListingOnlyCancelsItsOffersAgain() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(withdrawn(listing(OWNER))));

    listingService.withdraw(OWNER, LISTING_ID);

    verify(listingRepository, never()).save(any());
    verify(tradeClient).cancelOffers(LISTING_ID);
  }

  @Test
  void withdrawingTradedListingConflicts() {
    Listing listing = listing(OWNER);
    ReflectionTestUtils.setField(listing, "status", ListingStatus.TRADED);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));

    assertThatThrownBy(() -> listingService.withdraw(OWNER, LISTING_ID)).isInstanceOf(ConflictException.class);
    verifyNoInteractions(tradeClient);
  }

  @Test
  void withdrawOnAnotherUsersListingFollowsTheVisibilityRules() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing(OWNER)));

    assertThatThrownBy(() -> listingService.withdraw(OTHER, LISTING_ID)).isInstanceOf(ForbiddenException.class);

    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(withdrawn(listing(OWNER))));

    assertThatThrownBy(() -> listingService.withdraw(OTHER, LISTING_ID)).isInstanceOf(NotFoundException.class);
    verify(listingRepository, never()).save(any());
    verifyNoInteractions(tradeClient);
  }

  @Test
  void withdrawKeepsTheListingWithdrawnWhenItsOffersCannotBeCancelled() {
    Listing listing = listing(OWNER);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));
    TradeServiceUnavailableException failure = new TradeServiceUnavailableException("Down.");
    doThrow(failure).when(tradeClient).cancelOffers(LISTING_ID);

    assertThatThrownBy(() -> listingService.withdraw(OWNER, LISTING_ID)).isSameAs(failure);

    verify(listingRepository).save(listing);
    assertThat(listing.status()).isEqualTo(ListingStatus.WITHDRAWN);
  }

  @Test
  void withdrawOnAnUnknownListingIsNotFound() {
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> listingService.withdraw(OWNER, LISTING_ID)).isInstanceOf(NotFoundException.class);
  }

  @Test
  void mineWithNoListingsIsEmpty() {
    when(listingRepository.firstPage(eq(OWNER), any())).thenReturn(List.of());

    ListingPage page = listingService.mine(OWNER, null, null);

    assertThat(page.items()).isEmpty();
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void mineDefaultsToTwentyAndGivesCursorWhenThereIsMore() {
    List<Listing> rows = listings(21);
    when(listingRepository.firstPage(eq(OWNER), any())).thenReturn(rows);

    ListingPage page = listingService.mine(OWNER, null, null);

    ArgumentCaptor<Pageable> size = ArgumentCaptor.forClass(Pageable.class);
    verify(listingRepository).firstPage(eq(OWNER), size.capture());
    assertThat(size.getValue().getPageSize()).isEqualTo(21);
    assertThat(page.items()).hasSize(20);
    Listing last = rows.get(19);
    assertThat(decode(page.nextCursor())).isEqualTo(last.createdAt() + "|" + last.id());
  }

  @Test
  void mineContinuesAfterCursorAndEndsWithNullCursor() {
    Instant at = Instant.parse("2026-01-05T08:00:00.123456Z");
    UUID after = UUID.randomUUID();
    String cursor = Base64.getUrlEncoder().withoutPadding()
        .encodeToString((at + "|" + after).getBytes(StandardCharsets.UTF_8));
    when(listingRepository.pageAfter(eq(OWNER), eq(at), eq(after), any())).thenReturn(listings(2));

    ListingPage page = listingService.mine(OWNER, cursor, 2);

    assertThat(page.items()).hasSize(2);
    assertThat(page.nextCursor()).isNull();
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 51, -1})
  void mineRejectsLimitOutsideOneToFifty(int limit) {
    assertThatThrownBy(() -> listingService.mine(OWNER, null, limit))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("limit", "must be a whole number from 1 to 50")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"!!!", "bm90LWEtY3Vyc29y"})
  void mineRejectsMalformedCursor(String cursor) {
    assertThatThrownBy(() -> listingService.mine(OWNER, cursor, null))
        .isInstanceOf(ValidationException.class)
        .extracting(e -> ((ValidationException) e).errors())
        .isEqualTo(List.of(new FieldError("cursor", "is not a valid cursor")));
  }

  @Test
  void availableListingsShowThePublicViewWithoutDistance() {
    Listing own = listingWithId(LISTING_ID);
    when(listingRepository.availableFirstPage(eq(OWNER), any())).thenReturn(List.of(own));

    PublicListingPage page = listingService.availableListings(OWNER, null, null);

    assertThat(page.items()).singleElement().satisfies(item -> {
      assertThat(item.id()).isEqualTo(LISTING_ID);
      assertThat(item.distanceKm()).isNull();
    });
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void availableListingsDefaultToTwentyAndGiveCursorWhenThereIsMore() {
    List<Listing> rows = listings(21);
    when(listingRepository.availableFirstPage(eq(OWNER), any())).thenReturn(rows);

    PublicListingPage page = listingService.availableListings(OWNER, null, null);

    ArgumentCaptor<Pageable> size = ArgumentCaptor.forClass(Pageable.class);
    verify(listingRepository).availableFirstPage(eq(OWNER), size.capture());
    assertThat(size.getValue().getPageSize()).isEqualTo(21);
    assertThat(page.items()).hasSize(20);
    Listing last = rows.get(19);
    assertThat(decode(page.nextCursor())).isEqualTo(last.createdAt() + "|" + last.id());
  }

  @Test
  void availableListingsContinueAfterCursorAndEndWithNullCursor() {
    Instant at = Instant.parse("2026-01-05T08:00:00.123456Z");
    UUID after = UUID.randomUUID();
    String cursor = Base64.getUrlEncoder().withoutPadding()
        .encodeToString((at + "|" + after).getBytes(StandardCharsets.UTF_8));
    when(listingRepository.availablePageAfter(eq(OWNER), eq(at), eq(after), any())).thenReturn(listings(2));

    PublicListingPage page = listingService.availableListings(OWNER, cursor, "2");

    assertThat(page.items()).hasSize(2);
    assertThat(page.nextCursor()).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "51", "-1", "2.5", "ten"})
  void availableListingsRejectLimitThatIsNotWholeNumberFromOneToFifty(String limit) {
    assertThat(errorsOf(() -> listingService.availableListings(OWNER, null, limit)))
        .containsExactly(new FieldError("limit", "must be a whole number from 1 to 50"));
  }

  @Test
  void availableListingsRejectMalformedCursor() {
    assertThat(errorsOf(() -> listingService.availableListings(OWNER, "!!!", null)))
        .containsExactly(new FieldError("cursor", "is not a valid cursor"));
  }

  @Test
  void availableListingsReportBadLimitAndCursorTogether() {
    assertThat(errorsOf(() -> listingService.availableListings(OWNER, "!!!", "0"))).containsExactlyInAnyOrder(
        new FieldError("limit", "must be a whole number from 1 to 50"),
        new FieldError("cursor", "is not a valid cursor"));
  }

  @Test
  void nearbyReturnsHitsInOrderWithRoundedDistanceAndNoPrivateFields() {
    Listing near = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    Listing far = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    when(listingRepository.nearby(eq(OTHER), eq(47.5), eq(8.5), eq(50000.0), any(Pageable.class)))
        .thenReturn(List.of(hit(near, 200), hit(far, 12600)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(far, near));

    NearbyListingPage page = listingService.nearby(OTHER, TOKEN, "47.5", "8.5", "50", null, null, null);

    assertThat(page.items()).extracting(NearbyListingResponse::id).containsExactly(near.id(), far.id());
    assertThat(page.items()).extracting(NearbyListingResponse::distanceKm).containsExactly(1, 13);
    assertThat(page.items().get(0).city().name()).isEqualTo("Zurich");
    assertThat(NearbyListingResponse.class.getRecordComponents()).extracting(c -> c.getName())
        .doesNotContain("valueBand", "status", "latitude", "longitude", "location");
    assertThat(page.nextCursor()).isNull();
    verifyNoInteractions(taxonomyClient);
  }

  @Test
  void nearbySkipsHitsWhoseListingIsGoneByTheSecondRead() {
    Listing kept = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    Listing gone = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    when(listingRepository.nearby(any(), eq(1.0), eq(2.0), eq(5000.0), any(Pageable.class)))
        .thenReturn(List.of(hit(gone, 500), hit(kept, 1500)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(kept));

    NearbyListingPage page = listingService.nearby(OTHER, TOKEN, "1", "2", "5", null, null, null);

    assertThat(page.items()).extracting(NearbyListingResponse::id).containsExactly(kept.id());
  }

  @Test
  void nearbyFetchesOneExtraRowAndCursorContinuesFromTheLastKeptRow() {
    Listing a = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    Listing b = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    Listing c = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000003"));
    double exact = 1234.5678901234567;
    when(listingRepository.nearby(any(), eq(1.0), eq(2.0), eq(5000.0), any(Pageable.class)))
        .thenReturn(List.of(hit(a, 1000), hit(b, exact), hit(c, 4000)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(a, b));

    NearbyListingPage first = listingService.nearby(OTHER, TOKEN, "1", "2", "5", null, null, "2");

    assertThat(first.items()).hasSize(2);
    ArgumentCaptor<Pageable> window = ArgumentCaptor.forClass(Pageable.class);
    verify(listingRepository).nearby(any(), eq(1.0), eq(2.0), eq(5000.0), window.capture());
    assertThat(window.getValue().getPageSize()).isEqualTo(3);

    when(listingRepository.nearbyAfter(eq(OTHER), eq(1.0), eq(2.0), eq(5000.0), eq(exact), eq(b.id()),
        any(Pageable.class))).thenReturn(List.of(hit(c, 4000)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(c));

    NearbyListingPage second = listingService.nearby(OTHER, TOKEN, "1", "2", "5", null, first.nextCursor(), "2");

    assertThat(second.items()).extracting(NearbyListingResponse::id).containsExactly(c.id());
    assertThat(second.nextCursor()).isNull();
  }

  @Test
  void nearbyWithCategoryPassesItsLeavesAndTheCallerToTheRepository() {
    UUID leaf = UUID.randomUUID();
    UUID category = UUID.randomUUID();
    when(taxonomyClient.leavesUnder(TOKEN, category)).thenReturn(Set.of(leaf));
    when(listingRepository.nearbyInCategories(eq(OTHER), eq(1.0), eq(2.0), eq(5000.0), eq(Set.of(leaf)),
        any(Pageable.class))).thenReturn(List.of());

    NearbyListingPage page =
        listingService.nearby(OTHER, TOKEN, "1", "2", "5", category.toString(), null, null);

    assertThat(page.items()).isEmpty();
    assertThat(page.nextCursor()).isNull();
  }

  @Test
  void nearbyWithCategoryAfterCursorUsesTheCategoryAndCursorQuery() {
    UUID category = UUID.randomUUID();
    UUID leaf = UUID.randomUUID();
    Listing a = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    Listing b = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    when(taxonomyClient.leavesUnder(TOKEN, category)).thenReturn(Set.of(leaf));
    when(listingRepository.nearbyInCategories(any(), anyDouble(), anyDouble(), anyDouble(), any(),
        any(Pageable.class))).thenReturn(List.of(hit(a, 100), hit(b, 200)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(a));
    String cursor = listingService.nearby(OTHER, TOKEN, "1", "2", "5", category.toString(), null, "1")
        .nextCursor();
    when(listingRepository.nearbyInCategoriesAfter(eq(OTHER), eq(1.0), eq(2.0), eq(5000.0), eq(Set.of(leaf)),
        eq(100.0), eq(a.id()), any(Pageable.class))).thenReturn(List.of());

    assertThat(listingService.nearby(OTHER, TOKEN, "1", "2", "5", category.toString(), cursor, "1").items())
        .isEmpty();
  }

  @Test
  void nearbyFlagsAnUnknownCategory() {
    UUID category = UUID.randomUUID();
    when(taxonomyClient.leavesUnder(TOKEN, category)).thenReturn(Set.of());

    assertThat(errorsOf(() -> listingService.nearby(OTHER, TOKEN, "1", "2", "5", category.toString(), null,
        null))).extracting(FieldError::field).containsExactly("categoryId");
    verify(listingRepository, never()).findAllById(any());
  }

  @Test
  void nearbyPropagatesAnUnavailableTaxonomy() {
    UUID category = UUID.randomUUID();
    when(taxonomyClient.leavesUnder(TOKEN, category)).thenThrow(new TaxonomyUnavailableException("down"));

    assertThatThrownBy(() -> listingService.nearby(OTHER, TOKEN, "1", "2", "5", category.toString(), null, null))
        .isInstanceOf(TaxonomyUnavailableException.class);
  }

  @Test
  void nearbyReportsEveryBadFieldAtOnceWithoutCallingTheTaxonomy() {
    List<FieldError> errors = errorsOf(() -> listingService.nearby(OTHER, TOKEN, null, "200", "0", "nope", "!!!",
        "51"));

    assertThat(errors).containsExactlyInAnyOrder(
        new FieldError("latitude", "is required"),
        new FieldError("longitude", "must be a number from -180 to 180"),
        new FieldError("radiusKm", "must be a whole number from 1 to 100"),
        new FieldError("limit", "must be a whole number from 1 to 50"),
        new FieldError("cursor", "is not a valid cursor"),
        new FieldError("categoryId", "must be the ID of an existing category"));
    verifyNoInteractions(taxonomyClient);
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "101", "1.5", "-3"})
  void nearbyRejectsRadiusThatIsNotWholeNumberFromOneToOneHundred(String radius) {
    assertThat(errorsOf(() -> listingService.nearby(OTHER, TOKEN, "1", "2", radius, null, null, null)))
        .containsExactly(new FieldError("radiusKm", "must be a whole number from 1 to 100"));
  }

  @Test
  void nearbyRequiresRadiusAndFlagsNonNumericLatitude() {
    assertThat(errorsOf(() -> listingService.nearby(OTHER, TOKEN, "north", "2", null, null, null, null)))
        .containsExactlyInAnyOrder(new FieldError("latitude", "must be a number from -90 to 90"),
            new FieldError("radiusKm", "is required"));
  }

  @Test
  void candidatesMapsEveryRowInOrderWithItsDistanceUnrounded() {
    UUID excluded = UUID.randomUUID();
    UUID near = UUID.randomUUID();
    UUID far = UUID.randomUUID();
    when(listingRepository.candidates(excluded, 47.5, 8.5, 50000.0)).thenReturn(List.of(
        candidate(near, OWNER, ValueBand.UNDER_25, 12.3456),
        candidate(far, OTHER, ValueBand.OVER_500, 49999.875)));

    assertThat(listingService.candidates("47.5", "8.5", "50", excluded.toString()).listings()).containsExactly(
        new CandidateListing(near, OWNER, CATEGORY, ValueBand.UNDER_25, 12.3456),
        new CandidateListing(far, OTHER, CATEGORY, ValueBand.OVER_500, 49999.875));
  }

  @Test
  void candidatesReportsEveryMissingParameterAtOnce() {
    assertThat(errorsOf(() -> listingService.candidates(null, null, null, null))).containsExactlyInAnyOrder(
        new FieldError("latitude", "is required"),
        new FieldError("longitude", "is required"),
        new FieldError("radiusKm", "is required"),
        new FieldError("excludeOwnerId", "is required"));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void candidatesReportsEveryMalformedParameterAtOnce() {
    assertThat(errorsOf(() -> listingService.candidates("north", "200", "101", "nope")))
        .containsExactlyInAnyOrder(
            new FieldError("latitude", "must be a number from -90 to 90"),
            new FieldError("longitude", "must be a number from -180 to 180"),
            new FieldError("radiusKm", "must be a whole number from 1 to 100"),
            new FieldError("excludeOwnerId", "must be a UUID"));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void candidatesWithNoMatchIsEmpty() {
    assertThat(listingService.candidates("1", "2", "5", OTHER.toString()).listings()).isEmpty();
  }

  @Test
  void availableByOwnerMapsTheOwnersListingsInOrder() {
    Listing newer = listingWithId(UUID.randomUUID());
    Listing older = listingWithId(UUID.randomUUID());
    when(listingRepository.availableByOwner(OWNER)).thenReturn(List.of(newer, older));

    assertThat(listingService.availableByOwner(OWNER.toString()).listings()).containsExactly(
        new OwnedListing(newer.id(), CATEGORY, ValueBand.OVER_500),
        new OwnedListing(older.id(), CATEGORY, ValueBand.OVER_500));
  }

  @Test
  void availableByOwnerWithNoListingsIsEmpty() {
    assertThat(listingService.availableByOwner(OTHER.toString()).listings()).isEmpty();
  }

  @Test
  void availableByOwnerRejectsUserIdThatIsNotUuid() {
    assertThat(errorsOf(() -> listingService.availableByOwner("nope")))
        .containsExactly(new FieldError("userId", "must be a UUID"));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void tradeMarksEveryItemTradedUnderTheTradeId() {
    Listing bike = listingWithId(UUID.randomUUID());
    Listing lamp = new Listing(UUID.randomUUID(), OTHER, details(), CREATED);
    when(listingRepository.lockAllByIds(any())).thenReturn(List.of(bike, lamp));

    listingService.trade(new TradeRequest(TRADE_ID, List.of(bike.id(), lamp.id())));

    assertThat(List.of(bike, lamp)).allSatisfy(item -> {
      assertThat(item.status()).isEqualTo(ListingStatus.TRADED);
      assertThat(item.tradeId()).isEqualTo(TRADE_ID);
      assertThat(item.updatedAt()).isEqualTo(NOW);
    });
    verify(listingRepository).saveAll(List.of(bike, lamp));
  }

  @Test
  void tradeListsEveryUnavailableItemOnceInRequestOrderAndChangesNothing() {
    Listing available = listingWithId(UUID.randomUUID());
    Listing gone = withdrawn(listingWithId(UUID.randomUUID()));
    Listing taken = listingWithId(UUID.randomUUID());
    taken.trade(UUID.randomUUID(), CREATED);
    Listing sameTrade = listingWithId(UUID.randomUUID());
    sameTrade.trade(TRADE_ID, CREATED);
    UUID unknown = UUID.randomUUID();
    when(listingRepository.lockAllByIds(any())).thenReturn(List.of(available, gone, taken, sameTrade));

    assertThatThrownBy(() -> listingService.trade(new TradeRequest(TRADE_ID,
        List.of(unknown, sameTrade.id(), available.id(), taken.id(), gone.id(), unknown, gone.id()))))
        .isInstanceOfSatisfying(ConflictException.class, conflict -> assertThat(conflict.itemIds())
            .containsExactly(unknown, sameTrade.id(), taken.id(), gone.id()));

    assertThat(available.status()).isEqualTo(ListingStatus.AVAILABLE);
    assertThat(available.updatedAt()).isEqualTo(CREATED);
    verify(listingRepository, never()).saveAll(any());
  }

  @Test
  void repeatingTradeChangesNothing() {
    Listing bike = listingWithId(UUID.randomUUID());
    bike.trade(TRADE_ID, CREATED);
    Listing lamp = listingWithId(UUID.randomUUID());
    lamp.trade(TRADE_ID, CREATED);
    when(listingRepository.lockAllByIds(any())).thenReturn(List.of(bike, lamp));

    listingService.trade(new TradeRequest(TRADE_ID, List.of(bike.id(), lamp.id(), bike.id())));

    assertThat(List.of(bike, lamp)).allSatisfy(item -> assertThat(item.updatedAt()).isEqualTo(CREATED));
    verify(listingRepository, never()).saveAll(any());
  }

  @Test
  void tradeRequiresTradeIdAndItemIds() {
    assertThat(errorsOf(() -> listingService.trade(new TradeRequest(null, null))))
        .containsExactly(new FieldError("tradeId", "is required"), new FieldError("itemIds", "is required"));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void tradeRejectsAnEmptyItemList() {
    assertThat(errorsOf(() -> listingService.trade(new TradeRequest(TRADE_ID, List.of()))))
        .containsExactly(new FieldError("itemIds", "must not be empty"));
    verifyNoInteractions(listingRepository);
  }

  @Test
  void tradeRejectsNullItemId() {
    TradeRequest request = new TradeRequest(TRADE_ID, Arrays.asList(UUID.randomUUID(), null));

    assertThat(errorsOf(() -> listingService.trade(request)))
        .containsExactly(new FieldError("itemIds", "must not contain null"));
    verifyNoInteractions(listingRepository);
  }

  private List<FieldError> errorsOf(org.junit.jupiter.api.function.Executable call) {
    ValidationException thrown = org.junit.jupiter.api.Assertions.assertThrows(ValidationException.class, call);
    return thrown.errors();
  }

  private static Listing listingWithId(UUID id) {
    return new Listing(id, OWNER, details(), CREATED);
  }

  private static NearbyHit hit(Listing listing, double distance) {
    return new NearbyHit() {
      @Override
      public UUID getId() {
        return listing.id();
      }

      @Override
      public double getDistance() {
        return distance;
      }
    };
  }

  private static CandidateHit candidate(UUID id, UUID ownerId, ValueBand valueBand, double distance) {
    return new CandidateHit() {
      @Override
      public UUID getId() {
        return id;
      }

      @Override
      public UUID getOwnerId() {
        return ownerId;
      }

      @Override
      public UUID getCategoryId() {
        return CATEGORY;
      }

      @Override
      public ValueBand getValueBand() {
        return valueBand;
      }

      @Override
      public double getDistance() {
        return distance;
      }
    };
  }

  @Test
  void ownerAndOthersSeeThePhotosInOrder() {
    Listing listing = listing(OWNER);
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    listing.replacePhotos(List.of(first, second), CREATED);
    when(listingRepository.findById(LISTING_ID)).thenReturn(Optional.of(listing));

    ListingResponse owner = (ListingResponse) listingService.get(OWNER, LISTING_ID, null, null);
    PublicListingResponse other = (PublicListingResponse) listingService.get(OTHER, LISTING_ID, null, null);

    assertThat(owner.photos()).extracting(PhotoResponse::id).containsExactly(first, second);
    assertThat(other.photos()).extracting(PhotoResponse::id).containsExactly(first, second);
    assertThat(other.photos().get(1).url()).contains("/listings/" + LISTING_ID + "/" + second + "?")
        .contains("X-Amz-Signature=");
  }

  @Test
  void nearbyShowsTheFirstPhotoAsCoverOrNoCover() {
    Listing with = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
    Listing without = listingWithId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
    UUID cover = UUID.randomUUID();
    with.replacePhotos(List.of(cover, UUID.randomUUID()), CREATED);
    when(listingRepository.nearby(any(), eq(1.0), eq(2.0), eq(5000.0), any(Pageable.class)))
        .thenReturn(List.of(hit(with, 500), hit(without, 1500)));
    when(listingRepository.findAllById(anyList())).thenReturn(List.of(with, without));

    NearbyListingPage page = listingService.nearby(OTHER, TOKEN, "1", "2", "5", null, null, null);

    assertThat(page.items().get(0).coverPhoto().id()).isEqualTo(cover);
    assertThat(page.items().get(0).coverPhoto().url()).contains("/listings/" + with.id() + "/" + cover + "?");
    assertThat(page.items().get(1).coverPhoto()).isNull();
  }

  @Test
  void deleteAllByOwnerRemovesEveryFileUnderTheListingPrefixesAndThenTheListings() {
    environment.setActiveProfiles("qa");
    UUID other = UUID.randomUUID();
    when(listingRepository.idsByOwner(OWNER)).thenReturn(List.of(LISTING_ID, other));
    final String prefix = "listings/" + LISTING_ID + "/";
    final String otherPrefix = "listings/" + other + "/";
    when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenAnswer(call -> {
      ListObjectsV2Request request = call.getArgument(0);
      if (request.prefix().equals(otherPrefix)) {
        return page(otherPrefix + "c", null);
      }
      return request.continuationToken() == null
          ? page(prefix + "a", "more")
          : page(prefix + "b", null);
    });

    listingService.deleteAllByOwner(OWNER);

    ArgumentCaptor<DeleteObjectRequest> deleted = ArgumentCaptor.forClass(DeleteObjectRequest.class);
    verify(s3, times(3)).deleteObject(deleted.capture());
    assertThat(deleted.getAllValues()).extracting(DeleteObjectRequest::key)
        .containsExactly(prefix + "a", prefix + "b", otherPrefix + "c");
    verify(listingRepository).deleteAllByOwner(OWNER);
  }

  @Test
  void deleteAllByOwnerKeepsTheListingsWhenTheirFilesCannotBeListed() {
    environment.setActiveProfiles("qa");
    when(listingRepository.idsByOwner(OWNER)).thenReturn(List.of(LISTING_ID));
    when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenThrow(SdkClientException.create("unreachable"));

    assertThatThrownBy(() -> listingService.deleteAllByOwner(OWNER))
        .isInstanceOf(PhotoStorageUnavailableException.class);

    verify(listingRepository, never()).deleteAllByOwner(any());
  }

  @Test
  void deleteAllByOwnerKeepsTheListingsWhenOneFileCannotBeDeleted() {
    environment.setActiveProfiles("qa");
    when(listingRepository.idsByOwner(OWNER)).thenReturn(List.of(LISTING_ID));
    when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(page("listings/" + LISTING_ID + "/a", null));
    when(s3.deleteObject(any(DeleteObjectRequest.class))).thenThrow(SdkClientException.create("unreachable"));

    assertThatThrownBy(() -> listingService.deleteAllByOwner(OWNER))
        .isInstanceOf(PhotoStorageUnavailableException.class);

    verify(listingRepository, never()).deleteAllByOwner(any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"local", "prod"})
  void deleteAllByOwnerIsNotFoundOutsideQaAndDeletesNothing(String profile) {
    environment.setActiveProfiles(profile);

    assertThatThrownBy(() -> listingService.deleteAllByOwner(OWNER)).isInstanceOf(NotFoundException.class);

    verifyNoInteractions(listingRepository, s3);
  }

  private static ListObjectsV2Response page(String key, String nextToken) {
    return ListObjectsV2Response.builder()
        .contents(S3Object.builder().key(key).build())
        .isTruncated(nextToken != null)
        .nextContinuationToken(nextToken)
        .build();
  }

  private static List<Listing> listings(int count) {
    return java.util.stream.IntStream.range(0, count)
        .mapToObj(i -> new Listing(UUID.randomUUID(), OWNER, details(), CREATED.minusSeconds(i)))
        .toList();
  }

  private static String decode(String cursor) {
    return new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
  }

  private static ListingRequest request(String title, String description, String categoryId, String condition,
      String valueBand, LocationRequest location) {
    return new ListingRequest(title, description, categoryId, condition, valueBand, location);
  }

  private static LocationRequest validLocation() {
    return new LocationRequest(47.37, 8.54, "Zurich", null, "CH");
  }

  private static Listing.Details details() {
    return new Listing.Details("Bike", "Red", CATEGORY, Condition.GOOD, ValueBand.OVER_500, 47.37, 8.54,
        "Zurich", null, "CH");
  }

  private static Listing listing(UUID owner) {
    return new Listing(LISTING_ID, owner, details(), CREATED);
  }

  private static Listing withdrawn(Listing listing) {
    listing.withdraw(CREATED);
    return listing;
  }
}
