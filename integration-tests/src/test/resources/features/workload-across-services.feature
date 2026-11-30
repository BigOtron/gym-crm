Feature: Gym CRM and Trainer Workload keep a trainer's workload together
  Both services run as in production (compose.yml). Gym CRM reports every training through ActiveMQ,
  Trainer Workload stores it in MongoDB, and Gym CRM reads the workload back over REST, finding the service
  through Eureka.

  Background:
    Given a trainer "Anna Lee" specialised in "Yoga"
    And a trainee "John Smith"

  Scenario: An added training shows up in the trainer's workload
    When "John Smith" adds a 60 minute training with "Anna Lee" on 2026-11-20
    Then the response status is 200
    And "Anna Lee" eventually sees 60 minutes in 2026-11
    And MongoDB stores "Anna Lee" as active with 60 minutes in 2026-11

  Scenario: Trainings are added up per month and year
    When "John Smith" adds these trainings with "Anna Lee":
      | date       | minutes |
      | 2026-11-03 | 60      |
      | 2026-11-20 | 45      |
      | 2027-01-10 | 30      |
    Then "Anna Lee" eventually sees these minutes:
      | year | month | minutes |
      | 2026 | 11    | 105     |
      | 2027 | 1     | 30      |

  Scenario: Deleting a trainee removes their trainings from the workload
    Given "John Smith" added a 60 minute training with "Anna Lee" on 2026-11-03
    And "John Smith" added a 45 minute training with "Anna Lee" on 2026-12-01
    And "Anna Lee" eventually sees 45 minutes in 2026-12
    When "John Smith" deletes their profile
    Then the response status is 200
    And "Anna Lee" eventually sees no minutes at all

  Scenario: A training with an unknown trainer reaches no workload
    When "John Smith" adds a 60 minute training with the unknown trainer "Nobody.Here" on 2026-11-20
    Then the response status is 404
    And "Anna Lee" sees no minutes at all

  Scenario: A message without required information goes to the dead letter queue
    When a message without a training date for "Anna Lee" is put on the workload queue
    Then the message arrives in the dead letter queue with the reason "Invalid message: trainingDate must not be null"
    And "Anna Lee" sees no minutes at all
