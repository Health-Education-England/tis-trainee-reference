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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flipkart.zjsonpatch.CompatibilityFlags;
import com.flipkart.zjsonpatch.JsonPatch;
import com.flipkart.zjsonpatch.JsonPatchApplicationException;
import java.util.EnumSet;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import uk.nhs.hee.tis.trainee.reference.mapper.PatchMapper;
import uk.nhs.hee.tis.trainee.reference.repository.ReferenceRepository;

/**
 * Abstract base service providing common reference data operations.
 *
 * @param <T> The entity type.
 * @param <D> The patch DTO type, using TIS field names.
 */
@Slf4j
public abstract class AbstractReferenceService<T, D> implements ReferenceService<T> {

  private final ReferenceRepository<T> repository;
  private final ObjectMapper mapper;

  /**
   * Construct a new AbstractReferenceService.
   *
   * @param repository The repository to use for persistence operations
   * @param mapper     The ObjectMapper to use for JSON operations
   */
  protected AbstractReferenceService(ReferenceRepository<T> repository, ObjectMapper mapper) {
    this.repository = repository;
    this.mapper = mapper;
  }

  @Override
  public List<T> get() {
    return repository.findAll(getSort());
  }

  /**
   * Get the sort to apply to returned results.
   *
   * @return The Sort to apply.
   */
  protected Sort getSort() {
    return Sort.by("label");
  }

  @Override
  public T create(T entity) {
    return upsert(entity);
  }

  @Override
  public T create(T entity, JsonNode patch) throws JsonProcessingException {
    T patchedEntity = applyPatch(entity, patch);
    return repository.insert(patchedEntity);
  }

  @Override
  public T update(T entity) {
    return upsert(entity);
  }

  @Override
  public T update(String tisId, JsonNode patch) throws JsonProcessingException {
    log.debug("Looking up entity with tisId: {}", tisId);
    T persistedEntity = repository.findByTisId(tisId);
    log.debug("Found entity: {}", persistedEntity);

    if (persistedEntity == null) {
      throw new IllegalArgumentException(
          "Unknown entity for tisId [%s].".formatted(tisId));
    }

    T patchedEntity = applyPatch(persistedEntity, patch);
    String patchedTisId = getTisId(patchedEntity);

    if (patchedTisId == null || !patchedTisId.equals(tisId)) {
      throw new IllegalArgumentException(
          "Patched entity tisId [%s] does not match expected tisId [%s]."
              .formatted(patchedTisId, tisId));
    }

    return repository.save(patchedEntity);
  }

  /**
   * Insert the entity if its TIS ID is not yet known, otherwise update the persisted entity. The
   * {@link #afterSave(Object)} hook is called exactly once with the saved entity.
   *
   * @param entity The entity to insert or update.
   * @return The saved entity.
   */
  private T upsert(T entity) {
    T persistedEntity = repository.findByTisId(getTisId(entity));
    T savedEntity;

    if (persistedEntity == null) {
      savedEntity = repository.insert(entity);
    } else {
      copyAttributes(persistedEntity, entity);
      savedEntity = repository.save(persistedEntity);
    }

    afterSave(savedEntity);
    return savedEntity;
  }

  /**
   * A hook called once after an entity is created or updated, for example to update related
   * records. Does nothing by default.
   *
   * @param savedEntity The saved entity.
   */
  protected void afterSave(T savedEntity) {
    // No post-save processing by default.
  }

  /**
   * Applies a JSON patch to an entity via its patch DTO and returns the patched entity.
   *
   * @param entity The entity to patch.
   * @param patch  The patch to apply.
   * @return The patched entity.
   * @throws JsonProcessingException       If the entity cannot be serialised or deserialised.
   * @throws JsonPatchApplicationException If the patch cannot be applied.
   */
  private T applyPatch(T entity, JsonNode patch) throws JsonProcessingException {
    PatchMapper<T, D> patchMapper = getPatchMapper();
    D dto = patchMapper.toPatchDto(entity);
    JsonNode dtoNode = mapper.convertValue(dto, JsonNode.class);
    JsonNode patchedNode = JsonPatch.apply(patch, dtoNode,
        EnumSet.of(CompatibilityFlags.FORBID_REMOVE_MISSING_OBJECT));

    D patchedDto = (D) mapper.treeToValue(patchedNode, dto.getClass());

    patchMapper.copyEntityId(dto, patchedDto);

    return patchMapper.toEntity(patchedDto);
  }

  @Override
  public void deleteByTisId(String tisId) {
    repository.deleteByTisId(tisId);
  }

  /**
   * Get the patch mapper for this entity type.
   *
   * @return The patch mapper.
   */
  protected PatchMapper<T, D> getPatchMapper() {
    // TODO: make abstract once existing implementations are migrated.
    throw new UnsupportedOperationException(
        "Patch mapping is not implemented for this entity type.");
  }

  /**
   * Get the TIS id from the given entity.
   *
   * @param entity The entity to get the TIS id of.
   * @return The TIS id.
   */
  protected abstract String getTisId(T entity);

  /**
   * Copy the attributes from one entity to the other.
   *
   * @param target The entity to copy attributes to.
   * @param source The entity to copy attributes from.
   */
  protected abstract void copyAttributes(T target, T source);
}
