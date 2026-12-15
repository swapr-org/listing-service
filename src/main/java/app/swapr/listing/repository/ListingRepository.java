package app.swapr.listing.repository;

import app.swapr.listing.model.Listing;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Stores listings. */
public interface ListingRepository extends JpaRepository<Listing, UUID> {

  /** Returns an owner's newest listings. */
  @Query("select l from Listing l where l.ownerId = :ownerId order by l.createdAt desc, l.id desc")
  List<Listing> firstPage(@Param("ownerId") UUID ownerId, Pageable page);

  /** Returns an owner's listings that come after the given position in newest-first order. */
  @Query("select l from Listing l where l.ownerId = :ownerId "
      + "and (l.createdAt < :createdAt or (l.createdAt = :createdAt and l.id < :id)) "
      + "order by l.createdAt desc, l.id desc")
  List<Listing> pageAfter(@Param("ownerId") UUID ownerId, @Param("createdAt") Instant createdAt,
      @Param("id") UUID id, Pageable page);

  /** Deletes every listing an owner has. */
  @Modifying
  @Query("delete from Listing l where l.ownerId = :ownerId")
  void deleteAllByOwner(@Param("ownerId") UUID ownerId);
}
