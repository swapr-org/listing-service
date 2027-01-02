package app.swapr.listing.service;

import app.swapr.listing.exception.PhotoStorageUnavailableException;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Stores listing photos, each under its listing. */
public interface PhotoStorage {

  /** Returns a URL the client can PUT exactly one file of this type and size to. */
  Upload presignUpload(UUID listingId, UUID photoId, String contentType, long sizeBytes);

  /** Returns a URL the photo can be fetched from for a limited time. */
  String presignDownload(UUID listingId, UUID photoId);

  /** Returns the stored file's size, type and first bytes, or empty when there is no such file. */
  Optional<StoredFile> read(UUID listingId, UUID photoId, int length) throws PhotoStorageUnavailableException;

  /** Deletes one photo's file; a failure is logged, not thrown. */
  void delete(UUID listingId, UUID photoId);

  /** Deletes every file stored for the listing. */
  void deleteAll(UUID listingId) throws PhotoStorageUnavailableException;

  /** What storage holds about a file, with the bytes it starts with. */
  record StoredFile(String contentType, long sizeBytes, byte[] start) {
  }

  /** A presigned upload: the URL, the headers the client must set and when the URL stops working. */
  record Upload(String url, Map<String, String> headers, Instant expiresAt) {
  }
}
