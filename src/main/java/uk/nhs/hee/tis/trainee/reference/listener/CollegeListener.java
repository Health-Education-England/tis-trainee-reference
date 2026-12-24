/*
 * The MIT License (MIT)
 *
 * Copyright 2026 Crown Copyright (Health Education England)
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software
 * and associated documentation files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use, copy, modify, merge, publish,
 * distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
 * BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package uk.nhs.hee.tis.trainee.reference.listener;

import com.fasterxml.jackson.core.JsonProcessingException;
import io.awspring.cloud.sqs.annotation.SqsListener;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.nhs.hee.tis.trainee.reference.dto.CdcEvent;
import uk.nhs.hee.tis.trainee.reference.model.College;
import uk.nhs.hee.tis.trainee.reference.service.CollegeService;

/**
 * A listener for College CDC patch events.
 */
@Slf4j
@Component
public class CollegeListener {

  private final CollegeService service;

  /**
   * Construct a new CollegeListener.
   *
   * @param service the CollegeService to use for handling events
   */
  public CollegeListener(CollegeService service) {
    this.service = service;
  }

  @SqsListener("${application.queues.college-patch}")
  void handleCollegePatch(CdcEvent event) throws JsonProcessingException {
    var eventType = event.getEventType();
    log.info("Received event, type: {}", eventType);
    switch (eventType) {
      case INSERT -> {
        if (!event.isInactive()) {
          service.create(new College(), event.getPatchWithoutTests());
        }
      }
      case DELETE -> log.warn("Received unexpected DELETE event, no action taken.");
      case UPDATE -> {
        String tisId = event.getTisId();
        if (tisId == null) {
          log.warn("Received UPDATE event with no id in patch, no action taken.");
          return;
        }
        if (event.isInactive()) {
          service.deleteByTisId(tisId);
        } else {
          service.update(tisId, event.getPatchWithoutTests());
        }
      }
      default -> log.warn("Received unhandled event type [{}], no action taken.", eventType);
    }
  }
}
