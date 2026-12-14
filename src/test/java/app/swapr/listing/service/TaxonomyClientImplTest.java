package app.swapr.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.swapr.listing.exception.TaxonomyUnavailableException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TaxonomyClientImplTest {

  private static final UUID ROOT = UUID.randomUUID();
  private static final UUID BRANCH = UUID.randomUUID();
  private static final UUID DEEP_LEAF = UUID.randomUUID();
  private static final UUID SHALLOW_LEAF = UUID.randomUUID();
  private static final String TREE =
      """
      [{"id":"%s","name":"Sport","leaf":false,"children":[
        {"id":"%s","name":"Climbing","leaf":false,"children":[
          {"id":"%s","name":"Bouldering","leaf":true,"children":[]}]},
        {"id":"%s","name":"Skates","leaf":true,"children":[]}]}]
      """.formatted(ROOT, BRANCH, DEEP_LEAF, SHALLOW_LEAF);

  private MockRestServiceServer server;
  private TaxonomyClient taxonomyClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://user-service");
    server = MockRestServiceServer.bindTo(builder).build();
    taxonomyClient = new TaxonomyClientImpl(builder.build());
  }

  @Test
  void collectsLeavesFromNestedTreeAndForwardsCallerToken() {
    server.expect(requestTo("http://user-service/v1/taxonomy"))
        .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer caller-token"))
        .andRespond(withSuccess(TREE, MediaType.APPLICATION_JSON));

    assertThat(taxonomyClient.isLeaf("caller-token", DEEP_LEAF)).isTrue();
    assertThat(taxonomyClient.isLeaf("caller-token", SHALLOW_LEAF)).isTrue();
    assertThat(taxonomyClient.isLeaf("caller-token", BRANCH)).isFalse();
    assertThat(taxonomyClient.isLeaf("caller-token", UUID.randomUUID())).isFalse();
    server.verify();
  }

  @Test
  void failedFetchBecomesUnavailableAndIsNotCached() {
    server.expect(requestTo("http://user-service/v1/taxonomy")).andRespond(withServerError());
    server.expect(requestTo("http://user-service/v1/taxonomy"))
        .andRespond(withSuccess(TREE, MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> taxonomyClient.isLeaf("t", DEEP_LEAF))
        .isInstanceOf(TaxonomyUnavailableException.class);
    assertThat(taxonomyClient.isLeaf("t", DEEP_LEAF)).isTrue();
    server.verify();
  }
}
