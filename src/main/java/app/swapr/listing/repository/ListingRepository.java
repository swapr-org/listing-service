package app.swapr.listing.repository;

import app.swapr.listing.model.Listing;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores listings. */
public interface ListingRepository extends JpaRepository<Listing, UUID> {

  String POINT = "CAST(ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326) AS geography)";
  String DISTANCE = "ST_Distance(l.location, " + POINT + ")";
  String NEARBY_SELECT = "select l.id as id, " + DISTANCE + " as distance from listings l ";
  String CANDIDATE_SELECT = "select l.id as id, l.owner_id as \"ownerId\", l.category_id as \"categoryId\", "
      + "l.value_band as \"valueBand\", " + DISTANCE + " as distance from listings l ";
  String NEARBY_FILTER = "where l.status = 'AVAILABLE' and l.owner_id <> :ownerId "
      + "and ST_DWithin(l.location, " + POINT + ", :radiusMetres) ";
  String NEARBY_CATEGORIES = "and l.category_id in (:categoryIds) ";
  String NEARBY_AFTER = "and (" + DISTANCE + " > :distance or (" + DISTANCE + " = :distance and l.id > :id)) ";
  String NEARBY_ORDER = "order by distance, l.id";

  /** Returns an owner's newest listings. */
  @Query("select l from Listing l where l.ownerId = :ownerId order by l.createdAt desc, l.id desc")
  List<Listing> firstPage(@Param("ownerId") UUID ownerId, Pageable page);

  /** Returns an owner's listings that come after the given position in newest-first order. */
  @Query("select l from Listing l where l.ownerId = :ownerId "
      + "and (l.createdAt < :createdAt or (l.createdAt = :createdAt and l.id < :id)) "
      + "order by l.createdAt desc, l.id desc")
  List<Listing> pageAfter(@Param("ownerId") UUID ownerId, @Param("createdAt") Instant createdAt,
      @Param("id") UUID id, Pageable page);

  /** Returns an owner's newest available listings. */
  @Query("select l from Listing l where l.ownerId = :ownerId "
      + "and l.status = app.swapr.listing.model.ListingStatus.AVAILABLE order by l.createdAt desc, l.id desc")
  List<Listing> availableFirstPage(@Param("ownerId") UUID ownerId, Pageable page);

  /** Returns an owner's available listings that come after the given position in newest-first order. */
  @Query("select l from Listing l where l.ownerId = :ownerId "
      + "and l.status = app.swapr.listing.model.ListingStatus.AVAILABLE "
      + "and (l.createdAt < :createdAt or (l.createdAt = :createdAt and l.id < :id)) "
      + "order by l.createdAt desc, l.id desc")
  List<Listing> availablePageAfter(@Param("ownerId") UUID ownerId, @Param("createdAt") Instant createdAt,
      @Param("id") UUID id, Pageable page);

  /** Returns every available listing an owner has, newest first. */
  @Query("select l from Listing l where l.ownerId = :ownerId "
      + "and l.status = app.swapr.listing.model.ListingStatus.AVAILABLE order by l.createdAt desc, l.id desc")
  List<Listing> availableByOwner(@Param("ownerId") UUID ownerId);

  /** Returns the IDs of every listing an owner has. */
  @Query("select l.id from Listing l where l.ownerId = :ownerId")
  List<UUID> idsByOwner(@Param("ownerId") UUID ownerId);

  /** Returns the listings with the given IDs in ID order, locked for update until the transaction ends. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select l from Listing l where l.id in :ids order by l.id")
  List<Listing> lockAllByIds(@Param("ids") Collection<UUID> ids);

  /** Deletes every listing an owner has. */
  @Modifying
  @Query("delete from Listing l where l.ownerId = :ownerId")
  void deleteAllByOwner(@Param("ownerId") UUID ownerId);

  /** Returns one listing's distance in metres from a point. */
  @Query(value = "select " + DISTANCE + " from listings l where l.id = :id", nativeQuery = true)
  double distanceMetres(@Param("id") UUID id, @Param("latitude") double latitude,
      @Param("longitude") double longitude);

  /** Returns every available listing of other owners within the radius, nearest first. */
  @Query(value = CANDIDATE_SELECT + NEARBY_FILTER + NEARBY_ORDER, nativeQuery = true)
  List<CandidateHit> candidates(@Param("ownerId") UUID ownerId, @Param("latitude") double latitude,
      @Param("longitude") double longitude, @Param("radiusMetres") double radiusMetres);

  /** Returns the nearest available listings of other owners within the radius, nearest first. */
  @Query(value = NEARBY_SELECT + NEARBY_FILTER + NEARBY_ORDER, nativeQuery = true)
  List<NearbyHit> nearby(@Param("ownerId") UUID ownerId, @Param("latitude") double latitude,
      @Param("longitude") double longitude, @Param("radiusMetres") double radiusMetres, Pageable page);

  /** Returns the nearby listings that come after the given distance and ID. */
  @Query(value = NEARBY_SELECT + NEARBY_FILTER + NEARBY_AFTER + NEARBY_ORDER, nativeQuery = true)
  List<NearbyHit> nearbyAfter(@Param("ownerId") UUID ownerId, @Param("latitude") double latitude,
      @Param("longitude") double longitude, @Param("radiusMetres") double radiusMetres,
      @Param("distance") double distance, @Param("id") UUID id, Pageable page);

  /** Returns the nearby listings in any of the given categories. */
  @Query(value = NEARBY_SELECT + NEARBY_FILTER + NEARBY_CATEGORIES + NEARBY_ORDER, nativeQuery = true)
  List<NearbyHit> nearbyInCategories(@Param("ownerId") UUID ownerId, @Param("latitude") double latitude,
      @Param("longitude") double longitude, @Param("radiusMetres") double radiusMetres,
      @Param("categoryIds") Collection<UUID> categoryIds, Pageable page);

  /** Returns the nearby listings in any of the given categories that come after the given distance and ID. */
  @Query(value = NEARBY_SELECT + NEARBY_FILTER + NEARBY_CATEGORIES + NEARBY_AFTER + NEARBY_ORDER,
      nativeQuery = true)
  List<NearbyHit> nearbyInCategoriesAfter(@Param("ownerId") UUID ownerId, @Param("latitude") double latitude,
      @Param("longitude") double longitude, @Param("radiusMetres") double radiusMetres,
      @Param("categoryIds") Collection<UUID> categoryIds, @Param("distance") double distance,
      @Param("id") UUID id, Pageable page);
}
