package app.swapr.listing.service;

import app.swapr.listing.dto.CandidateListing;
import app.swapr.listing.dto.CandidateListings;
import app.swapr.listing.dto.ListingPage;
import app.swapr.listing.dto.ListingRequest;
import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.ListingView;
import app.swapr.listing.dto.LocationRequest;
import app.swapr.listing.dto.NearbyListingPage;
import app.swapr.listing.dto.NearbyListingResponse;
import app.swapr.listing.dto.OwnedListing;
import app.swapr.listing.dto.OwnedListings;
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
import app.swapr.listing.repository.ListingRepository;
import app.swapr.listing.repository.NearbyHit;
import app.swapr.listing.util.Kilometres;
import app.swapr.listing.util.Now;
import app.swapr.listing.util.TrimmedText;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class ListingServiceImpl implements ListingService {

  private static final int MAX_TITLE_LENGTH = 80;
  private static final int MAX_DESCRIPTION_LENGTH = 2000;
  private static final int MAX_CITY_LENGTH = 100;
  private static final int MAX_REGION_LENGTH = 100;
  private static final int COUNTRY_CODE_LENGTH = 2;
  private static final double MAX_LATITUDE = 90;
  private static final double MAX_LONGITUDE = 180;
  private static final int MAX_RADIUS_KM = 100;
  private static final double METRES_PER_KM = 1000.0;
  private static final int DEFAULT_LIMIT = 20;
  private static final int MAX_LIMIT = 50;
  private static final String CURSOR_SEPARATOR = "|";
  private static final Pattern COUNTRY_CODE = Pattern.compile("\\p{L}{" + COUNTRY_CODE_LENGTH + "}");

  private final ListingRepository listingRepository;
  private final TaxonomyClient taxonomyClient;
  private final PhotoStorage photoStorage;
  private final TradeClient tradeClient;
  private final Clock clock;
  private final Environment environment;

  ListingServiceImpl(ListingRepository listingRepository, TaxonomyClient taxonomyClient, PhotoStorage photoStorage,
      TradeClient tradeClient, Clock clock, Environment environment) {
    this.listingRepository = listingRepository;
    this.taxonomyClient = taxonomyClient;
    this.photoStorage = photoStorage;
    this.tradeClient = tradeClient;
    this.clock = clock;
    this.environment = environment;
  }

  @Override
  public ListingResponse create(UUID callerId, String bearerToken, ListingRequest request)
      throws ValidationException, TaxonomyUnavailableException {
    Listing.Details details = validDetails(bearerToken, request, request.location());
    Listing listing = new Listing(UUID.randomUUID(), callerId, details, Now.of(clock));
    listingRepository.save(listing);
    return ListingResponse.from(listing, photoStorage::presignDownload);
  }

  @Override
  @Transactional(readOnly = true)
  public ListingView get(UUID callerId, UUID id, String latitude, String longitude)
      throws NotFoundException, ValidationException {
    Optional<Point> from = optionalPoint(latitude, longitude);
    Listing listing = listingRepository.findById(id).orElseThrow(ListingAccess::notFound);
    if (listing.ownerId().equals(callerId)) {
      return ListingResponse.from(listing, photoStorage::presignDownload);
    }
    if (listing.status() != ListingStatus.AVAILABLE) {
      throw ListingAccess.notFound();
    }
    Integer distanceKm = from
        .map(p -> Kilometres.fromMetres(listingRepository.distanceMetres(id, p.latitude(), p.longitude())))
        .orElse(null);
    return PublicListingResponse.from(listing, photoStorage::presignDownload, distanceKm);
  }

  @Override
  public ListingResponse update(UUID callerId, String bearerToken, UUID id, ListingRequest request)
      throws NotFoundException, ForbiddenException, ConflictException, ValidationException,
      TaxonomyUnavailableException {
    Listing listing = ListingAccess.editable(listingRepository, callerId, id);
    LocationRequest location = request.location() == null ? LocationRequest.from(listing) : request.location();
    listing.replace(validDetails(bearerToken, request, location), Now.of(clock));
    listingRepository.save(listing);
    return ListingResponse.from(listing, photoStorage::presignDownload);
  }

  @Override
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public void withdraw(UUID callerId, UUID id)
      throws NotFoundException, ForbiddenException, ConflictException, TradeServiceUnavailableException {
    Listing listing = ListingAccess.ownedBy(listingRepository, callerId, id);
    if (listing.status() == ListingStatus.TRADED) {
      throw new ConflictException("A traded listing cannot be withdrawn.");
    }
    if (listing.status() != ListingStatus.WITHDRAWN) {
      listing.withdraw(Now.of(clock));
      listingRepository.save(listing);
    }
    tradeClient.cancelOffers(id);
  }

  @Override
  public void trade(TradeRequest request) throws ValidationException, ConflictException {
    validTrade(request);
    List<UUID> requested = request.itemIds().stream().distinct().toList();
    List<Listing> items = listingRepository.lockAllByIds(requested);
    if (items.size() == requested.size()
        && items.stream().allMatch(item -> request.tradeId().equals(item.tradeId()))) {
      return;
    }
    Set<UUID> available = items.stream()
        .filter(item -> item.status() == ListingStatus.AVAILABLE)
        .map(Listing::id)
        .collect(Collectors.toSet());
    List<UUID> unavailable = requested.stream().filter(id -> !available.contains(id)).toList();
    if (!unavailable.isEmpty()) {
      throw new ConflictException("Only available items can be traded.", unavailable);
    }
    Instant now = Now.of(clock);
    items.forEach(item -> item.trade(request.tradeId(), now));
    listingRepository.saveAll(items);
  }

  @Override
  @Transactional(readOnly = true)
  public ListingPage mine(UUID callerId, String cursor, Integer limit) throws ValidationException {
    int size = limit == null ? DEFAULT_LIMIT : limit;
    List<FieldError> errors = new ArrayList<>();
    if (size < 1 || size > MAX_LIMIT) {
      errors.add(limitError());
    }
    Optional<Position> after = cursorPosition(cursor, errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    PageRequest window = PageRequest.ofSize(size + 1);
    List<Listing> rows = after
        .map(p -> listingRepository.pageAfter(callerId, p.createdAt(), p.id(), window))
        .orElseGet(() -> listingRepository.firstPage(callerId, window));
    List<ListingResponse> responses = firstOf(rows, size).stream()
        .map(listing -> ListingResponse.from(listing, photoStorage::presignDownload)).toList();
    return new ListingPage(responses, cursorAfter(rows, size));
  }

  @Override
  @Transactional(readOnly = true)
  public PublicListingPage availableListings(UUID userId, String cursor, String limit) throws ValidationException {
    List<FieldError> errors = new ArrayList<>();
    final Integer size = requestedSize(limit, errors);
    Optional<Position> after = cursorPosition(cursor, errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    PageRequest window = PageRequest.ofSize(size + 1);
    List<Listing> rows = after
        .map(p -> listingRepository.availablePageAfter(userId, p.createdAt(), p.id(), window))
        .orElseGet(() -> listingRepository.availableFirstPage(userId, window));
    List<PublicListingResponse> items = firstOf(rows, size).stream()
        .map(listing -> PublicListingResponse.from(listing, photoStorage::presignDownload, null)).toList();
    return new PublicListingPage(items, cursorAfter(rows, size));
  }

  @Override
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public NearbyListingPage nearby(UUID callerId, String bearerToken, String latitude, String longitude,
      String radiusKm, String categoryId, String cursor, String limit)
      throws ValidationException, TaxonomyUnavailableException {
    List<FieldError> errors = new ArrayList<>();
    final Double lat = browseCoordinate(latitude, "latitude", MAX_LATITUDE, errors);
    final Double lon = browseCoordinate(longitude, "longitude", MAX_LONGITUDE, errors);
    final Integer radius = browseRadius(radiusKm, errors);
    final Integer size = requestedSize(limit, errors);
    Optional<DistancePosition> after = cursor == null ? Optional.empty() : DistancePosition.decode(cursor);
    if (cursor != null && after.isEmpty()) {
      errors.add(new FieldError("cursor", "is not a valid cursor"));
    }
    UUID category = null;
    if (categoryId != null) {
      try {
        category = UUID.fromString(categoryId);
      } catch (IllegalArgumentException e) {
        errors.add(unknownCategory());
      }
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    Set<UUID> leaves = null;
    if (category != null) {
      leaves = taxonomyClient.leavesUnder(bearerToken, category);
      if (leaves.isEmpty()) {
        throw new ValidationException(List.of(unknownCategory()));
      }
    }
    return nearbyPage(callerId, lat, lon, radius * METRES_PER_KM, leaves, after, size);
  }

  @Override
  @Transactional(readOnly = true)
  public CandidateListings candidates(String latitude, String longitude, String radiusKm, String excludeOwnerId)
      throws ValidationException {
    List<FieldError> errors = new ArrayList<>();
    final Double lat = browseCoordinate(latitude, "latitude", MAX_LATITUDE, errors);
    final Double lon = browseCoordinate(longitude, "longitude", MAX_LONGITUDE, errors);
    final Integer radius = browseRadius(radiusKm, errors);
    UUID excluded = validUuid(excludeOwnerId, "excludeOwnerId", errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    List<CandidateListing> listings = listingRepository.candidates(excluded, lat, lon, radius * METRES_PER_KM)
        .stream().map(CandidateListing::from).toList();
    return new CandidateListings(listings);
  }

  @Override
  @Transactional(readOnly = true)
  public OwnedListings availableByOwner(String userId) throws ValidationException {
    List<FieldError> errors = new ArrayList<>();
    UUID ownerId = validUuid(userId, "userId", errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    return new OwnedListings(listingRepository.availableByOwner(ownerId).stream().map(OwnedListing::from).toList());
  }

  private static void validTrade(TradeRequest request) throws ValidationException {
    List<FieldError> errors = new ArrayList<>();
    if (request.tradeId() == null) {
      errors.add(new FieldError("tradeId", "is required"));
    }
    List<UUID> itemIds = request.itemIds();
    if (itemIds == null) {
      errors.add(new FieldError("itemIds", "is required"));
    } else if (itemIds.isEmpty()) {
      errors.add(new FieldError("itemIds", "must not be empty"));
    } else if (itemIds.stream().anyMatch(Objects::isNull)) {
      errors.add(new FieldError("itemIds", "must not contain null"));
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
  }

  private NearbyListingPage nearbyPage(UUID callerId, double latitude, double longitude, double radiusMetres,
      Set<UUID> leaves, Optional<DistancePosition> after, int size) {
    PageRequest window = PageRequest.ofSize(size + 1);
    List<NearbyHit> hits;
    if (leaves == null) {
      hits = after
          .map(p -> listingRepository.nearbyAfter(callerId, latitude, longitude, radiusMetres, p.distance(),
              p.id(), window))
          .orElseGet(() -> listingRepository.nearby(callerId, latitude, longitude, radiusMetres, window));
    } else {
      hits = after
          .map(p -> listingRepository.nearbyInCategoriesAfter(callerId, latitude, longitude, radiusMetres,
              leaves, p.distance(), p.id(), window))
          .orElseGet(() -> listingRepository.nearbyInCategories(callerId, latitude, longitude, radiusMetres,
              leaves, window));
    }
    List<NearbyHit> kept = hits.size() > size ? hits.subList(0, size) : hits;
    Map<UUID, Listing> byId = listingRepository.findAllById(kept.stream().map(NearbyHit::getId).toList())
        .stream().collect(Collectors.toMap(Listing::id, Function.identity()));
    List<NearbyListingResponse> items = kept.stream()
        .filter(hit -> byId.containsKey(hit.getId()))
        .map(hit -> NearbyListingResponse.from(byId.get(hit.getId()), hit.getDistance(),
            photoStorage::presignDownload))
        .toList();
    String nextCursor = null;
    if (hits.size() > size) {
      NearbyHit last = kept.get(size - 1);
      nextCursor = new DistancePosition(last.getDistance(), last.getId()).encode();
    }
    return new NearbyListingPage(items, nextCursor);
  }

  private static Integer requestedSize(String limit, List<FieldError> errors) {
    if (limit == null) {
      return DEFAULT_LIMIT;
    }
    Integer size = wholeNumber(limit, MAX_LIMIT);
    if (size == null) {
      errors.add(limitError());
    }
    return size;
  }

  private static Optional<Position> cursorPosition(String cursor, List<FieldError> errors) {
    Optional<Position> position = cursor == null ? Optional.empty() : Position.decode(cursor);
    if (cursor != null && position.isEmpty()) {
      errors.add(new FieldError("cursor", "is not a valid cursor"));
    }
    return position;
  }

  private static List<Listing> firstOf(List<Listing> rows, int size) {
    return rows.size() > size ? rows.subList(0, size) : rows;
  }

  private static String cursorAfter(List<Listing> rows, int size) {
    return rows.size() > size ? Position.of(rows.get(size - 1)).encode() : null;
  }

  private static FieldError limitError() {
    return new FieldError("limit", "must be a whole number from 1 to " + MAX_LIMIT);
  }

  private static FieldError unknownCategory() {
    return new FieldError("categoryId", "must be the ID of an existing category");
  }

  private static Optional<Point> optionalPoint(String latitude, String longitude) throws ValidationException {
    if (latitude == null && longitude == null) {
      return Optional.empty();
    }
    List<FieldError> errors = new ArrayList<>();
    Double lat = browseCoordinate(latitude, "latitude", MAX_LATITUDE, errors);
    Double lon = browseCoordinate(longitude, "longitude", MAX_LONGITUDE, errors);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    return Optional.of(new Point(lat, lon));
  }

  private static Double browseCoordinate(String raw, String field, double limit, List<FieldError> errors) {
    return validCoordinate(parsedCoordinate(raw), field, limit, errors);
  }

  private static Integer browseRadius(String raw, List<FieldError> errors) {
    Integer radius = wholeNumber(raw, MAX_RADIUS_KM);
    if (radius == null) {
      errors.add(raw == null ? new FieldError("radiusKm", "is required")
          : new FieldError("radiusKm", "must be a whole number from 1 to " + MAX_RADIUS_KM));
    }
    return radius;
  }

  private static UUID validUuid(String raw, String field, List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError(field, "is required"));
      return null;
    }
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException e) {
      errors.add(new FieldError(field, "must be a UUID"));
      return null;
    }
  }

  private static Double parsedCoordinate(String raw) {
    if (raw == null) {
      return null;
    }
    try {
      return Double.parseDouble(raw);
    } catch (NumberFormatException e) {
      return Double.NaN;
    }
  }

  private static Integer wholeNumber(String raw, int max) {
    if (raw == null) {
      return null;
    }
    try {
      int value = Integer.parseInt(raw);
      return value >= 1 && value <= max ? value : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  @Override
  public void deleteAllByOwner(UUID ownerId) throws NotFoundException, PhotoStorageUnavailableException {
    if (!environment.acceptsProfiles(Profiles.of("qa"))) {
      throw new NotFoundException("This endpoint is only available in qa.");
    }
    listingRepository.idsByOwner(ownerId).forEach(photoStorage::deleteAll);
    listingRepository.deleteAllByOwner(ownerId);
  }

  private Listing.Details validDetails(String bearerToken, ListingRequest request, LocationRequest location)
      throws ValidationException, TaxonomyUnavailableException {
    List<FieldError> errors = new ArrayList<>();
    final String title = validText(request.title(), "title", MAX_TITLE_LENGTH, errors);
    final String description = validText(request.description(), "description", MAX_DESCRIPTION_LENGTH, errors);
    Optional<UUID> categoryId = validCategoryId(request.categoryId(), errors);
    final Condition condition = validEnum(Condition.class, request.condition(), "condition", errors);
    final ValueBand valueBand = validEnum(ValueBand.class, request.valueBand(), "valueBand", errors);
    Listing.Details place = null;
    if (location == null) {
      errors.add(new FieldError("location", "is required"));
    } else {
      place = validLocation(location, errors);
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    if (!taxonomyClient.isLeaf(bearerToken, categoryId.orElseThrow())) {
      throw new ValidationException(List.of(new FieldError("categoryId", "must be the ID of a leaf category")));
    }
    return new Listing.Details(title, description, categoryId.get(), condition, valueBand, place.latitude(),
        place.longitude(), place.cityName(), place.region(), place.countryCode());
  }

  private static Listing.Details validLocation(LocationRequest location, List<FieldError> errors) {
    Double latitude = validCoordinate(location.latitude(), "location.latitude", MAX_LATITUDE, errors);
    Double longitude = validCoordinate(location.longitude(), "location.longitude", MAX_LONGITUDE, errors);
    String city = validText(location.city(), "location.city", MAX_CITY_LENGTH, errors);
    String region = validRegion(location.region(), errors);
    String countryCode = validCountryCode(location.countryCode(), errors);
    return new Listing.Details(null, null, null, null, null, latitude == null ? 0 : latitude,
        longitude == null ? 0 : longitude, city, region, countryCode);
  }

  private static String validText(String raw, String field, int max, List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError(field, "is required"));
      return null;
    }
    TrimmedText text = TrimmedText.of(raw);
    if (text.length() < 1 || text.length() > max) {
      errors.add(new FieldError(field, "must be 1 to " + max + " characters after trimming spaces"));
      return null;
    }
    return text.value();
  }

  private static String validRegion(String raw, List<FieldError> errors) {
    if (raw == null) {
      return null;
    }
    TrimmedText text = TrimmedText.of(raw);
    if (text.length() > MAX_REGION_LENGTH) {
      errors.add(new FieldError("location.region",
          "must be at most " + MAX_REGION_LENGTH + " characters after trimming spaces"));
      return null;
    }
    return text.length() == 0 ? null : text.value();
  }

  private static String validCountryCode(String raw, List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError("location.countryCode", "is required"));
      return null;
    }
    if (!COUNTRY_CODE.matcher(raw).matches()) {
      errors.add(new FieldError("location.countryCode", "must be exactly " + COUNTRY_CODE_LENGTH + " letters"));
      return null;
    }
    return raw.toUpperCase(java.util.Locale.ROOT);
  }

  private static Double validCoordinate(Double raw, String field, double limit, List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError(field, "is required"));
      return null;
    }
    if (raw.isNaN() || Math.abs(raw) > limit) {
      errors.add(new FieldError(field, "must be a number from -" + (int) limit + " to " + (int) limit));
      return null;
    }
    return raw;
  }

  private static Optional<UUID> validCategoryId(String raw, List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError("categoryId", "is required"));
      return Optional.empty();
    }
    try {
      return Optional.of(UUID.fromString(raw));
    } catch (IllegalArgumentException e) {
      errors.add(new FieldError("categoryId", "must be the ID of a leaf category"));
      return Optional.empty();
    }
  }

  private static <E extends Enum<E>> E validEnum(Class<E> type, String raw, String field,
      List<FieldError> errors) {
    if (raw == null) {
      errors.add(new FieldError(field, "is required"));
      return null;
    }
    try {
      return Enum.valueOf(type, raw);
    } catch (IllegalArgumentException e) {
      String names = String.join(", ", Arrays.stream(type.getEnumConstants()).map(Enum::name).toList());
      errors.add(new FieldError(field, "must be one of " + names));
      return null;
    }
  }

  private record Point(double latitude, double longitude) {
  }

  private record Position(Instant createdAt, UUID id) {

    static Position of(Listing listing) {
      return new Position(listing.createdAt(), listing.id());
    }

    String encode() {
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString((createdAt + CURSOR_SEPARATOR + id).getBytes(StandardCharsets.UTF_8));
    }

    static Optional<Position> decode(String cursor) {
      try {
        String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        int split = text.indexOf(CURSOR_SEPARATOR);
        return Optional.of(new Position(Instant.parse(text.substring(0, split)),
            UUID.fromString(text.substring(split + 1))));
      } catch (RuntimeException e) {
        return Optional.empty();
      }
    }
  }

  private record DistancePosition(double distance, UUID id) {

    String encode() {
      return Base64.getUrlEncoder().withoutPadding()
          .encodeToString((Double.toString(distance) + CURSOR_SEPARATOR + id).getBytes(StandardCharsets.UTF_8));
    }

    static Optional<DistancePosition> decode(String cursor) {
      try {
        String text = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        int split = text.indexOf(CURSOR_SEPARATOR);
        double distance = Double.parseDouble(text.substring(0, split));
        if (Double.isNaN(distance) || Double.isInfinite(distance)) {
          return Optional.empty();
        }
        return Optional.of(new DistancePosition(distance, UUID.fromString(text.substring(split + 1))));
      } catch (RuntimeException e) {
        return Optional.empty();
      }
    }
  }
}
