/*
 * The MIT License (MIT)
 *
 * Copyright 2026 Crown Copyright (Health Education England)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
 * associated documentation files (the "Software"), to deal in the Software without restriction,
 * including without limitation the rights to use, copy, modify, merge, publish, distribute,
 * sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
 * NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package uk.nhs.hee.tis.trainee.reference.dto.validator;

import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flipkart.zjsonpatch.JsonPatch;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.nhs.hee.tis.trainee.reference.dto.CdcEvent;
import uk.nhs.hee.tis.trainee.reference.dto.CdcEventType;

class CdcEventTest {

  private static final String TIS_ID = "abc-123";
  private static final ObjectMapper MAPPER = new ObjectMapper();

  private List<JsonNode> insertPatch;
  private List<JsonNode> updatePatch;
  private List<JsonNode> deletePatch;
  private List<JsonNode> updatePatchWithTest;

  @BeforeEach
  void setUp() throws IOException {
    String patchTemplate = """
        {
          "id": "%s",
          "name": "%s"
        }
        """;

    insertPatch = List.of(MAPPER.readTree("""
        {"op":"add","path":"","value":%s}
        """.formatted(patchTemplate.formatted(TIS_ID, "Test"))));

    updatePatch = List.of(MAPPER.readTree("""
        {"op":"replace","path":"","value":%s}
        """.formatted(patchTemplate.formatted(TIS_ID, "Updated"))));

    deletePatch = List.of(MAPPER.readTree("""
        {"op":"remove","path":""}
        """));

    updatePatchWithTest = List.of(
        MAPPER.readTree("""
            {"op":"test","path":"/name","value":"Original"}
            """),
        updatePatch.get(0));
  }

  @Test
  void shouldReturnInsertEventType() {
    CdcEvent event = new CdcEvent(insertPatch, null);
    assertThat("Unexpected event type.", event.getEventType(), is(CdcEventType.INSERT));
  }

  @Test
  void shouldReturnUpdateEventType() {
    CdcEvent event = new CdcEvent(updatePatch, null);
    assertThat("Unexpected event type.", event.getEventType(), is(CdcEventType.UPDATE));
  }

  @Test
  void shouldReturnDeleteEventType() {
    CdcEvent event = new CdcEvent(deletePatch, null);
    assertThat("Unexpected event type.", event.getEventType(), is(CdcEventType.DELETE));
  }

  @Test
  void shouldReturnUpdateEventTypeWhenNoRootOperation() throws IOException {
    List<JsonNode> patch = List.of(MAPPER.readTree("""
        {"op":"replace","path":"/name","value":"Updated"}
        """));
    CdcEvent event = new CdcEvent(patch, null);
    assertThat("Unexpected event type.", event.getEventType(), is(CdcEventType.UPDATE));
  }

  @Test
  void shouldGetPatch() {
    CdcEvent event = new CdcEvent(updatePatch, null);
    JsonNode patch = event.getPatch();

    JsonNode target = MAPPER.createObjectNode();
    JsonNode result = JsonPatch.apply(patch, target);

    assertThat("Unexpected name.", result.path("name").asText(), is("Updated"));
    assertThat("Unexpected id.", result.path("id").asText(), is(TIS_ID));
  }

  @Test
  void shouldGetTisIdFromInsertPatch() {
    CdcEvent event = new CdcEvent(insertPatch, null);
    assertThat("Unexpected TIS ID.", event.getTisId(), is(TIS_ID));
  }

  @Test
  void shouldGetTisIdFromUpdatePatch() {
    CdcEvent event = new CdcEvent(updatePatch, null);
    assertThat("Unexpected TIS ID.", event.getTisId(), is(TIS_ID));
  }

  @Test
  void shouldReturnNullTisIdFromDeletePatch() {
    CdcEvent event = new CdcEvent(deletePatch, null);
    assertThat("Unexpected TIS ID.", event.getTisId(), is((String) null));
  }

  @Test
  void shouldReturnFalseWhenStatusIsNotInactive() throws IOException {
    String patchTemplate = """
      {
        "id": "%s",
        "name": "%s",
        "status": "CURRENT"
      }
        """;
    List<JsonNode> patch = List.of(MAPPER.readTree("""
        {"op":"replace","path":"","value":%s}
        """.formatted(patchTemplate.formatted(TIS_ID, "Test"))));
    CdcEvent event = new CdcEvent(patch, null);
    assertThat("Unexpected inactive status.", event.isInactive(), is(false));
  }

  @Test
  void shouldReturnTrueWhenStatusIsInactive() throws IOException {
    String patchTemplate = """
      {
        "id": "%s",
        "name": "%s",
        "status": "INACTIVE"
      }
        """;
    List<JsonNode> patch = List.of(MAPPER.readTree("""
        {"op":"replace","path":"","value":%s}
        """.formatted(patchTemplate.formatted(TIS_ID, "Test"))));
    CdcEvent event = new CdcEvent(patch, null);
    assertThat("Unexpected inactive status.", event.isInactive(), is(true));
  }

  @Test
  void shouldReturnFalseWhenNoStatusInPatch() {
    CdcEvent event = new CdcEvent(deletePatch, null);
    assertThat("Unexpected inactive status.", event.isInactive(), is(false));
  }

  @Test
  void shouldGetPatchWithoutTests() {
    CdcEvent event = new CdcEvent(updatePatchWithTest, null);
    JsonNode patch = event.getPatchWithoutTests();

    JsonNode target = MAPPER.createObjectNode();
    JsonNode result = JsonPatch.apply(patch, target);

    assertThat("Unexpected name.", result.path("name").asText(), is("Updated"));
  }

  @Test
  void shouldIncludeAllOperationsWhenNoTestsPresent() {
    CdcEvent event = new CdcEvent(updatePatch, null);
    JsonNode patch = event.getPatchWithoutTests();

    JsonNode target = MAPPER.createObjectNode();
    JsonNode result = JsonPatch.apply(patch, target);

    assertThat("Unexpected name.", result.path("name").asText(), is("Updated"));
    assertThat("Unexpected id.", result.path("id").asText(), is(TIS_ID));
  }

  @Test
  void shouldDeserializeAndValidatePatch() throws IOException {
    CdcEvent event = MAPPER.readValue("""
        {"patch":[{"op":"test","path":"/name","value":"old"},
                  {"op":"add","path":"","value":{"id":"abc-123"}}],
         "keys":{"uuid":"example"}}
        """, CdcEvent.class);

    assertThat("Unexpected event type.", event.getEventType(), is(CdcEventType.INSERT));
    assertThat("Unexpected TIS ID.", event.getTisId(), is(TIS_ID));
    assertThat("Unexpected number of operations.", event.getPatchWithoutTests().size(), is(1));
  }

  @Test
  void shouldRejectInvalidPatchEvenWhenTestWouldBeFiltered() {
    assertThrows(JsonMappingException.class, () -> MAPPER.readValue("""
        {"patch":[{"op":"test","path":"/name"}]}
        """, CdcEvent.class));
  }

  @Test
  void shouldReturnNullWhenRootValueHasNoId() throws IOException {
    CdcEvent event = new CdcEvent(List.of(MAPPER.readTree("""
        {"op":"replace","path":"","value":{"name":"example"}}
        """)), null);
    assertThat(event.getTisId(), is((String) null));
  }
}
