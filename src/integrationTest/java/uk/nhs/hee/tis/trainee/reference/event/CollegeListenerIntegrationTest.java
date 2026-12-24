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

package uk.nhs.hee.tis.trainee.reference.event;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.SQS;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import uk.nhs.hee.tis.trainee.reference.DockerImageNames;
import uk.nhs.hee.tis.trainee.reference.model.College;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class CollegeListenerIntegrationTest {

  private static final String COLLEGE_PATCH_QUEUE = UUID.randomUUID().toString();

  @Container
  @ServiceConnection
  private static final MongoDBContainer mongoContainer = new MongoDBContainer(
      DockerImageNames.MONGO);

  @Container
  private static final LocalStackContainer localstack = new LocalStackContainer(
      DockerImageNames.LOCALSTACK)
      .withServices(SQS);

  @DynamicPropertySource
  private static void overrideProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.cloud.aws.region.static", localstack::getRegion);
    registry.add("spring.cloud.aws.credentials.access-key", localstack::getAccessKey);
    registry.add("spring.cloud.aws.credentials.secret-key", localstack::getSecretKey);
    registry.add("application.queues.college-patch", () -> COLLEGE_PATCH_QUEUE);
    registry.add("spring.cloud.aws.sqs.endpoint",
        () -> localstack.getEndpointOverride(SQS).toString());
    registry.add("spring.cloud.aws.sqs.enabled", () -> true);
  }

  @Autowired
  private MongoTemplate mongoTemplate;

  @BeforeEach
  void setUp() {
    mongoTemplate.dropCollection(College.class);
  }

  @BeforeAll
  static void setUpBeforeAll() throws IOException, InterruptedException {
    localstack.execInContainer("awslocal", "sqs", "create-queue", "--queue-name",
        COLLEGE_PATCH_QUEUE);
  }

  @Autowired
  private SqsTemplate sqsTemplate;

  @Test
  void shouldHandleReplaceEvent() throws JsonProcessingException {
    final String id = ObjectId.get().toString();
    String tisId = UUID.randomUUID().toString();

    College college = new College();
    college.setId(id);
    college.setTisId(tisId);
    college.setLabel("Original Label");
    mongoTemplate.insert(college);

    String uuid = UUID.randomUUID().toString();
    String eventString = """
        {
          "patch": [
            { "op": "test", "path": "/name", "value": "Original Label" },
            { "op": "replace", "path": "", "value": {
                "id": "%s",
                "abbreviation": "FAC",
                "name": "New Name",
                "status": "CURRENT",
                "uuid": "%s"
              }
            }
          ],
          "metadata": {
            "timestamp": "2026-06-19T10:00:00Z",
            "schema-name": "reference",
            "table-name": "College"
          },
          "keys": { "uuid": "%s" }
        }
        """.formatted(tisId, uuid, uuid);

    JsonNode eventJson = JsonMapper.builder()
        .build()
        .readTree(eventString);

    sqsTemplate.send(COLLEGE_PATCH_QUEUE, eventJson);

    await()
        .pollInterval(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(10))
        .ignoreExceptions()
        .untilAsserted(() -> {
          College patchedCollege = mongoTemplate.findById(id, College.class);
          assertThat("Unexpected ID.", patchedCollege.getId(), is(id));
          assertThat("Unexpected TIS ID.", patchedCollege.getTisId(), is(tisId));
          assertThat("Unexpected label.", patchedCollege.getLabel(), is("New Name"));
        });
  }

  @Test
  void shouldHandleInsertEvent() throws JsonProcessingException {
    String tisId = UUID.randomUUID().toString();
    String uuid = UUID.randomUUID().toString();

    String eventString = """
        {
          "patch": [
            { "op": "add", "path": "", "value": {
                "id": "%s",
                "abbreviation": "FAC",
                "name": "New College",
                "status": "CURRENT",
                "uuid": "%s"
              }
            }
          ],
          "metadata": {
            "timestamp": "2026-06-19T10:00:00Z",
            "schema-name": "reference",
            "table-name": "College"
          },
          "keys": { "uuid": "%s" }
        }
        """.formatted(tisId, uuid, uuid);

    JsonNode eventJson = JsonMapper.builder()
        .build()
        .readTree(eventString);

    sqsTemplate.send(COLLEGE_PATCH_QUEUE, eventJson);

    await()
        .pollInterval(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(10))
        .ignoreExceptions()
        .untilAsserted(() -> {
          List<College> colleges = mongoTemplate.findAll(College.class);
          assertThat("Unexpected college count.", colleges, hasSize(1));
          College college = colleges.get(0);
          assertThat("Unexpected TIS ID.", college.getTisId(), is(tisId));
          assertThat("Unexpected label.", college.getLabel(), is("New College"));
        });
  }

  @Test
  void shouldHandleInactiveInsertEvent() throws JsonProcessingException {
    String tisId = UUID.randomUUID().toString();
    String uuid = UUID.randomUUID().toString();

    String eventString = """
        {
          "patch": [
            { "op": "add", "path": "", "value": {
                "id": "%s",
                "abbreviation": "FAC",
                "name": "Inactive College",
                "status": "INACTIVE",
                "uuid": "%s"
              }
            }
          ],
          "metadata": {
            "timestamp": "2026-06-19T10:00:00Z",
            "schema-name": "reference",
            "table-name": "College"
          },
          "keys": { "uuid": "%s" }
        }
        """.formatted(tisId, uuid, uuid);

    JsonNode eventJson = JsonMapper.builder()
        .build()
        .readTree(eventString);

    sqsTemplate.send(COLLEGE_PATCH_QUEUE, eventJson);

    await()
        .pollInterval(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(10))
        .ignoreExceptions()
        .untilAsserted(() -> {
          long count = mongoTemplate.count(new Query(), College.class);
          assertThat("Unexpected college count.", count, is(0L));
        });
  }

  @Test
  void shouldHandleInactiveUpdateEvent() throws JsonProcessingException {
    String tisId = UUID.randomUUID().toString();

    College college = new College();
    college.setTisId(tisId);
    college.setLabel("Active College");
    mongoTemplate.insert(college);

    String uuid = UUID.randomUUID().toString();
    String eventString = """
        {
          "patch": [
            { "op": "test", "path": "/status", "value": "CURRENT" },
            { "op": "replace", "path": "", "value": {
                "id": "%s",
                "abbreviation": "FAC",
                "name": "Active College",
                "status": "INACTIVE",
                "uuid": "%s"
              }
            }
          ],
          "metadata": {
            "timestamp": "2026-06-19T10:00:00Z",
            "schema-name": "reference",
            "table-name": "College"
          },
          "keys": { "uuid": "%s" }
        }
        """.formatted(tisId, uuid, uuid);

    JsonNode eventJson = JsonMapper.builder()
        .build()
        .readTree(eventString);

    sqsTemplate.send(COLLEGE_PATCH_QUEUE, eventJson);

    await()
        .pollInterval(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(10))
        .ignoreExceptions()
        .untilAsserted(() -> {
          long count = mongoTemplate.count(new Query(), College.class);
          assertThat("Unexpected college count.", count, is(0L));
        });
  }
}
