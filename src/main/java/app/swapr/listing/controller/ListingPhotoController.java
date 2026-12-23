package app.swapr.listing.controller;

import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.PhotoListRequest;
import app.swapr.listing.dto.PhotoUploadRequest;
import app.swapr.listing.dto.PhotoUploadResponse;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.service.PhotoService;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/listings/{id}/photos")
class ListingPhotoController {

  private final PhotoService photoService;

  ListingPhotoController(PhotoService photoService) {
    this.photoService = photoService;
  }

  @PostMapping("/uploads")
  PhotoUploadResponse requestUpload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody PhotoUploadRequest request)
      throws NotFoundException, ForbiddenException, ConflictException, ValidationException {
    return photoService.requestUpload(UUID.fromString(jwt.getSubject()), id, request);
  }

  @PutMapping
  ListingResponse replace(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody PhotoListRequest request) throws NotFoundException, ForbiddenException, ConflictException,
      ValidationException, PhotoStorageUnavailableException {
    return photoService.replace(UUID.fromString(jwt.getSubject()), id, request);
  }
}
