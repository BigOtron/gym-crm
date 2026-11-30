Feature: The system copes with one part being down
  Trainings must not be lost when a service or MongoDB is down, and Gym CRM must not save a training it
  can't report.

  Background:
    Given a trainer "Anna Lee" specialised in "Yoga"
    And a trainee "John Smith"

  Scenario: Trainings added while Trainer Workload is down are counted once it is back
    Given the Trainer Workload service is stopped
    When "John Smith" adds a 60 minute training with "Anna Lee" on 2026-11-20
    Then the response status is 200
    And "Anna Lee" can't read their workload: status 503
    When the Trainer Workload service is started again
    Then "Anna Lee" eventually sees 60 minutes in 2026-11

  Scenario: Trainings added while MongoDB is down are counted once it is back
    Given MongoDB is stopped
    When "John Smith" adds a 60 minute training with "Anna Lee" on 2026-11-20
    Then the response status is 200
    And "Anna Lee" can't read their workload: status 503
    When MongoDB is started again
    Then "Anna Lee" eventually sees 60 minutes in 2026-11
    And nothing is in the dead letter queue

  Scenario: No training can be added while the message broker is down
    Given the message broker is stopped
    When "John Smith" adds a 60 minute training with "Anna Lee" on 2026-11-20
    Then the response status is 503
    And "John Smith" has no trainings
    When the message broker is started again
    Then "John Smith" can add a 45 minute training with "Anna Lee" on 2026-11-20 again within a minute
    And "Anna Lee" eventually sees 45 minutes in 2026-11
