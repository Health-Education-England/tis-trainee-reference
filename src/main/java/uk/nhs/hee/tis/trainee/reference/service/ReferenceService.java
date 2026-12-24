/*
 * The MIT License (MIT)
 *
 * Copyright 2021 Crown Copyright (Health Education England)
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

package uk.nhs.hee.tis.trainee.reference.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.flipkart.zjsonpatch.JsonPatchApplicationException;
import java.util.List;

public interface ReferenceService<T> {

  /**
   * Get all entities.
   *
   * @return The list of entities.
   */
  List<T> get();

  /**
   * Create the given entity.
   *
   * @param entity The entity to create.
   * @return The created entity.
   */
  T create(T entity);

  /**
   * Create an entity by applying the given patch to a base entity instance.
   *
   * @param entity The base entity instance to apply the patch to.
   * @param patch  The JSON patch array to apply.
   * @return The created entity.
   * @throws JsonProcessingException       If the entity cannot be serialized or deserialize.
   * @throws JsonPatchApplicationException If the patch is invalid or cannot be applied.
   */
  T create(T entity, JsonNode patch) throws JsonProcessingException;

  /**
   * Update the given entity.
   *
   * @param entity The entity to update.
   * @return The updated entity.
   */
  T update(T entity);

  /**
   * Update an entity by its TIS ID, by applying a JSON Patch to it.
   *
   * @param tisId The TIS ID of the entity to update.
   * @param patch The JSON patch array to apply to the entity.
   * @return The updated entity.
   * @throws JsonProcessingException       If the entity cannot be serialized or deserialize.
   * @throws JsonPatchApplicationException If the patch is invalid or cannot be applied.
   */
  T update(String tisId, JsonNode patch) throws JsonProcessingException;

  /**
   * Delete an entity by its TIS id.
   *
   * @param tisId The TIS id to delete the entity for.
   */
  void deleteByTisId(String tisId);
}
