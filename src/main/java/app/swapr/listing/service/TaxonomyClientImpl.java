package app.swapr.listing.service;

import app.swapr.listing.dto.CategoryNode;
import app.swapr.listing.exception.TaxonomyUnavailableException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class TaxonomyClientImpl implements TaxonomyClient {

  private static final String UNAVAILABLE = "Category check is unavailable.";

  private final RestClient restClient;
  private volatile Set<UUID> leafIds;

  TaxonomyClientImpl(RestClient restClient) {
    this.restClient = restClient;
  }

  @Override
  public boolean isLeaf(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException {
    Set<UUID> known = leafIds;
    if (known != null && known.contains(categoryId)) {
      return true;
    }
    Set<UUID> fresh = fetchLeafIds(bearerToken);
    leafIds = fresh;
    return fresh.contains(categoryId);
  }

  private Set<UUID> fetchLeafIds(String bearerToken) throws TaxonomyUnavailableException {
    try {
      List<CategoryNode> tree = restClient.get()
          .uri("/v1/taxonomy")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
          .retrieve()
          .body(new ParameterizedTypeReference<List<CategoryNode>>() { });
      if (tree == null) {
        throw new TaxonomyUnavailableException(UNAVAILABLE);
      }
      Set<UUID> ids = new HashSet<>();
      collectLeaves(tree, ids);
      return Set.copyOf(ids);
    } catch (RestClientException | IllegalArgumentException e) {
      throw new TaxonomyUnavailableException(UNAVAILABLE);
    }
  }

  private static void collectLeaves(List<CategoryNode> nodes, Set<UUID> ids) {
    for (CategoryNode node : nodes) {
      if (node.leaf()) {
        ids.add(node.id());
      }
      if (node.children() != null) {
        collectLeaves(node.children(), ids);
      }
    }
  }
}
