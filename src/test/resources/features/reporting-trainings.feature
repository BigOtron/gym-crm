Feature: Trainings are reported to the Trainer Workload service
  Gym CRM puts every added or deleted training on the queue "trainer-workload.updates", as JSON with the
  request's transaction id. Only trainings that were really saved or deleted are reported.

  Background:
    Given a trainer "Anna Lee" specialised in "Yoga"
    And a trainee "John Smith"

  Scenario: Adding a training sends an ADD message
    When "John Smith" adds a 60 minute training with "Anna Lee" on 2026-11-20
    Then the response status is 200
    And an ADD message for "Anna Lee" is sent with 60 minutes on 2026-11-20 and the request's transaction id

  Scenario: Deleting a trainee sends a DELETE message for each of their trainings
    Given "John Smith" has a 60 minute training with "Anna Lee" on 2026-11-03
    And "John Smith" has a 45 minute training with "Anna Lee" on 2026-11-20
    When "John Smith" deletes their profile
    Then the response status is 200
    And these messages are sent:
      | action | trainer  | date       | minutes |
      | DELETE | Anna Lee | 2026-11-03 | 60      |
      | DELETE | Anna Lee | 2026-11-20 | 45      |

  Scenario: A training with an unknown trainer is rejected and nothing is reported
    When "John Smith" adds a 60 minute training with the unknown trainer "Nobody.Here" on 2026-11-20
    Then the response status is 404
    And no message is sent

  Scenario Outline: A training with an invalid duration is rejected and nothing is reported
    When "John Smith" adds a <minutes> minute training with "Anna Lee" on 2026-11-20
    Then the response status is 400
    And the error lists the field "trainingDuration"
    And no message is sent

    Examples:
      | minutes |
      | 0       |
      | -30     |

  Scenario: A trainee can't add a training for someone else
    Given a trainee "Mary Jones"
    When "Mary Jones" adds a 60 minute training for "John Smith" with "Anna Lee" on 2026-11-20
    Then the response status is 403
    And no message is sent
