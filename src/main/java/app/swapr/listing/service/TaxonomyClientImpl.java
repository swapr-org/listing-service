package app.swapr.listing.service;

import app.swapr.listing.dto.CategoryNode;
import app.swapr.listing.exception.TaxonomyUnavailableException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class TaxonomyClientImpl implements TaxonomyClient {

  private static final String UNAVAILABLE = "Category service is unavailable.";

  private final RestClient restClient;
  private volatile Map<UUID, Taxon> taxa;

  TaxonomyClientImpl(RestClient userServiceClient) {
    this.restClient = userServiceClient;
  }

  @Override
  public boolean isLeaf(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException {
    Taxon taxon = find(bearerToken, categoryId);
    return taxon != null && taxon.leaf();
  }

  @Override
  public Set<UUID> leavesUnder(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException {
    Taxon taxon = find(bearerToken, categoryId);
    return taxon == null ? Set.of() : taxon.leaves();
  }

  private Taxon find(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException {
    Map<UUID, Taxon> known = taxa;
    if (known != null && known.containsKey(categoryId)) {
      return known.get(categoryId);
    }
    Map<UUID, Taxon> fresh = fetch(bearerToken);
    taxa = fresh;
    return fresh.get(categoryId);
  }

  private Map<UUID, Taxon> fetch(String bearerToken) throws TaxonomyUnavailableException {
    try {
      List<CategoryNode> tree = restClient.get()
          .uri("/v1/taxonomy")
          .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
          .retrieve()
          .body(new ParameterizedTypeReference<List<CategoryNode>>() { });
      if (tree == null) {
        throw new TaxonomyUnavailableException(UNAVAILABLE);
      }
      Map<UUID, Taxon> index = new HashMap<>();
      collect(tree, index);
      return Map.copyOf(index);
    } catch (RestClientException | IllegalArgumentException e) {
      throw new TaxonomyUnavailableException(UNAVAILABLE);
    }
  }

  private static Set<UUID> collect(List<CategoryNode> nodes, Map<UUID, Taxon> index) {
    Set<UUID> all = new HashSet<>();
    for (CategoryNode node : nodes) {
      Set<UUID> leaves = new HashSet<>();
      if (node.leaf()) {
        leaves.add(node.id());
      }
      if (node.children() != null) {
        leaves.addAll(collect(node.children(), index));
      }
      index.put(node.id(), new Taxon(node.leaf(), Set.copyOf(leaves)));
      all.addAll(leaves);
    }
    return all;
  }

  private record Taxon(boolean leaf, Set<UUID> leaves) {
  }
}
