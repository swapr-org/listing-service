package app.swapr.listing.service;

import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.PhotoListRequest;
import app.swapr.listing.dto.PhotoUploadRequest;
import app.swapr.listing.dto.PhotoUploadResponse;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.FieldError;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.model.Listing;
import app.swapr.listing.repository.ListingRepository;
import app.swapr.listing.util.Now;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class PhotoServiceImpl implements PhotoService {

  private static final int MAX_SIZE_BYTES = 5 * 1024 * 1024;
  private static final int MAX_PHOTOS = 8;

  private final ListingRepository listingRepository;
  private final PhotoStorage photoStorage;
  private final Clock clock;

  PhotoServiceImpl(ListingRepository listingRepository, PhotoStorage photoStorage, Clock clock) {
    this.listingRepository = listingRepository;
    this.photoStorage = photoStorage;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public PhotoUploadResponse requestUpload(UUID callerId, UUID listingId, PhotoUploadRequest request)
      throws NotFoundException, ForbiddenException, ConflictException, ValidationException {
    ListingAccess.editable(listingRepository, callerId, listingId);
    List<FieldError> errors = new ArrayList<>();
    if (ImageType.of(request.contentType()).isEmpty()) {
      errors.add(new FieldError("contentType", "must be one of " + ImageType.contentTypes()));
    }
    Long size = request.sizeBytes();
    if (size == null || size < 1 || size > MAX_SIZE_BYTES) {
      errors.add(new FieldError("sizeBytes", "must be from 1 to " + MAX_SIZE_BYTES));
    }
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
    UUID photoId = UUID.randomUUID();
    PhotoStorage.Upload upload = photoStorage.presignUpload(listingId, photoId, request.contentType(), size);
    return new PhotoUploadResponse(photoId, upload.url(), upload.headers(), upload.expiresAt());
  }

  @Override
  public ListingResponse replace(UUID callerId, UUID listingId, PhotoListRequest request) throws NotFoundException,
      ForbiddenException, ConflictException, ValidationException, PhotoStorageUnavailableException {
    Listing listing = ListingAccess.editable(listingRepository, callerId, listingId);
    List<UUID> wanted = validPhotoIds(request.photoIds());
    List<UUID> current = listing.photoIds();
    for (UUID photoId : wanted) {
      if (!current.contains(photoId)) {
        checkAttachable(listing, photoId);
      }
    }
    if (!wanted.equals(current)) {
      listing.replacePhotos(wanted, Now.of(clock));
      listingRepository.save(listing);
      List<UUID> removed = current.stream().filter(photoId -> !wanted.contains(photoId)).toList();
      AfterCommit.run(() -> removed.forEach(photoId -> photoStorage.delete(listingId, photoId)));
    }
    return ListingResponse.from(listing, photoStorage::presignDownload);
  }

  private static List<UUID> validPhotoIds(List<String> raw) throws ValidationException {
    if (raw == null) {
      throw invalidPhotoIds("is required");
    }
    if (raw.size() > MAX_PHOTOS) {
      throw invalidPhotoIds("must hold at most " + MAX_PHOTOS + " photos");
    }
    List<UUID> ids = new ArrayList<>();
    for (String entry : raw) {
      if (entry == null) {
        throw invalidPhotoIds("must hold only photo IDs");
      }
      try {
        ids.add(UUID.fromString(entry));
      } catch (IllegalArgumentException e) {
        throw invalidPhotoIds("must hold only photo IDs");
      }
    }
    if (new HashSet<>(ids).size() < ids.size()) {
      throw invalidPhotoIds("must not hold the same photo twice");
    }
    return ids;
  }

  private void checkAttachable(Listing listing, UUID photoId)
      throws ValidationException, PhotoStorageUnavailableException {
    if (listing.hasRemovedPhoto(photoId)) {
      throw noUploadedFile();
    }
    PhotoStorage.StoredFile file = photoStorage.read(listing.id(), photoId, ImageType.SIGNATURE_LENGTH)
        .orElseThrow(PhotoServiceImpl::noUploadedFile);
    boolean image = ImageType.of(file.contentType()).filter(type -> type.matches(file.start())).isPresent();
    if (!image || file.sizeBytes() > MAX_SIZE_BYTES) {
      throw invalidPhotoIds("holds a file that is not a JPEG, PNG or WebP image of at most " + MAX_SIZE_BYTES
          + " bytes matching its content type");
    }
  }

  private static ValidationException noUploadedFile() {
    return invalidPhotoIds("holds a photo with no uploaded file for this listing");
  }

  private static ValidationException invalidPhotoIds(String message) {
    return new ValidationException(List.of(new FieldError("photoIds", message)));
  }
}
