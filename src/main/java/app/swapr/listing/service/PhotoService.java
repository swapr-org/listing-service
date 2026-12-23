package app.swapr.listing.service;

import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.PhotoListRequest;
import app.swapr.listing.dto.PhotoUploadRequest;
import app.swapr.listing.dto.PhotoUploadResponse;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.ValidationException;
import java.util.UUID;

/** Manages the photos of the caller's listings. */
public interface PhotoService {

  /** Returns where to upload one photo of the caller's available listing. */
  PhotoUploadResponse requestUpload(UUID callerId, UUID listingId, PhotoUploadRequest request)
      throws NotFoundException, ForbiddenException, ConflictException, ValidationException;

  /** Sets the full ordered list of photos of the caller's available listing. */
  ListingResponse replace(UUID callerId, UUID listingId, PhotoListRequest request) throws NotFoundException,
      ForbiddenException, ConflictException, ValidationException, PhotoStorageUnavailableException;
}
