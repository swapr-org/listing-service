package app.swapr.listing.config;

import app.swapr.listing.dto.CancelOffersRequest;
import app.swapr.listing.dto.CandidateListing;
import app.swapr.listing.dto.CandidateListings;
import app.swapr.listing.dto.CategoryNode;
import app.swapr.listing.dto.CityResponse;
import app.swapr.listing.dto.ListingPage;
import app.swapr.listing.dto.ListingRequest;
import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.LocationRequest;
import app.swapr.listing.dto.NearbyListingPage;
import app.swapr.listing.dto.NearbyListingResponse;
import app.swapr.listing.dto.OwnedListing;
import app.swapr.listing.dto.OwnedListings;
import app.swapr.listing.dto.PhotoListRequest;
import app.swapr.listing.dto.PhotoResponse;
import app.swapr.listing.dto.PhotoUploadRequest;
import app.swapr.listing.dto.PhotoUploadResponse;
import app.swapr.listing.dto.PublicListingResponse;
import app.swapr.listing.dto.TradeRequest;
import app.swapr.listing.exception.FieldError;
import app.swapr.listing.model.Condition;
import app.swapr.listing.model.ListingStatus;
import app.swapr.listing.model.ValueBand;
import app.swapr.listing.repository.CandidateHit;
import app.swapr.listing.repository.NearbyHit;
import java.util.UUID;
import org.geolatte.geom.codec.PostgisWkbDecoder;
import org.geolatte.geom.codec.PostgisWkbV2Encoder;
import org.geolatte.geom.codec.PostgisWktDecoder;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ImportRuntimeHints;

@Configuration(proxyBeanMethods = false)
@ImportRuntimeHints(NativeImageHints.class)
class NativeImageHints implements RuntimeHintsRegistrar {

  @Override
  public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
    hints.reflection().registerType(UUID[].class);
    new BindingReflectionHintsRegistrar().registerReflectionHints(hints.reflection(),
        FieldError.class, ListingRequest.class, LocationRequest.class, ListingResponse.class,
        PublicListingResponse.class, CityResponse.class, ListingPage.class, CategoryNode.class,
        NearbyListingResponse.class, NearbyListingPage.class, NearbyHit.class, PhotoUploadRequest.class,
        PhotoUploadResponse.class, PhotoListRequest.class, PhotoResponse.class, TradeRequest.class,
        Condition.class, ValueBand.class, ListingStatus.class, CandidateHit.class, CandidateListing.class,
        CandidateListings.class, OwnedListing.class, OwnedListings.class, CancelOffersRequest.class);
    hints.reflection().registerType(Geometry.class, MemberCategory.values());
    hints.reflection().registerType(Point.class, MemberCategory.values());
    hints.reflection().registerType(TypeReference.of("org.hibernate.spatial.HSMessageLogger_$logger"),
        MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
    hints.reflection().registerType(PostgisWkbV2Encoder.class, MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
    hints.reflection().registerType(PostgisWkbDecoder.class, MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
    hints.reflection().registerType(PostgisWktDecoder.class, MemberCategory.INVOKE_PUBLIC_CONSTRUCTORS);
    hints.resources().registerPattern("spatial_ref_sys.txt");
  }
}
