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

package uk.nhs.hee.tis.trainee.reference.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.flipkart.zjsonpatch.InvalidJsonPatchException;
import com.flipkart.zjsonpatch.Jackson3JsonPatch;
import java.util.List;
import java.util.Objects;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;

/**
 * Represents a CDC patch event received from an SQS queue.
 *
 * @param operations The list of JSON patch operations.
 * @param keys       The key fields identifying the record, populated by the lambda.
 */
public record CdcEvent(
    @JsonProperty("patch")
    List<JsonNode> operations,
    CdcKeys keys) {

  /**
   * Validates the complete patch before processing any operations.
   *
   * @param operations The JSON patch operations.
   * @param keys       The key fields identifying the record.
   * @throws InvalidJsonPatchException If a patch operation is invalid.
   */
  public CdcEvent {
    Objects.requireNonNull(operations, "patch must not be null");
    Jackson3JsonPatch.validate(JsonNodeFactory.instance.arrayNode().addAll(operations));
  }

  /**
   * Determines the type of CDC event by inspecting the operation at the root path.
   *
   * <p>An add operation at root indicates an INSERT, a remove operation at root
   * indicates a DELETE, and any other operation at root indicates an UPDATE. If no root-path
   * operation is found, UPDATE is assumed.
   *
   * @return The {@link CdcEventType} for this event.
   */
  public CdcEventType getEventType() {
    return operations.stream()
        .filter(op -> "".equals(op.path("path").asString()))
        .findFirst()
        .map(op ->
            switch (op.path("op").asString()) {
              case "add" -> CdcEventType.INSERT;
              case "remove" -> CdcEventType.DELETE;
              default -> CdcEventType.UPDATE;
            }
        )
        .orElse(CdcEventType.UPDATE);
  }

  /**
   * Constructs a JSON array from all patch operations.
   *
   * @return A JSON array representing all CDC patch operations.
   */
  public ArrayNode getPatch() {
    return JsonNodeFactory.instance.arrayNode().addAll(operations);
  }

  /**
   * Constructs a JSON array from the patch operations, excluding test operations.
   *
   * <p>Test operations verify the before-state of a field using TIS column names, which may
   * differ from TSS field names. Stripping them avoids patch failures caused by field name
   * mismatches.
   *
   * @return A JSON array with test operations removed.
   */
  public ArrayNode getPatchWithoutTests() {
    ArrayNode filtered = JsonNodeFactory.instance.arrayNode();
    operations.stream()
        .filter(op -> !"test".equals(op.path("op").asString()))
        .forEach(filtered::add);
    return filtered;
  }

  /**
   * Determines whether the CDC event represents an inactive record.
   *
   * <p>Returns true if the root-path add or replace operation's value contains a
   * {@code status} field equal to {@code INACTIVE}.
   *
   * @return true if the record status is INACTIVE, false otherwise.
   */
  public boolean isInactive() {
    return operations.stream()
        .filter(CdcEvent::isAddOrReplaceOperation)
        .filter(node -> node.path("path").asString().isEmpty())
        .map(node -> node.path("value").path("status").asString(null))
        .anyMatch("INACTIVE"::equals);
  }

  /**
   * Extracts the TIS ID from the root-path add or replace operation's value.
   *
   * <p>Returns the {@code id} field from the patch value, or null if no root-path
   * add or replace operation is present (e.g. for delete events).
   *
   * @return The TIS ID, or null if not present in the patch.
   */
  public String getTisId() {
    return operations.stream()
        .filter(CdcEvent::isAddOrReplaceOperation)
        .filter(node -> node.path("path").asString().isEmpty())
        .findFirst()
        .map(node -> node.path("value").path("id").asString(null))
        .orElse(null);
  }

  /**
   * Determine whether a patch operation adds or replaces a value.
   *
   * @param operation The patch operation to inspect.
   * @return Whether the operation adds or replaces a value.
   */
  private static boolean isAddOrReplaceOperation(JsonNode operation) {
    String type = operation.path("op").asString();
    return "add".equals(type) || "replace".equals(type);
  }

  /**
   * Represents the key fields used to identify a CDC record.
   *
   * @param uuid The TIS UUID of the record.
   */
  public record CdcKeys(String uuid) {

  }
}
