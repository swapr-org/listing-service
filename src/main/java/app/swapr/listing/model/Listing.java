package app.swapr.listing.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

/** An item a user has put up for trade. */
@Entity
@Table(name = "listings")
public class Listing {

  private static final int WGS84 = 4326;
  private static final int PHOTO_BATCH_SIZE = 50;
  private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), WGS84);

  @Id
  private UUID id;

  @Version
  private Long version;

  @Column(name = "owner_id")
  private UUID ownerId;

  private String title;

  private String description;

  @Column(name = "category_id")
  private UUID categoryId;

  @Enumerated(EnumType.STRING)
  @Column(name = "condition")
  private Condition condition;

  @Enumerated(EnumType.STRING)
  @Column(name = "value_band")
  private ValueBand valueBand;

  @Enumerated(EnumType.STRING)
  private ListingStatus status;

  @Column(name = "trade_id")
  private UUID tradeId;

  @JdbcTypeCode(SqlTypes.GEOGRAPHY)
  @Column(columnDefinition = "geography(Point,4326)")
  private Point location;

  @Column(name = "city_name")
  private String cityName;

  private String region;

  @Column(name = "country_code")
  private String countryCode;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "updated_at")
  private Instant updatedAt;

  @ElementCollection
  @CollectionTable(name = "listing_photos", joinColumns = @JoinColumn(name = "listing_id"))
  @OrderColumn(name = "position")
  @Column(name = "photo_id")
  @BatchSize(size = PHOTO_BATCH_SIZE)
  private List<UUID> photoIds = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "listing_removed_photos", joinColumns = @JoinColumn(name = "listing_id"))
  @Column(name = "photo_id")
  private Set<UUID> removedPhotoIds = new HashSet<>();

  Listing() {
  }

  /** Creates an available listing. */
  public Listing(UUID id, UUID ownerId, Details details, Instant now) {
    this.id = id;
    this.ownerId = ownerId;
    this.status = ListingStatus.AVAILABLE;
    this.createdAt = now;
    apply(details, now);
  }

  /** The editable fields of a listing, with the location as latitude and longitude. */
  public record Details(String title, String description, UUID categoryId, Condition condition,
      ValueBand valueBand, double latitude, double longitude, String cityName, String region,
      String countryCode) {
  }

  /** Replaces every editable field, updated at {@code now}. */
  public void replace(Details details, Instant now) {
    apply(details, now);
  }

  /** Marks the listing withdrawn, updated at {@code now}. */
  public void withdraw(Instant now) {
    this.status = ListingStatus.WITHDRAWN;
    this.updatedAt = now;
  }

  /** Replaces the ordered photos, cover first, and records the ones left out as removed. */
  public void replacePhotos(List<UUID> ids, Instant now) {
    photoIds.stream().filter(photoId -> !ids.contains(photoId)).forEach(removedPhotoIds::add);
    photoIds.clear();
    photoIds.addAll(ids);
    this.updatedAt = now;
  }

  /** Marks the listing traded under {@code tradeId}, updated at {@code now}. */
  public void trade(UUID tradeId, Instant now) {
    this.status = ListingStatus.TRADED;
    this.tradeId = tradeId;
    this.updatedAt = now;
  }

  private void apply(Details details, Instant now) {
    this.title = details.title();
    this.description = details.description();
    this.categoryId = details.categoryId();
    this.condition = details.condition();
    this.valueBand = details.valueBand();
    this.location = GEOMETRY.createPoint(new Coordinate(details.longitude(), details.latitude()));
    this.cityName = details.cityName();
    this.region = details.region();
    this.countryCode = details.countryCode();
    this.updatedAt = now;
  }

  /** Returns the listing ID. */
  public UUID id() {
    return id;
  }

  /** Returns the owner's user ID. */
  public UUID ownerId() {
    return ownerId;
  }

  /** Returns the title. */
  public String title() {
    return title;
  }

  /** Returns the description. */
  public String description() {
    return description;
  }

  /** Returns the category ID. */
  public UUID categoryId() {
    return categoryId;
  }

  /** Returns the condition. */
  public Condition condition() {
    return condition;
  }

  /** Returns the value band. */
  public ValueBand valueBand() {
    return valueBand;
  }

  /** Returns the status. */
  public ListingStatus status() {
    return status;
  }

  /** Returns the ID of the trade that took the item, or null. */
  public UUID tradeId() {
    return tradeId;
  }

  /** Returns the location point, with x as longitude. */
  public Point location() {
    return location;
  }

  /** Returns the city name. */
  public String cityName() {
    return cityName;
  }

  /** Returns the region, or null. */
  public String region() {
    return region;
  }

  /** Returns the ISO country code. */
  public String countryCode() {
    return countryCode;
  }

  /** Returns the photo IDs in order, cover first. */
  public List<UUID> photoIds() {
    return List.copyOf(photoIds);
  }

  /** Returns whether the photo was once removed from this listing. */
  public boolean hasRemovedPhoto(UUID photoId) {
    return removedPhotoIds.contains(photoId);
  }

  /** Returns when the listing was created. */
  public Instant createdAt() {
    return createdAt;
  }

  /** Returns when the listing last changed. */
  public Instant updatedAt() {
    return updatedAt;
  }
}
